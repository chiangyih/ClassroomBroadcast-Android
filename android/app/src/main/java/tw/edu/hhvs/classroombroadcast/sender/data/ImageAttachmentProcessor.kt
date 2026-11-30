package tw.edu.hhvs.classroombroadcast.sender.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import tw.edu.hhvs.classroombroadcast.sender.protocol.ImageWire
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

data class PreparedImage(
    val name: String,
    val bytes: ByteArray,
    val preview: Bitmap,
    val width: Int,
    val height: Int,
    val wasCompressed: Boolean,
)

class ImageAttachmentException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Loads an image from an Android content Uri, handles EXIF orientation, and ensures
 * the wire payload complies with Windows BroadcastReceiver limits:
 * JPEG or PNG, <= 512 KiB, width <= 1600 px, height <= 1600 px.
 */
object ImageAttachmentProcessor {
    private const val MAX_PREVIEW_DIMENSION = 860
    private const val MAX_INPUT_FILE_BYTES = 30L * 1024 * 1024
    private const val MAX_SOURCE_PIXELS = 64_000_000L

    private val PNG_MAGIC = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )
    private val JPEG_MAGIC = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(),
    )

    private val JPEG_LADDER = listOf(
        ImageWire.MAX_DIMENSION to 86,
        ImageWire.MAX_DIMENSION to 72,
        1200 to 78,
        960 to 75,
        800 to 75,
        640 to 70,
    )

    @Throws(IOException::class)
    fun fromUri(context: Context, uri: Uri): PreparedImage {
        val resolver = context.contentResolver
        val displayName = resolveDisplayName(context, uri)
        val rawBytes = resolver.openInputStream(uri)?.use { stream ->
            readBounded(stream, MAX_INPUT_FILE_BYTES, "來源圖片檔案過大（上限 30 MB）。")
        } ?: throw ImageAttachmentException("無法開啟選擇的圖片。")

        if (rawBytes.isEmpty()) {
            throw ImageAttachmentException("圖片內容為空。")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val rawWidth = bounds.outWidth
        val rawHeight = bounds.outHeight
        if (rawWidth < 1 || rawHeight < 1) {
            throw ImageAttachmentException("圖片格式不支援或檔案已損毀。")
        }
        if (rawWidth.toLong() * rawHeight.toLong() > MAX_SOURCE_PIXELS) {
            throw ImageAttachmentException("圖片解析度過高，請先裁切或縮小後再選擇。")
        }

        val orientation = readExifOrientation(rawBytes)
        val isPng = rawBytes.startsWith(PNG_MAGIC)
        val isJpeg = rawBytes.startsWith(JPEG_MAGIC)

        // Fast path: keep original PNG/JPEG untouched if already within receiver limits.
        if ((isPng || isJpeg) &&
            rawBytes.size <= ImageWire.MAX_IMAGE_BYTES &&
            rawWidth <= ImageWire.MAX_DIMENSION &&
            rawHeight <= ImageWire.MAX_DIMENSION
        ) {
            val preview = decodeScaledOriented(rawBytes, rawWidth, rawHeight, orientation, MAX_PREVIEW_DIMENSION)
            val rotated = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                orientation == ExifInterface.ORIENTATION_TRANSVERSE
            return PreparedImage(
                name = displayName,
                bytes = rawBytes,
                preview = preview,
                width = if (rotated) rawHeight else rawWidth,
                height = if (rotated) rawWidth else rawHeight,
                wasCompressed = false,
            )
        }

        // Compression path: safely downsample, bake EXIF orientation, and fit within 1600px & 512 KiB.
        val oriented = decodeScaledOriented(rawBytes, rawWidth, rawHeight, orientation, ImageWire.MAX_DIMENSION)
        val (encoded, finalWidth, finalHeight) = encodeWithinLimits(oriented)
        val preview = scaleDown(oriented, MAX_PREVIEW_DIMENSION)
        if (preview !== oriented) {
            oriented.recycle()
        }
        val finalName = if (displayName.endsWith(".jpg", true) ||
            displayName.endsWith(".jpeg", true) ||
            displayName.endsWith(".png", true)
        ) {
            displayName
        } else {
            "$displayName.jpg"
        }

        return PreparedImage(
            name = finalName,
            bytes = encoded,
            preview = preview,
            width = finalWidth,
            height = finalHeight,
            wasCompressed = true,
        )
    }

    private fun encodeWithinLimits(source: Bitmap): Triple<ByteArray, Int, Int> {
        // Try PNG first if lossless output already fits (matching Windows ClipboardImageEncoder).
        tryCompress(source, Bitmap.CompressFormat.PNG, 100)?.let { png ->
            return Triple(png, source.width, source.height)
        }

        for ((maxEdge, quality) in JPEG_LADDER) {
            val candidate = scaleDown(source, maxEdge)
            try {
                tryCompress(candidate, Bitmap.CompressFormat.JPEG, quality)?.let { jpeg ->
                    return Triple(jpeg, candidate.width, candidate.height)
                }
            } finally {
                if (candidate !== source) candidate.recycle()
            }
        }
        throw ImageAttachmentException("圖片壓縮後仍超過 512 KiB，請裁切或縮小後再選擇。")
    }

    private fun tryCompress(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(format, quality, out)) return null
        val bytes = out.toByteArray()
        return if (bytes.size in 1..ImageWire.MAX_IMAGE_BYTES) bytes else null
    }

    private fun decodeScaledOriented(
        rawBytes: ByteArray,
        rawWidth: Int,
        rawHeight: Int,
        orientation: Int,
        maxEdge: Int,
    ): Bitmap {
        var sampleSize = 1
        val maxDim = maxOf(rawWidth, rawHeight)
        while (maxDim / (sampleSize * 2) >= maxEdge) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, options)
            ?: throw ImageAttachmentException("無法解碼圖片內容。")

        val oriented = applyOrientation(decoded, orientation)
        if (oriented !== decoded) decoded.recycle()

        val scaled = scaleDown(oriented, maxEdge)
        if (scaled !== oriented) oriented.recycle()
        return scaled
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun readExifOrientation(rawBytes: ByteArray): Int =
        try {
            ExifInterface(ByteArrayInputStream(rawBytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        val cursor = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        } catch (_: SecurityException) {
            null
        }
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = it.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "附圖.jpg"
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i]) return false
        }
        return true
    }

    private fun readBounded(input: java.io.InputStream, maxBytes: Long, errorMessage: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) throw ImageAttachmentException(errorMessage)
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }
}
