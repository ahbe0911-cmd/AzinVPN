package org.azin.vpn.domain
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class DnsObservationTest {
    private fun response(): ByteArray = ByteArrayOutputStream().also { b -> DataOutputStream(b).use { d ->
        d.writeShort(1234); d.writeShort(0x8180); d.writeShort(1); d.writeShort(1); d.writeShort(0); d.writeShort(0)
        d.writeByte(1); d.writeByte('x'.code); d.writeByte(0); d.writeShort(16); d.writeShort(1)
        d.writeShort(0xc00c); d.writeShort(16); d.writeShort(1); d.writeInt(60)
        val txt = "192.0.2.1"; d.writeShort(txt.length + 1); d.writeByte(txt.length); d.writeBytes(txt)
    } }.toByteArray()
    @Test fun validResponse() { assertEquals("192.0.2.1", DnsObservation.parseTxt(response(), 1234)) }
    @Test fun malformedResponse() { assertNull(DnsObservation.parseTxt(response(), 4321)); assertNull(DnsObservation.parseTxt(response().copyOf(20), 1234)) }
}
