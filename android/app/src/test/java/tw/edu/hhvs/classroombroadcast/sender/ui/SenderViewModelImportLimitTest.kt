package tw.edu.hhvs.classroombroadcast.sender.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.hhvs.classroombroadcast.sender.data.ClassroomImportException
import java.io.ByteArrayInputStream
import java.io.InputStream

class SenderViewModelImportLimitTest {
    @Test
    fun readImportBytesBoundedAllowsUpToLimitAndRejectsOversizedStream() {
        val sample = "hello classroom".toByteArray(Charsets.UTF_8)
        val ok = SenderViewModel.readImportBytesBounded(
            input = ByteArrayInputStream(sample),
            maxBytes = sample.size.toLong(),
        )
        assertArrayEquals(sample, ok)

        val customLimitEx = assertThrows(ClassroomImportException::class.java) {
            SenderViewModel.readImportBytesBounded(
                input = ByteArrayInputStream(sample),
                maxBytes = sample.size.toLong() - 1L,
            )
        }
        assertTrue(customLimitEx.message!!.contains("10 MB"))

        val overDefaultLimitStream = RepeatByteInputStream(
            totalBytes = SenderViewModel.MAX_IMPORT_FILE_BYTES + 1L,
            value = ' '.code.toByte(),
        )
        val defaultLimitEx = assertThrows(ClassroomImportException::class.java) {
            SenderViewModel.readImportBytesBounded(overDefaultLimitStream)
        }
        assertTrue(defaultLimitEx.message!!.contains("10 MB"))
    }

    private class RepeatByteInputStream(
        private val totalBytes: Long,
        private val value: Byte,
    ) : InputStream() {
        private var remaining = totalBytes

        override fun read(): Int {
            if (remaining <= 0L) return -1
            remaining--
            return value.toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (remaining <= 0L) return -1
            val count = minOf(len.toLong(), remaining).toInt()
            b.fill(value, off, off + count)
            remaining -= count
            return count
        }
    }
}
