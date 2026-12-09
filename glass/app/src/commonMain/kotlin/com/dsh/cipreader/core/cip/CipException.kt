package com.dsh.cipreader.core.cip

/**
 * CIP / EtherNet/IP 协议或设备错误（CipException.java 的 Kotlin 移植）。
 * generalStatus 为 CIP 通用状态码，非 CIP 错误时为 -1。
 */
open class CipException(
    message: String,
    val generalStatus: Int = -1,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * 传输层错误（CipSocket actual 抛出的网络/超时错误，
 * 对应 Java 版 CipClient 中 IOException 分支）。
 */
open class CipIoException(message: String) : CipException(message)

/**
 * 远端在读取中途关闭连接（对应 java.io.EOFException 语义）。
 * CipSocket.readFully 在读到长度前遇到 EOF 时抛出本异常。
 */
class CipEofException(message: String) : CipIoException(message)
