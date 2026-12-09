package com.dsh.cipreader.core.cip

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Network.nw_connection_cancel
import platform.Network.nw_connection_create
import platform.Network.nw_connection_receive
import platform.Network.nw_connection_send
import platform.Network.nw_connection_set_queue
import platform.Network.nw_connection_set_state_changed_handler
import platform.Network.nw_connection_start
import platform.Network.nw_connection_state_cancelled
import platform.Network.nw_connection_state_failed
import platform.Network.nw_connection_state_ready
import platform.Network.nw_endpoint_create_host
import platform.Network.nw_error_get_error_code
import platform.Network.nw_parameters_create_secure_tcp
import platform.Foundation.NSObject
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_data_create
import platform.darwin.dispatch_data_get_size
import platform.darwin.dispatch_data_apply
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_queue_t
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_t
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_sync
import platform.darwin.dispatch_time
import platform.posix.memcpy

/**
 * iOS actual：Network 框架（NWConnection 的 C API，nw_connection_*）
 * + dispatch semaphore 包成阻塞式通道。
 *
 * 注：Kotlin 2.2.21 的 platform.Network 只暴露 C 层 API（无 NWConnection 类），
 * 故直接用 nw_* 函数实现，语义与 NWConnection 一致。
 *
 * 结构：
 * - 每条连接一个串行 dispatch queue；接收回调（connection 的 handler queue）与
 *   本类通过 dispatch_sync 提交的临界区在同一队列上串行执行，共享状态无竞态；
 * - connect：nw_connection_set_state_changed_handler + 信号量等待 ready（超时 8s）；
 * - readFully：循环 dispatch_sync 取已收字节 → 不足则信号量等待 receive 回调，
 *   超时 8s；对端关闭（isComplete / error）抛 [CipEofException]；
 * - write：nw_connection_send(...) + 信号量等 contentProcessed 回调，超时 8s。
 *
 * 注意：本文件只在 macOS CI（linkReleaseFrameworkIosArm64 / xcodebuild）编译验证。
 */
@OptIn(ExperimentalForeignApi::class)
actual class CipSocket actual constructor(host: String, port: Int) {

    private val mHost = host
    private val mPort = port

    private var connection: NSObject? = null // nw_connection_t
    private var queue: dispatch_queue_t? = null

    /** 共享状态：只在 queue 串行域内读写。 */
    private var closed = true
    private var readBuffer = ByteArray(0)
    private var readOffset = 0
    private var readEof = false
    private var readError: String? = null
    private var receiving = false
    private val readSem: dispatch_semaphore_t = dispatch_semaphore_create(0L)

    /** 连接状态（nw_connection_state_t，UInt）；由状态回调更新。 */
    private var connState = 0u

    private var timeoutNs = 8_000_000_000L

    @Throws(CipException::class)
    actual fun connect(timeoutMs: Int) {
        close()
        timeoutNs = timeoutMs * 1_000_000L

        val endpoint = nw_endpoint_create_host(mHost, mPort.toString())
            ?: throw CipIoException("创建端点失败")
        // configure_tls/configure_tcp 传 null：纯 TCP（无 TLS，默认 TCP 选项）
        val parameters = nw_parameters_create_secure_tcp(null, null)
            ?: throw CipIoException("创建连接参数失败")
        val conn = nw_connection_create(endpoint, parameters)
            ?: throw CipIoException("创建连接失败")
        val q = dispatch_queue_create("cip.socket", null)
        val sem: dispatch_semaphore_t = dispatch_semaphore_create(0L)

        nw_connection_set_state_changed_handler(conn) { state, error ->
            connState = state
            when (state) {
                nw_connection_state_ready,
                nw_connection_state_failed,
                nw_connection_state_cancelled -> {
                    if (error != null && state != nw_connection_state_ready) {
                        readError = "nw_error_code=" + nw_error_get_error_code(error)
                    }
                    dispatch_semaphore_signal(sem)
                }
                else -> Unit
            }
        }
        nw_connection_set_queue(conn, q)
        nw_connection_start(conn)

        if (dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, timeoutNs)) != 0L) {
            nw_connection_cancel(conn)
            throw CipIoException("连接超时（${timeoutMs}ms）")
        }
        if (connState != nw_connection_state_ready) {
            nw_connection_cancel(conn)
            throw CipIoException("连接失败：设备拒绝连接或网络不可达")
        }
        connection = conn
        queue = q
        closed = false
        readBuffer = ByteArray(0)
        readOffset = 0
        readEof = false
        readError = null
        receiving = false
        armReceive(conn)
    }

    @Throws(CipException::class)
    actual fun readFully(buffer: ByteArray, offset: Int, length: Int) {
        val conn = connection ?: throw CipIoException("TCP 连接未建立")
        val q = queue ?: throw CipIoException("TCP 连接未建立")
        var copied = 0
        while (copied < length) {
            // 临界区（与 receive 回调在同一队列串行）
            var n = 0
            var eof = false
            var err: String? = null
            dispatch_sync(q) {
                if (readOffset >= readBuffer.size) {
                    readBuffer = ByteArray(0)
                    readOffset = 0
                }
                if (readBuffer.isNotEmpty()) {
                    n = minOf(readBuffer.size - readOffset, length - copied)
                    readBuffer.copyInto(buffer, offset + copied, readOffset, readOffset + n)
                    readOffset += n
                    if (readOffset >= readBuffer.size) {
                        readBuffer = ByteArray(0)
                        readOffset = 0
                    }
                }
                eof = readEof
                err = readError
                if (!receiving && !closed && !readEof) {
                    armReceive(conn)
                }
            }
            copied += n
            if (copied >= length) return
            if (eof) {
                throw CipEofException("PLC 关闭了连接（已收 $copied/$length 字节）")
            }
            if (err != null) {
                throw CipIoException("读取失败：$err")
            }
            // 等 receive 回调投递新数据（超时 8s）
            if (dispatch_semaphore_wait(readSem, dispatch_time(DISPATCH_TIME_NOW, timeoutNs)) != 0L) {
                throw CipIoException("读取超时（$copied/$length 字节）")
            }
        }
    }

    @Throws(CipException::class)
    actual fun write(bytes: ByteArray) {
        val conn = connection ?: throw CipIoException("TCP 连接未建立")
        val sem: dispatch_semaphore_t = dispatch_semaphore_create(0L)
        var error: String? = null
        // 整个发送周期内保持 ByteArray 固定（dispatch_data 无拷贝引用该内存）
        bytes.usePinned { pinned ->
            val content = if (bytes.isEmpty()) null else dispatch_data_create(
                buffer = pinned.addressOf(0),
                size = bytes.size.toULong(),
                queue = null,
                destructor = null
            )
            nw_connection_send(conn, content, null, true) { err ->
                if (err != null) {
                    error = "nw_error_code=" + nw_error_get_error_code(err)
                }
                dispatch_semaphore_signal(sem)
            }
            if (dispatch_semaphore_wait(sem, dispatch_time(DISPATCH_TIME_NOW, timeoutNs)) != 0L) {
                nw_connection_cancel(conn)
                throw CipIoException("写入超时")
            }
        }
        if (error != null) {
            throw CipIoException("写入失败：$error")
        }
    }

    @Throws(CipException::class)
    actual fun flush() {
        // nw_connection_send 即发即出（无用户态缓冲），flush 为空操作
    }

    actual fun close() {
        val conn = connection
        val q = queue
        connection = null
        queue = null
        if (q != null) {
            dispatch_sync(q) {
                closed = true
                readEof = true
            }
        }
        if (conn != null) {
            nw_connection_set_state_changed_handler(conn, null)
            nw_connection_cancel(conn)
        }
    }

    actual fun isConnected(): Boolean =
        !closed && connection != null && connState == nw_connection_state_ready

    actual fun isClosed(): Boolean = closed

    /** 预挂一个 receive；回调在 connection queue 上执行（串行）。 */
    private fun armReceive(conn: NSObject) {
        receiving = true
        nw_connection_receive(conn, 1u, 65536u) { data, _, isComplete, error ->
            if (error != null) {
                readError = "nw_error_code=" + nw_error_get_error_code(error)
            }
            if (isComplete) {
                readEof = true
            }
            if (data != null) {
                val bytes = data.toByteArrayFromDispatchData()
                if (bytes.isNotEmpty()) {
                    readBuffer += bytes
                }
            }
            receiving = false
            dispatch_semaphore_signal(readSem)
            // 未关闭则继续接收
            if (!closed && !readEof && readError == null && connection === conn) {
                armReceive(conn)
            }
        }
    }

    /** dispatch_data → ByteArray（逐段 memcpy 拼装）。 */
    private fun NSObject.toByteArrayFromDispatchData(): ByteArray {
        val total = dispatch_data_get_size(this).toInt()
        val out = ByteArray(total)
        if (total > 0) {
            dispatch_data_apply(this) { _, offset, buffer, size ->
                if (buffer != null && size > 0uL) {
                    memcpy(out.refTo(offset.toInt()), buffer, size)
                }
                true // 继续遍历
            }
        }
        return out
    }
}
