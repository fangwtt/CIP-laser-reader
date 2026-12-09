package com.dsh.cipreader.core.cip

/**
 * CIP / EtherNet/IP 协议或设备错误（CipException.java 的 Kotlin 移植）。
 * generalStatus 为 CIP 通用状态码，非 CIP 错误时为 -1。
 */
class CipException(
    message: String,
    val generalStatus: Int = -1,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * 远端在读取中途关闭连接（对应 java.io.EOFException 语义）。
 * CipSocket.readFully 在读到长度前遇到 EOF 时抛出本异常。
 */
class CipEofException(message: String) : CipException(message)
