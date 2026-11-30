package tw.edu.hhvs.classroombroadcast.sender.protocol

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
data class BroadcastPacket(
    @SerialName("MessageId") val messageId: String,
    @SerialName("Content") val content: String,
    @SerialName("DurationSeconds") val durationSeconds: Int,
    @SerialName("Timestamp") val timestamp: Long,
)

@Serializable
data class AckPacket(
    @SerialName("MessageId") val messageId: String,
    @SerialName("ClientId") val clientId: String,
    @SerialName("Status") val status: String,
    @SerialName("ErrorMessage") val errorMessage: String? = null,
    @SerialName("Timestamp") val timestamp: Long,
)

object AckDetails {
    const val QUEUED = "QUEUED"
    const val QUEUE_FULL = "QUEUE_FULL"
}

object PacketCodec {
    const val MAX_BYTES = 1400
    const val MAX_CONTENT_LENGTH = 500
    const val MAX_MESSAGE_ID_LENGTH = 100

    private val idTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    @OptIn(ExperimentalSerializationApi::class)
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun isValid(packet: BroadcastPacket?): Boolean =
        packet != null &&
            packet.messageId.isNotBlank() &&
            packet.messageId.length <= MAX_MESSAGE_ID_LENGTH &&
            packet.content.isNotBlank() &&
            packet.content.length <= MAX_CONTENT_LENGTH &&
            packet.durationSeconds in 3..3600 &&
            packet.timestamp > 0

    fun isValid(ack: AckPacket?): Boolean =
        ack != null &&
            ack.messageId.isNotBlank() &&
            ack.clientId.isNotBlank() &&
            (ack.status == "Displayed" || ack.status == "Received") &&
            ack.timestamp > 0

    fun encodeBroadcast(packet: BroadcastPacket): ByteArray =
        json.encodeToString(BroadcastPacket.serializer(), packet).toByteArray(Charsets.UTF_8)

    fun decodeBroadcast(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): BroadcastPacket? =
        try {
            val text = String(bytes, offset, length, Charsets.UTF_8)
            json.decodeFromString(BroadcastPacket.serializer(), text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    fun encodeAck(ack: AckPacket): ByteArray =
        json.encodeToString(AckPacket.serializer(), ack).toByteArray(Charsets.UTF_8)

    fun decodeAck(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): AckPacket? =
        try {
            val text = String(bytes, offset, length, Charsets.UTF_8)
            json.decodeFromString(AckPacket.serializer(), text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    fun newMessageId(now: LocalDateTime = LocalDateTime.now()): String {
        val shortUuid = UUID.randomUUID().toString().replace("-", "").take(8)
        return "${now.format(idTimeFormatter)}-$shortUuid"
    }
}
