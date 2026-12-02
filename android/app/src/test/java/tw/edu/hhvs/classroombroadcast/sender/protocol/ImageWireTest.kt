package tw.edu.hhvs.classroombroadcast.sender.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ImageWireTest {
    @Test
    fun writesAndReadsExactCbi1AndCba1Frames() {
        val packet = BroadcastPacket(
            messageId = "20261130-150000-1234abcd",
            content = "附圖測試",
            durationSeconds = 15,
            timestamp = 1764500000L,
        )
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)

        val requestOut = ByteArrayOutputStream()
        ImageWire.writeMessage(requestOut, packet, fakePng)
        val wire = requestOut.toByteArray()

        // Verify raw header bytes match Windows C# "CBI1" + big-endian int32 lengths.
        assertEquals("CBI1", String(wire, 0, 4, Charsets.US_ASCII))
        val metaLen = ByteBuffer.wrap(wire, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        val imgLen = ByteBuffer.wrap(wire, 8, 4).order(ByteOrder.BIG_ENDIAN).int
        assertEquals(fakePng.size, imgLen)
        assertEquals(12 + metaLen + imgLen, wire.size)

        val decoded = ImageWire.readMessage(ByteArrayInputStream(wire))
        assertEquals(packet, decoded.packet)
        assertArrayEquals(fakePng, decoded.image)

        // Verify ACK frame "CBA1"
        val ack = AckPacket(
            messageId = packet.messageId,
            clientId = "PC-01",
            status = "Displayed",
            errorMessage = null,
            timestamp = 1764500001L,
        )
        val ackOut = ByteArrayOutputStream()
        ImageWire.writeAck(ackOut, ack)
        val ackWire = ackOut.toByteArray()
        assertEquals("CBA1", String(ackWire, 0, 4, Charsets.US_ASCII))

        val decodedAck = ImageWire.readAck(ByteArrayInputStream(ackWire))
        assertEquals(ack, decodedAck)
    }

    @Test
    fun rejectsBadMagicOrOversizedImage() {
        val badHeader = "BAD1\u0000\u0000\u0000\u0005".toByteArray(Charsets.ISO_8859_1) + "hello".toByteArray()
        assertThrows(InvalidProtocolDataException::class.java) {
            ImageWire.readAck(ByteArrayInputStream(badHeader))
        }

        val packet = BroadcastPacket("20261130-150000-1234abcd", "msg", 15, 1764500000L)
        val oversized = ByteArray(ImageWire.MAX_IMAGE_BYTES + 1)
        assertThrows(InvalidProtocolDataException::class.java) {
            ImageWire.writeMessage(ByteArrayOutputStream(), packet, oversized)
        }
    }

    @Test
    fun imageMessageImplementsStructuralEqualityAndHashCode() {
        val packet = BroadcastPacket("20261130-150000-1234abcd", "msg", 15, 1764500000L)
        val otherPacket = BroadcastPacket("20261130-150000-99999999", "msg", 15, 1764500000L)

        val a = ImageMessage(packet, byteArrayOf(1, 2, 3, 4))
        val b = ImageMessage(packet, byteArrayOf(1, 2, 3, 4))
        val diffBytes = ImageMessage(packet, byteArrayOf(1, 2, 3, 5))
        val diffPacket = ImageMessage(otherPacket, byteArrayOf(1, 2, 3, 4))

        assertEquals(a, a)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, diffBytes)
        assertNotEquals(a, diffPacket)
        assertNotEquals(a, "not-an-image-message")
    }
}
