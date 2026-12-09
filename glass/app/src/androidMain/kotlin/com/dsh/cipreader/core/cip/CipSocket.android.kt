package com.dsh.cipreader.core.cip

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Android actual：java.net.Socket 阻塞实现。
 * connect(timeoutMs) 同时设置连接超时与 soTimeout；readFully 早断抛 [CipEofException]。
 */
actual class CipSocket actual constructor(host: String, port: Int) {

    private val mHost = host
    private val mPort = port

    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: BufferedOutputStream? = null

    @Throws(CipException::class)
    actual fun connect(timeoutMs: Int) {
        close()
        val s = Socket()
        try {
            s.tcpNoDelay = true
            s.keepAlive = true
            s.connect(InetSocketAddress(mHost, mPort), timeoutMs)
            s.soTimeout = timeoutMs
            socket = s
            input = DataInputStream(BufferedInputStream(s.getInputStream()))
            output = BufferedOutputStream(s.getOutputStream())
        } catch (e: IOException) {
            try {
                s.close()
            } catch (_: Throwable) {
            }
            socket = null
            input = null
            output = null
            throw CipIoException("连接失败：" + messageOf(e))
        }
    }

    @Throws(CipException::class)
    actual fun readFully(buffer: ByteArray, offset: Int, length: Int) {
        val input = input ?: throw CipIoException("TCP 连接未建立")
        try {
            input.readFully(buffer, offset, length)
        } catch (e: EOFException) {
            throw CipEofException("PLC 关闭了连接")
        } catch (e: SocketTimeoutException) {
            throw CipIoException("读取超时（${length} 字节未收全）")
        } catch (e: IOException) {
            throw CipIoException("读取失败：" + messageOf(e))
        }
    }

    @Throws(CipException::class)
    actual fun write(bytes: ByteArray) {
        val output = output ?: throw CipIoException("TCP 连接未建立")
        try {
            output.write(bytes)
        } catch (e: IOException) {
            throw CipIoException("写入失败：" + messageOf(e))
        }
    }

    @Throws(CipException::class)
    actual fun flush() {
        val output = output ?: throw CipIoException("TCP 连接未建立")
        try {
            output.flush()
        } catch (e: IOException) {
            throw CipIoException("写入失败：" + messageOf(e))
        }
    }

    actual fun close() {
        try {
            socket?.close()
        } catch (_: Throwable) {
        }
        socket = null
        input = null
        output = null
    }

    actual fun isConnected(): Boolean =
        socket?.isConnected == true && socket?.isClosed == false

    actual fun isClosed(): Boolean = socket?.isClosed ?: true

    private fun messageOf(e: IOException): String {
        val m = e.message
        return if (m.isNullOrBlank()) e.javaClass.simpleName else m
    }
}
