package com.dsh.cipreader.core.cip

import kotlin.text.Charsets

import kotlin.math.abs
import kotlin.math.floor

/**
 * CipClient.java 的 Kotlin 跨平台逐字节复刻（协议层，勿改任何字节语义）：
 * 无连接显式报文 RegisterSession(0x65) -> SendRRData(0x6F, CPF 0x00B2) -> CIP Read/Write Tag；
 * 连接型另走 Forward Open（大 0x5B 优先，失败退标准 0x54）+ SendUnitData(0x70)。
 *
 * 设备特例（已对设备验证，严禁改动）：
 * buildTagPath 的数组索引段为 0x29 + 0x00 填充 + 16 位小端索引。
 *
 * 本类与 Java 版逻辑完全一致；线程模型：仅在 CipSession 的单条 io 线程上访问。
 */
class CipClient(
    private val host: String,
    private val port: Int,
    private val timeoutMs: Int,
    private val connectedMode: Boolean
) : AutoCloseable {

    private var socket: CipSocket? = null
    private var sessionHandle: Long = 0
    private var contextCounter: Long = 0
    private var connected: Boolean = false
    private var connectionOpen: Boolean = false
    private var targetConnectionId: Long = 0
    private var sequence: Int = 0

    fun isConnected(): Boolean =
        connected && socket?.isConnected() == true && socket?.isClosed() == false

    fun matches(otherHost: String, otherPort: Int, otherConnectedMode: Boolean): Boolean =
        host == otherHost && port == otherPort && connectedMode == otherConnectedMode

    fun connect() {
        close()
        val s = CipSocket(host, port)
        try {
            s.connect(timeoutMs)
            socket = s
            registerSession()
            if (connectedMode) {
                try {
                    forwardOpen(true)
                } catch (largeError: CipException) {
                    try {
                        forwardOpen(false)
                    } catch (standardError: CipException) {
                        throw CipException(
                            "连接型 Forward Open 失败：" + largeError.message +
                                "；标准 Forward Open：" + standardError.message
                        )
                    }
                }
            }
            connected = true
        } catch (e: Throwable) {
            try {
                s.close()
            } catch (_: Throwable) {
            }
            socket = null
            sessionHandle = 0
            connected = false
            connectionOpen = false
            targetConnectionId = 0
            throw e
        }
    }

    /** 直接交换原始 CIP 报文（读取用）。 */
    fun readTagPathRawRaw(cip: ByteArray): ByteArray = exchange(cip, "读取")

    fun readTagPathRaw(path: ByteArray, count: Int): ByteArray {
        val cip = CipBuf(4 + path.size + 2)
        cip.writeByte(SERVICE_READ_TAG)
        cip.writeByte(path.size / 2)
        cip.write(path)
        cip.writeByte(count and 0xFF)
        cip.writeByte((count ushr 8) and 0xFF)
        return exchange(cip.toByteArray(), "读取")
    }

    /** 从 index 起读 count 个连续元素。 */
    fun readTag(tag: String, index: Int, count: Int, requested: ValueType?): TagChunk {
        if (!isConnected()) {
            throw CipException("尚未连接 PLC")
        }
        if (count <= 0 || count > 65535) {
            throw CipException("读取数量超出范围: $count")
        }
        if (index < 0 || index > 0xFFFF) {
            throw CipException("数组索引超出范围: $index")
        }

        val path = buildTagPath(tag, index)
        val cip = CipBuf(4 + path.size + 2)
        cip.writeByte(SERVICE_READ_TAG)
        cip.writeByte(path.size / 2) // 路径长度按 16 位字计
        cip.write(path)
        cip.writeByte(count and 0xFF) // 元素个数，小端
        cip.writeByte((count ushr 8) and 0xFF)

        val reply = exchange(cip.toByteArray(), "读取")

        if (reply.size < 4) {
            throw CipException("PLC 返回的 CIP 报文过短")
        }
        val service = reply[0].toInt() and 0xFF
        if (service != SERVICE_READ_TAG_REPLY) {
            throw CipException(
                "CIP 服务响应异常：0x" + hex2(service) + "（期望 0xCC）"
            )
        }
        val general = reply[2].toInt() and 0xFF
        val addSize = reply[3].toInt() and 0xFF
        if (general != 0) {
            var extra = ""
            if (addSize >= 2 && reply.size >= 4 + addSize) {
                val add = (reply[4].toInt() and 0xFF) or ((reply[5].toInt() and 0xFF) shl 8)
                extra = "（扩展状态 0x" + hex4(add) + "）"
            }
            throw CipException(
                "读取 $tag[$index] 失败：" + statusText(general) + extra, general
            )
        }
        val dataStart = 4 + addSize
        if (dataStart + 2 > reply.size) {
            throw CipException("PLC 返回的 Read Tag 数据不完整")
        }
        var typeCode = u16(reply, dataStart)
        val dataLen = reply.size - dataStart - 2
        val actual = typeMeta(typeCode)

        var width: Int
        var floating: Boolean
        var unsigned: Boolean
        var typeName: String
        if (requested == null || requested == ValueType.AUTO) {
            if (actual == null) {
                throw CipException(
                    "PLC 返回未知数据类型 0x" + hex4(typeCode) + "，请手动选择数据类型"
                )
            }
            width = actual.width
            floating = actual.floating
            unsigned = actual.unsigned
            typeName = ValueType.typeName(typeCode)
        } else {
            width = requested.width
            floating = requested.floating
            unsigned = requested.unsigned
            typeName = requested.label
            if (actual != null && actual.width != width) {
                throw CipException(
                    "PLC 返回的数据类型是 " + ValueType.typeName(typeCode) +
                        "（" + actual.width + " 字节），与所选 " + requested.label +
                        "（" + width + " 字节）不一致；建议选择「自动识别」"
                )
            }
        }

        val expected = count * width
        if (dataLen < expected) {
            throw CipException(
                "返回数据长度不足：需要 $expected 字节，实际 $dataLen 字节"
            )
        }
        val raw = reply.copyOfRange(dataStart + 2, dataStart + 2 + expected)

        var values = ArrayList<Any>(count)
        for (i in 0 until count) {
            val off = i * width
            if (floating) {
                when (width) {
                    4 -> values.add(Float.fromBits(le32(reply, dataStart + 2 + off).toInt()).toDouble())
                    8 -> values.add(Double.fromBits(le64(reply, dataStart + 2 + off)))
                    else -> throw CipException("不支持的浮点宽度: $width")
                }
            } else {
                when (width) {
                    1 -> values.add(
                        if (unsigned) (reply[dataStart + 2 + off].toLong() and 0xFF)
                        else reply[dataStart + 2 + off].toLong()
                    )
                    2 -> values.add(
                        if (unsigned) u16(reply, dataStart + 2 + off).toLong()
                        else u16(reply, dataStart + 2 + off).toShort().toLong()
                    )
                    4 -> values.add(
                        if (unsigned) le32(reply, dataStart + 2 + off)
                        else le32(reply, dataStart + 2 + off).toInt().toLong()
                    )
                    8 -> values.add(le64(reply, dataStart + 2 + off))
                    else -> throw CipException("不支持的数据宽度: $width")
                }
            }
        }
        if (requested == ValueType.AUTO && actual != null && width == 4) {
            if (!plausible(values, floating)) {
                val alternatives = if (floating) {
                    arrayOf(ValueType.DINT, ValueType.UDINT)
                } else {
                    arrayOf(ValueType.REAL, ValueType.DINT, ValueType.UDINT)
                }
                for (alt in alternatives) {
                    val altValues = decode4(raw, alt, count)
                    if (plausible(altValues, alt.floating)) {
                        values = altValues
                        typeCode = alt.cipCode()
                        typeName = alt.label
                        floating = alt.floating
                        unsigned = alt.unsigned
                        break
                    }
                }
            }
        }
        return TagChunk(index, typeCode, typeName, floating, unsigned, width, values, raw)
    }

    /**
     * 用选定 CIP 类型写入一个或多个连续元素（目录默认写类型 REAL，0x00CA）。
     */
    fun writeTag(tag: String, index: Int, typeIn: ValueType?, valuesIn: DoubleArray?) {
        if (!isConnected()) {
            throw CipException("尚未连接 PLC")
        }
        var type = typeIn
        if (type == null || type == ValueType.AUTO) {
            type = ValueType.REAL
        }
        val values = valuesIn
        if (values == null || values.isEmpty() || values.size > 65535) {
            throw CipException("写入数量无效")
        }
        if (index < 0 || index > 0xFFFF) {
            throw CipException("数组索引超出范围: $index")
        }
        val width = type.width
        val count = values.size
        if (width <= 0) {
            throw CipException("不支持的写入类型: $type")
        }
        if (count * width > 500) {
            throw CipException("一次写入数据不能超过 500 字节")
        }

        val path = buildTagPath(tag, index)
        val cip = CipBuf(8 + path.size + count * width)
        cip.writeByte(SERVICE_WRITE_TAG)
        cip.writeByte(path.size / 2)
        cip.write(path)
        cip.writeLe16(type.cipCode())
        cip.writeLe16(count)
        for (value in values) {
            encodeValue(cip, type, value)
        }

        val reply = exchange(cip.toByteArray(), "写入")
        if (reply.size < 4) {
            throw CipException("PLC 返回的写入响应过短")
        }
        val service = reply[0].toInt() and 0xFF
        if (service != SERVICE_WRITE_TAG_REPLY) {
            throw CipException(
                "CIP 写入响应异常：0x" + hex2(service) + "（期望 0xCD）"
            )
        }
        val general = reply[2].toInt() and 0xFF
        val addSize = reply[3].toInt() and 0xFF
        if (general != 0) {
            var extra = ""
            if (addSize >= 2 && reply.size >= 4 + addSize) {
                val add = (reply[4].toInt() and 0xFF) or ((reply[5].toInt() and 0xFF) shl 8)
                extra = "（扩展状态 0x" + hex4(add) + "）"
            }
            throw CipException(
                "写入 $tag[$index] 失败：" + statusText(general) + extra, general
            )
        }
    }

    fun rawExchange(cip: ByteArray): ByteArray = exchange(cip, "探测")

    private fun exchange(cip: ByteArray, action: String): ByteArray {
        try {
            return if (connectedMode) sendUnitData(cip) else sendRRData(cip)
        } catch (e: CipIoException) {
            connected = false
            if (e is CipEofException) {
                throw CipException("PLC 关闭了连接，请检查 IP、端口和设备会话数", cause = e)
            }
            throw CipException("$action 超时或网络中断：" + safeMessage(e), cause = e)
        } catch (e: CipException) {
            throw e
        }
    }

    private fun encodeValue(out: CipBuf, type: ValueType, value: Double) {
        var bits: Long = 0
        if (type.floating) {
            if (type.width == 4) {
                bits = Float.fromBits(value.toFloat().toRawBits()).toRawBits().toLong() and 0xFFFFFFFFL
            } else if (type.width == 8) {
                bits = value.toRawBits()
            } else {
                throw CipException("不支持的浮点写入宽度: " + type.width)
            }
        } else if (type == ValueType.BOOL) {
            if (value != 0.0 && value != 1.0) {
                throw CipException("BOOL 只能写入 0 或 1")
            }
            bits = if (value != 0.0) 1 else 0
        } else {
            if (value != floor(value)) {
                throw CipException("整数类型不能写入小数: $value")
            }
            val v = value.toLong()
            if (type.unsigned) {
                if (v < 0) throw CipException("无符号类型不能写入负数")
                if (type.width < 8) {
                    val max = (1L shl (type.width * 8)) - 1
                    if (v > max) throw CipException("数值超出类型范围: $value")
                }
            } else if (type.width < 8) {
                val min = -(1L shl (type.width * 8 - 1))
                val max = (1L shl (type.width * 8 - 1)) - 1
                if (v < min || v > max) throw CipException("数值超出类型范围: $value")
            }
            bits = v
        }
        for (i in 0 until type.width) {
            out.writeByte(((bits ushr (8 * i)) and 0xFF).toInt())
        }
    }

    private fun registerSession() {
        val payload = byteArrayOf(1, 0, 0, 0)
        val response = sendCommand(CMD_REGISTER_SESSION, payload, 0)
        sessionHandle = response.session
        if (sessionHandle == 0L) {
            throw CipException("PLC 未分配 CIP 会话（RegisterSession 返回 0）")
        }
    }

    private fun sendRRData(cip: ByteArray): ByteArray {
        val payload = CipBuf(16 + cip.size)
        payload.writeLe32(0) // interface handle
        payload.writeLe16(0) // timeout
        payload.writeLe16(2) // item count
        payload.writeLe16(ITEM_NULL_ADDRESS) // null address item
        payload.writeLe16(0)
        payload.writeLe16(ITEM_UNCONNECTED_DATA)
        payload.writeLe16(cip.size)
        payload.write(cip)
        if ((cip.size and 1) == 1) payload.writeByte(0) // 字对齐

        val response = sendCommand(CMD_SEND_RR_DATA, payload.toByteArray(), sessionHandle)
        return extractCpfItem(response.payload, ITEM_UNCONNECTED_DATA, "SendRRData")
    }

    private fun sendUnitData(cip: ByteArray): ByteArray {
        if (!connectionOpen || targetConnectionId == 0L) {
            throw CipException("CIP 连接尚未建立")
        }
        val seq = sequence++ and 0xFFFF
        val payload = CipBuf(24 + cip.size)
        payload.writeLe32(0) // interface handle
        payload.writeLe16(0) // timeout
        payload.writeLe16(2) // item count
        payload.writeLe16(ITEM_CONNECTED_ADDRESS)
        payload.writeLe16(4)
        payload.writeLe32(targetConnectionId) // 目标 O->T 连接 ID
        payload.writeLe16(ITEM_CONNECTED_DATA)
        payload.writeLe16(2 + cip.size)
        payload.writeLe16(seq)
        payload.write(cip)
        if (((2 + cip.size) and 1) == 1) payload.writeByte(0)

        val response = sendCommand(CMD_SEND_UNIT_DATA, payload.toByteArray(), sessionHandle)
        val data = extractCpfItem(response.payload, ITEM_CONNECTED_DATA, "SendUnitData")
        if (data.size < 2) {
            throw CipException("SendUnitData 响应过短")
        }
        return data.copyOfRange(2, data.size)
    }

    /**
     * 打开 class-3 显式报文连接。先试 Large Forward Open，老设备退标准 16 位变体。
     */
    private fun forwardOpen(large: Boolean) {
        val request = buildForwardOpen(large)
        val reply = sendRRData(request)
        if (reply.size < 4) {
            throw CipException("Forward Open 响应过短")
        }
        val service = reply[0].toInt() and 0xFF
        if (service != 0xD4 && service != 0xDB) {
            throw CipException(
                "Forward Open 响应服务异常：0x" + hex2(service)
            )
        }
        val general = reply[2].toInt() and 0xFF
        val addSize = reply[3].toInt() and 0xFF
        if (general != 0) {
            var extra = ""
            if (addSize >= 2 && reply.size >= 4 + addSize) {
                val add = (reply[4].toInt() and 0xFF) or ((reply[5].toInt() and 0xFF) shl 8)
                extra = "（扩展状态 0x" + hex4(add) + "）"
            }
            throw CipException("Forward Open 失败：" + statusText(general) + extra, general)
        }
        val dataStart = 4 + addSize
        if (dataStart + 4 > reply.size) {
            throw CipException("Forward Open 响应缺少连接 ID")
        }
        targetConnectionId = le32(reply, dataStart)
        if (targetConnectionId == 0L) {
            throw CipException("Forward Open 成功但 PLC 返回的连接 ID 为 0")
        }
        connectionOpen = true
        sequence = 0
    }

    private fun buildForwardOpen(large: Boolean): ByteArray {
        val req = CipBuf(64)
        req.writeByte(if (large) SERVICE_LARGE_FORWARD_OPEN else SERVICE_FORWARD_OPEN)
        req.writeByte(0x02) // 路径长度（字）
        req.writeByte(0x20) // class 0x06（Connection Manager）
        req.writeByte(0x06)
        req.writeByte(0x24) // instance 0x01
        req.writeByte(0x01)

        req.writeByte(0x0A) // priority
        req.writeByte(0x05) // timeout ticks
        req.writeLe32(0) // O->T 连接 ID（由目标分配）
        req.writeLe32(0x00000001L) // T->O 连接 ID（本端分配）
        req.writeLe16(0x0001) // 连接序列号
        req.writeLe16(0x1234) // 发起方 vendor ID
        req.writeLe32(0x00000001L) // 发起方序列号
        req.writeByte(0x07) // timeout multiplier
        req.writeByte(0)
        req.writeByte(0)
        req.writeByte(0)

        val rpi = byteArrayOf(0x40, 0x42, 0x0F, 0x00) // 1,000,000 us
        req.write(rpi)
        if (large) {
            req.writeLe32(0x42000000L or 500) // 500 字节连接
        } else {
            req.writeLe16(0x4200 or 500)
        }
        req.write(rpi)
        if (large) {
            req.writeLe32(0x42000000L or 500)
        } else {
            req.writeLe16(0x4200 or 500)
        }
        req.writeByte(0xA3) // class 3，显式报文
        // 连接路径：Message Router，class 0x06 instance 0x01。
        req.writeByte(0x02) // 路径长度（字）
        req.writeByte(0x20)
        req.writeByte(0x06)
        req.writeByte(0x24)
        req.writeByte(0x01)
        return req.toByteArray()
    }

    private fun extractCpfItem(payload: ByteArray, wantedType: Int, name: String): ByteArray {
        if (payload.size < 8) {
            throw CipException("$name 响应过短")
        }
        val itemCount = u16(payload, 6)
        var off = 8
        for (i in 0 until itemCount) {
            if (off + 4 > payload.size) {
                throw CipException("$name 的 CPF 项目不完整")
            }
            val type = u16(payload, off)
            val len = u16(payload, off + 2)
            off += 4
            if (off + len > payload.size) {
                throw CipException("$name 的 CPF 数据长度越界")
            }
            if (type == wantedType) {
                return payload.copyOfRange(off, off + len)
            }
            off += len
            if ((len and 1) == 1) off++ // 项目填充
        }
        throw CipException("$name 响应中没有所需的数据项")
    }

    private fun sendCommand(command: Int, payload: ByteArray, session: Long): EncapResponse {
        val s = socket ?: throw CipException("TCP 连接未建立")
        contextCounter++
        val header = ByteArray(24)
        putLe16(header, 0, command)
        putLe16(header, 2, payload.size)
        putLe32(header, 4, session)
        putLe32(header, 8, 0)
        for (i in 0 until 8) {
            header[12 + i] = (contextCounter ushr (8 * i)).toByte()
        }
        putLe32(header, 20, 0)

        s.write(header)
        s.write(payload)
        s.flush()

        val replyHeader = ByteArray(24)
        s.readFully(replyHeader, 0, 24)
        val replyCommand = u16(replyHeader, 0)
        val length = u16(replyHeader, 2)
        if (length > MAX_ENCAPSULATION_LENGTH) {
            throw CipException("PLC 返回报文过大: $length")
        }
        val replyPayload = ByteArray(length)
        s.readFully(replyPayload, 0, length)

        val status = le32(replyHeader, 8).toInt()
        if (replyCommand != command) {
            throw CipException(
                "封装协议响应异常：命令 0x" + hex4(replyCommand) +
                    "（期望 0x" + hex4(command) + "）"
            )
        }
        if (status != 0) {
            throw CipException(
                "EtherNet/IP 封装错误：" + encapStatusText(status) +
                    "（0x" + status.toString(16).uppercase() + "）"
            )
        }
        val replySession = le32(replyHeader, 4)
        return EncapResponse(replySession, replyPayload)
    }

    /**
     * 构建标签路径。
     * 设备特例：0x91 符号段后，数组索引段为 0x29 + 0x00 填充 + 16 位小端索引
     * （标准 CIP 布局是 0x28 + 16 位；本设备需要 0x29 + 00，已对设备验证，勿改）。
     */
    private fun buildTagPath(tagIn: String?, index: Int): ByteArray {
        var base = tagIn?.trim() ?: ""
        val bracket = base.indexOf('[')
        if (bracket >= 0) {
            if (!base.endsWith("]")) {
                throw CipException("标签格式错误，应类似 A1 或 A1[0]")
            }
            base = base.substring(0, bracket)
        }
        if (base.isEmpty()) {
            throw CipException("标签名不能为空")
        }
        val name = base.toByteArray(Charsets.UTF_8)
        if (name.size > 255) {
            throw CipException("标签名过长（最多 255 字节）")
        }
        val path = CipBuf(name.size + 8)
        path.writeByte(0x91) // 符号段
        path.writeByte(name.size)
        path.write(name)
        if ((name.size and 1) == 1) path.writeByte(0)

        if (index <= 0xFFFF) {
            // 本设备（激光控制器）的数组索引段不是标准 CIP 布局：
            // 0x29 后先跟一个 0x00 填充字节，再跟 16 位小端索引。
            path.writeByte(0x29)
            path.writeByte(0x00)
            path.writeByte(index and 0xFF)
            path.writeByte((index ushr 8) and 0xFF)
        } else {
            path.writeByte(0x2A)
            path.writeByte(0x00)
            path.writeByte(index and 0xFF)
            path.writeByte((index ushr 8) and 0xFF)
            path.writeByte((index ushr 16) and 0xFF)
            path.writeByte((index ushr 24) and 0xFF)
        }
        return path.toByteArray()
    }

    override fun close() {
        val s = socket
        if (s != null && sessionHandle != 0L) {
            try {
                val header = ByteArray(24)
                putLe16(header, 0, CMD_UNREGISTER_SESSION)
                putLe16(header, 2, 0)
                putLe32(header, 4, sessionHandle)
                s.write(header)
                s.flush()
            } catch (_: Throwable) {
            }
        }
        if (s != null) {
            try {
                s.close()
            } catch (_: Throwable) {
            }
        }
        socket = null
        sessionHandle = 0
        connected = false
        connectionOpen = false
        targetConnectionId = 0
        sequence = 0
    }

    private fun typeMeta(code: Int): TypeMeta? = when (code) {
        0x00C1 -> TypeMeta(1, false, true) // BOOL（每元素一字节）
        0x00C2 -> TypeMeta(1, false, false) // SINT
        0x00C3 -> TypeMeta(2, false, false) // INT
        0x00C4 -> TypeMeta(4, false, false) // DINT
        0x00C5 -> TypeMeta(8, false, false) // LINT
        0x00C6 -> TypeMeta(1, false, true) // USINT
        0x00C7 -> TypeMeta(2, false, true) // UINT
        0x00C8 -> TypeMeta(4, false, true) // UDINT
        0x00C9 -> TypeMeta(8, false, true) // ULINT
        0x00CA -> TypeMeta(4, true, false) // REAL
        0x00CB -> TypeMeta(8, true, false) // LREAL
        0x00D1 -> TypeMeta(1, false, true) // BYTE
        0x00D2 -> TypeMeta(2, false, true) // WORD
        0x00D3 -> TypeMeta(4, false, true) // DWORD
        0x00D4 -> TypeMeta(8, false, true) // LWORD
        else -> null
    }

    private fun statusText(status: Int): String = when (status) {
        0x01 -> "连接失败"
        0x02 -> "资源不足"
        0x03 -> "参数值无效"
        0x04 -> "路径段错误（地址/标签名不正确）"
        0x05 -> "路径目标未知（PLC 中找不到该标签）"
        0x06 -> "路径长度不匹配"
        0x07 -> "路径语法错误"
        0x08 -> "设备不支持该服务"
        0x09 -> "属性值无效"
        0x0A -> "状态冲突"
        0x0B -> "对象已存在"
        0x0C -> "对象不存在"
        0x0D -> "权限不足"
        0x0E -> "设备状态冲突"
        0x0F -> "响应数据过大"
        0x10 -> "设备不支持"
        0x11 -> "存储空间不足"
        0x13 -> "数据不足"
        0x14 -> "不支持该属性"
        0x15 -> "数值超出范围"
        0x16 -> "对象状态冲突"
        0x1E -> "嵌入式服务错误"
        0x1F -> "连接丢失"
        0xFF -> "一般错误"
        else -> "CIP 错误 0x" + hex2(status)
    }

    private fun encapStatusText(status: Int): String = when (status) {
        0x01 -> "无效命令"
        0x02 -> "内存不足"
        0x03 -> "数据格式错误"
        0x64 -> "会话无效或已超时"
        0x65 -> "报文长度无效"
        0x69 -> "协议版本不支持"
        else -> "未知状态"
    }

    private fun safeMessage(e: Throwable): String {
        val m = e.message
        return if (m.isNullOrBlank()) e::class.simpleName ?: "未知错误" else m
    }

    companion object {
        private const val CMD_REGISTER_SESSION = 0x0065
        private const val CMD_UNREGISTER_SESSION = 0x0066
        private const val CMD_SEND_RR_DATA = 0x006F
        private const val CMD_SEND_UNIT_DATA = 0x0070

        private const val ITEM_NULL_ADDRESS = 0x0000
        private const val ITEM_UNCONNECTED_DATA = 0x00B2
        private const val ITEM_CONNECTED_ADDRESS = 0x00A1
        private const val ITEM_CONNECTED_DATA = 0x00B1

        private const val SERVICE_READ_TAG = 0x4C
        private const val SERVICE_READ_TAG_REPLY = 0xCC
        private const val SERVICE_WRITE_TAG = 0x4D
        private const val SERVICE_WRITE_TAG_REPLY = 0xCD
        private const val SERVICE_FORWARD_OPEN = 0x54
        private const val SERVICE_LARGE_FORWARD_OPEN = 0x5B

        private const val MAX_ENCAPSULATION_LENGTH = 1024 * 1024

        private fun decode4(raw: ByteArray, type: ValueType, count: Int): ArrayList<Any> {
            val out = ArrayList<Any>(count)
            for (i in 0 until count) {
                val off = i * 4
                if (off + 4 > raw.size) break
                val bits = TagChunk.le32(raw, off)
                out.add(
                    when {
                        type.floating -> Float.fromBits(bits.toInt()).toDouble()
                        type.unsigned -> bits
                        else -> bits.toInt().toLong()
                    }
                )
            }
            return out
        }

        private fun plausible(values: List<Any>, floating: Boolean): Boolean {
            for (v in values) {
                val d = (v as Number).toDouble()
                if (d.isNaN() || d.isInfinite()) return false
                if (abs(d) > 1e9) return false
                if (floating) {
                    if (d != 0.0 && abs(d) < 1e-30) return false
                }
            }
            return true
        }

        private fun hex2(v: Int): String = v.toString(16).uppercase().padStart(2, '0')

        private fun hex4(v: Int): String = v.toString(16).uppercase().padStart(4, '0')

        private fun u16(b: ByteArray, off: Int): Int =
            (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

        private fun le32(b: ByteArray, off: Int): Long =
            ((b[off].toLong() and 0xFF)) or
                ((b[off + 1].toLong() and 0xFF) shl 8) or
                ((b[off + 2].toLong() and 0xFF) shl 16) or
                ((b[off + 3].toLong() and 0xFF) shl 24)

        private fun le64(b: ByteArray, off: Int): Long =
            le32(b, off) or (le32(b, off + 4) shl 32)

        private fun putLe16(b: ByteArray, off: Int, v: Int) {
            b[off] = (v and 0xFF).toByte()
            b[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }

        private fun putLe32(b: ByteArray, off: Int, v: Long) {
            b[off] = (v and 0xFF).toByte()
            b[off + 1] = ((v ushr 8) and 0xFF).toByte()
            b[off + 2] = ((v ushr 16) and 0xFF).toByte()
            b[off + 3] = ((v ushr 24) and 0xFF).toByte()
        }
    }

    private data class EncapResponse(val session: Long, val payload: ByteArray)

    private data class TypeMeta(val width: Int, val floating: Boolean, val unsigned: Boolean)
}

/** 可增长的字节缓冲（替代 java.io.ByteArrayOutputStream）。 */
internal class CipBuf(initial: Int = 32) {
    private var data = ByteArray(initial.coerceAtLeast(1))
    private var size = 0

    fun writeByte(v: Int) {
        ensure(1)
        data[size++] = v.toByte()
    }

    fun writeLe16(v: Int) {
        ensure(2)
        data[size++] = (v and 0xFF).toByte()
        data[size++] = ((v ushr 8) and 0xFF).toByte()
    }

    fun writeLe32(v: Long) {
        ensure(4)
        data[size++] = (v and 0xFF).toByte()
        data[size++] = ((v ushr 8) and 0xFF).toByte()
        data[size++] = ((v ushr 16) and 0xFF).toByte()
        data[size++] = ((v ushr 24) and 0xFF).toByte()
    }

    fun write(bytes: ByteArray) {
        ensure(bytes.size)
        bytes.copyInto(data, size)
        size += bytes.size
    }

    fun toByteArray(): ByteArray = data.copyOf(size)

    private fun ensure(n: Int) {
        if (size + n > data.size) {
            var cap = data.size * 2
            while (cap < size + n) cap *= 2
            data = data.copyOf(cap)
        }
    }
}
