package com.dsh.cipreader.core.cip

/**
 * 同步阻塞 TCP 通道（跨平台）。
 * - androidMain actual：java.net.Socket（connect 超时 + soTimeout 均为 timeoutMs）。
 * - iosMain actual：NWConnection + dispatch semaphore 包成阻塞式（Network 框架）。
 *
 * 异常约定：所有方法失败时抛 [CipException]；[readFully] 在读到 length 字节前
 * 对端关闭连接时抛 [CipEofException]（对应 java.io.EOFException 语义）。
 *
 * 本类只在 CipClient 内使用，且 CipClient 限定在单条 io 线程访问。
 */
expect class CipSocket(host: String, port: Int) {

    /** 建立连接；连接与后续读写的超时均为 timeoutMs 毫秒（调用方固定传 8000/4000）。 */
    @Throws(CipException::class)
    fun connect(timeoutMs: Int)

    /** 阻塞读取恰好 length 字节写入 buffer[offset..offset+length)。 */
    @Throws(CipException::class)
    fun readFully(buffer: ByteArray, offset: Int, length: Int)

    /** 阻塞写出全部字节。 */
    @Throws(CipException::class)
    fun write(bytes: ByteArray)

    /** 冲刷输出缓冲。 */
    @Throws(CipException::class)
    fun flush()

    /** 关闭连接（幂等）。 */
    fun close()

    /** 底层通道是否处于已连接状态。 */
    fun isConnected(): Boolean

    /** 底层通道是否已关闭。 */
    fun isClosed(): Boolean
}
