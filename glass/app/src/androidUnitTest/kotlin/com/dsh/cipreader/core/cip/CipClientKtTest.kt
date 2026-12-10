package com.dsh.cipreader.core.cip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kotlin 协议层回归：连本机 mock CIP 服务器验证握手/读/写。 */
class CipClientKtTest {

    @Test
    fun readWriteAgainstMock() {
        val port = System.getProperty("cip.test.port")?.toIntOrNull() ?: 44827
        val client = CipClient("127.0.0.1", port, 4000, true)
        client.connect()
        assertTrue(client.isConnected())

        val first = client.readTag("A1", 0, 1, ValueType.AUTO)
        assertEquals("REAL", first.typeName)
        assertEquals("1", first.format(0))

        val run = client.readTag("A1", 298, 5, ValueType.AUTO)
        assertEquals("75.5", run.format(0))
        assertEquals("76.5", run.format(4))

        client.writeTag("A1", 300, ValueType.REAL, doubleArrayOf(123.5))
        val written = client.readTag("A1", 300, 1, ValueType.AUTO)
        assertEquals("123.5", written.format(0))

        client.writeTag("A", 7, ValueType.REAL, doubleArrayOf(1.0))
        assertEquals("1", client.readTag("A", 7, 1, ValueType.AUTO).format(0))

        client.close()
        assertTrue(true)
    }
}
