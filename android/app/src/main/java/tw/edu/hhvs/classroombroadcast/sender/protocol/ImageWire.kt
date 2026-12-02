package tw.edu.hhvs.classroombroadcast.sender.protocol

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ImageMessage(
    val packet: BroadcastPacket,
    val image: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImageMessage) return false
        return packet == other.packet && image.contentEquals(other.image)
    }

    override fun hashCode(): Int = 31 * packet.hashCode() + image.contentHashCode()
}

class InvalidProtocolDataException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Wire-compatible implementation of ClassroomBroadcast's TCP image notification protocol (CBI1 / CBA1).
 */
object ImageWire {
    const val PORT = 55000
    const val MAX_IMAGE_BYTES = 512 * 1024
    const val MAX_DIMENSION = 1600
    const val INVALID_IMAGE = "INVALID_IMAGE"
    const val DISPLAY_FAILED = "DISPLAY_FAILED"

    private const val MAX_METADATA_BYTES = 4096
    private const val REQUEST_HEADER_BYTES = 12
    private const val ACK_HEADER_BYTES = 8

    private val REQUEST_MAGIC = byteArrayOf('C'.code.toByte(), 'B'.code.toByte(), 'I'.code.toByte(), '1'.code.toByte())
    private val ACK_MAGIC = byteArrayOf('C'.code.toByte(), 'B'.code.toByte(), 'A'.code.toByte(), '1'.code.toByte())

    @Throws(IOException::class)
    fun writeMessage(output: OutputStream, packet: BroadcastPacket, image: ByteArray) {
        if (!PacketCodec.isValid(packet) || image.size !in 1..MAX_IMAGE_BYTES) {
            throw InvalidProtocolDataException("附圖通知的訊息或圖片大小無效。")
        }
        val metadata = PacketCodec.encodeBroadcast(packet)
        if (metadata.size > MAX_METADATA_BYTES) {
            throw InvalidProtocolDataException("附圖通知的文字資料過大。")
        }

        val header = ByteBuffer.allocate(REQUEST_HEADER_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .put(REQUEST_MAGIC)
            .putInt(metadata.size)
            .putInt(image.size)
            .array()

        output.write(header)
        output.write(metadata)
        output.write(image)
        output.flush()
    }

    @Throws(IOException::class)
    fun readMessage(input: InputStream): ImageMessage {
        val header = readExactly(input, REQUEST_HEADER_BYTES)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(4).also { buffer.get(it) }
        val metadataLength = buffer.int
        val imageLength = buffer.int

        if (!magic.contentEquals(REQUEST_MAGIC) ||
            metadataLength !in 1..MAX_METADATA_BYTES ||
            imageLength !in 1..MAX_IMAGE_BYTES
        ) {
            throw InvalidProtocolDataException("附圖通知的標頭或長度無效。")
        }

        val metadata = readExactly(input, metadataLength)
        val packet = PacketCodec.decodeBroadcast(metadata)
        if (!PacketCodec.isValid(packet)) {
            throw InvalidProtocolDataException("附圖通知的文字資料無效。")
        }

        val image = readExactly(input, imageLength)
        return ImageMessage(packet!!, image)
    }

    @Throws(IOException::class)
    fun writeAck(output: OutputStream, ack: AckPacket) {
        if (!PacketCodec.isValid(ack)) {
            throw InvalidProtocolDataException("附圖通知的回覆無效。")
        }
        val body = PacketCodec.encodeAck(ack)
        if (body.size > PacketCodec.MAX_BYTES) {
            throw InvalidProtocolDataException("附圖通知的回覆過大。")
        }

        val header = ByteBuffer.allocate(ACK_HEADER_BYTES)
            .order(ByteOrder.BIG_ENDIAN)
            .put(ACK_MAGIC)
            .putInt(body.size)
            .array()

        output.write(header)
        output.write(body)
        output.flush()
    }

    @Throws(IOException::class)
    fun readAck(input: InputStream): AckPacket {
        val header = readExactly(input, ACK_HEADER_BYTES)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(4).also { buffer.get(it) }
        val length = buffer.int

        if (!magic.contentEquals(ACK_MAGIC) || length !in 1..PacketCodec.MAX_BYTES) {
            throw InvalidProtocolDataException("附圖通知的回覆標頭無效。")
        }

        val body = readExactly(input, length)
        val ack = PacketCodec.decodeAck(body)
        if (!PacketCodec.isValid(ack)) {
            throw InvalidProtocolDataException("附圖通知的回覆無效。")
        }
        return ack!!
    }

    @Throws(IOException::class)
    private fun readExactly(input: InputStream, size: Int): ByteArray {
        val result = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val read = input.read(result, offset, size - offset)
            if (read == -1) throw EOFException("串流提前結束。")
            offset += read
        }
        return result
    }
}
