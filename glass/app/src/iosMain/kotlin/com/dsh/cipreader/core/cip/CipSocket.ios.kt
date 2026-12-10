package com.dsh.cipreader.core.cip

import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.posix.AF_INET
import platform.posix.IPPROTO_TCP
import platform.posix.SO_KEEPALIVE
import platform.posix.TCP_NODELAY
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_RCVTIMEO
import platform.posix.SO_SNDTIMEO
import platform.posix.addrinfo
import platform.posix.close
import platform.posix.EINPROGRESS
import platform.posix.F_GETFL
import platform.posix.F_SETFL
import platform.posix.O_NONBLOCK
import platform.posix.POLLOUT
import platform.posix.connect
import platform.posix.errno
import platform.posix.fcntl
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.freeaddrinfo
import platform.posix.getaddrinfo
import platform.posix.memset
import platform.posix.recv
import platform.posix.send
import platform.posix.socket
import platform.posix.setsockopt
import platform.posix.timeval

/** iOS 端 CIP 套接字：POSIX 阻塞 TCP（iOS 同样允许 BSD socket）。 */
@OptIn(ExperimentalForeignApi::class)
actual class CipSocket actual constructor(private val host: String, private val port: Int) {
    private var fd: Int = -1

    actual fun connect(timeoutMs: Int) {
        if (fd >= 0) return
        memScoped {
            val hints = alloc<addrinfo>()
            memset(hints.ptr, 0, sizeOf<addrinfo>().convert())
            hints.ai_family = AF_INET
            hints.ai_socktype = SOCK_STREAM
            val result = alloc<CPointerVar<addrinfo>>()
            val gai = getaddrinfo(host, port.toString(), hints.ptr, result.ptr)
            if (gai != 0) throw CipException("无法解析主机名: $host")
            val info = result.value?.pointed ?: throw CipException("无可用地址")
            val s = socket(info.ai_family, info.ai_socktype, info.ai_protocol)
            if (s < 0) {
                freeaddrinfo(info.ptr)
                throw CipException("socket 创建失败")
            }
            fd = s
            // 与 Android 端对齐：关 Nagle、开 KeepAlive（否则 PLC 可能因收帧延迟断开）
            val one = alloc<IntVar>()
            one.value = 1
            val intLen = alloc<UIntVar>()
            intLen.value = sizeOf<Int>().toUInt()
            setsockopt(s, IPPROTO_TCP, TCP_NODELAY, one.ptr, intLen.ptr)
            setsockopt(s, SOL_SOCKET, SO_KEEPALIVE, one.ptr, intLen.ptr)
            val tv = alloc<timeval>()
            tv.tv_sec = (timeoutMs / 1000).toLong()
            tv.tv_usec = (timeoutMs % 1000) * 1000
            setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, tv.ptr, sizeOf<timeval>().convert())
            setsockopt(s, SOL_SOCKET, SO_SNDTIMEO, tv.ptr, sizeOf<timeval>().convert())

            // 非阻塞 connect + poll 超时（阻塞 connect 在 iOS 上可能无限挂起）
            val flags = fcntl(s, F_GETFL)
            fcntl(s, F_SETFL, flags or O_NONBLOCK)
            val r = connect(s, info.ai_addr, info.ai_addrlen)
            freeaddrinfo(info.ptr)
            var ok = r == 0
            if (!ok && errno == EINPROGRESS) {
                val pfd = alloc<pollfd>()
                pfd.fd = s
                pfd.events = POLLOUT.convert()
                pfd.revents = 0
                val pr = poll(pfd.ptr, 1u, timeoutMs)
                ok = pr > 0 && (pfd.revents.toInt() and POLLOUT) != 0
            }
            fcntl(s, F_SETFL, flags)
            if (!ok) {
                closeQuiet()
                throw CipException("连接超时或拒绝（$host:$port）")
            }
        }
    }

    actual fun readFully(buffer: ByteArray, offset: Int, length: Int) {
        if (fd < 0) throw CipException("尚未连接")
        var off = 0
        while (off < length) {
            val n = buffer.usePinned { pinned ->
                recv(fd, pinned.addressOf(offset + off), (length - off).convert(), 0).toInt()
            }
            if (n <= 0) throw CipEofException("连接被关闭或读超时")
            off += n
        }
    }

    actual fun write(bytes: ByteArray) {
        if (fd < 0) throw CipException("尚未连接")
        var off = 0
        while (off < bytes.size) {
            val n = bytes.usePinned { pinned ->
                send(fd, pinned.addressOf(off), (bytes.size - off).convert(), 0).toInt()
            }
            if (n <= 0) throw CipException("发送失败（连接已断开）")
            off += n
        }
    }

    actual fun flush() {
        // POSIX 套接字无用户态缓冲
    }

    actual fun close() {
        closeQuiet()
    }

    actual fun isConnected(): Boolean = fd >= 0

    actual fun isClosed(): Boolean = fd < 0

    private fun closeQuiet() {
        if (fd >= 0) {
            close(fd)
            fd = -1
        }
    }
}
