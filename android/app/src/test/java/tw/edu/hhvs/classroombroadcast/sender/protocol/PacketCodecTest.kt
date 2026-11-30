package tw.edu.hhvs.classroombroadcast.sender.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketCodecTest {
    @Test
    fun broadcastPacketSerializesExactWindowsPascalCaseAndUtf8() {
        val packet = BroadcastPacket(
            messageId = "20261130-150000-a1b2c3d4",
            content = "請各班資訊股長下課後至資訊科辦公室領取材料。",
            durationSeconds = 15,
            timestamp = 1764500000L,
        )
        assertTrue(PacketCodec.isValid(packet))

        val bytes = PacketCodec.encodeBroadcast(packet)
        val json = String(bytes, Charsets.UTF_8)
        assertTrue(json.contains("\"MessageId\":\"20261130-150000-a1b2c3d4\""))
        assertTrue(json.contains("\"Content\":\"請各班資訊股長下課後至資訊科辦公室領取材料。\""))
        assertTrue(json.contains("\"DurationSeconds\":15"))
        assertTrue(json.contains("\"Timestamp\":1764500000"))
        assertFalse("UTF-8 CJK should not be unicode-escaped", json.contains("\\u"))
        assertTrue(bytes.size <= PacketCodec.MAX_BYTES)
    }

    @Test
    fun ackPacketDecodesWindowsJsonWithUnknownFields() {
        val raw = """
            {
              "MessageId": "20261130-150000-a1b2c3d4",
              "ClientId": "PC-211 (192.0.2.211)",
              "Status": "Received",
              "ErrorMessage": "QUEUED",
              "Timestamp": 1764500001,
              "FutureField": "ignored"
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val ack = PacketCodec.decodeAck(raw)
        assertNotNull(ack)
        assertTrue(PacketCodec.isValid(ack))
        assertEquals("PC-211 (192.0.2.211)", ack!!.clientId)
        assertEquals("Received", ack.status)
        assertEquals(AckDetails.QUEUED, ack.errorMessage)
    }

    @Test
    fun rejectsInvalidPacketsAndCorruptAck() {
        assertFalse(PacketCodec.isValid(BroadcastPacket("", "hi", 15, 1)))
        assertFalse(PacketCodec.isValid(BroadcastPacket("id", "   ", 15, 1)))
        assertFalse(PacketCodec.isValid(BroadcastPacket("id", "a".repeat(501), 15, 1)))
        assertFalse(PacketCodec.isValid(BroadcastPacket("id", "hi", 2, 1)))
        assertFalse(PacketCodec.isValid(BroadcastPacket("id", "hi", 3601, 1)))
        assertFalse(PacketCodec.isValid(BroadcastPacket("id", "hi", 15, 0)))

        assertFalse(PacketCodec.isValid(AckPacket("id", "pc", "UnknownStatus", null, 1)))
        assertNull(PacketCodec.decodeAck("{not valid json".toByteArray()))
    }

    @Test
    fun messageIdMatchesExpectedFormat() {
        val id = PacketCodec.newMessageId()
        assertTrue(Regex("""\d{8}-\d{6}-[0-9a-f]{8}""").matches(id))
    }
}
