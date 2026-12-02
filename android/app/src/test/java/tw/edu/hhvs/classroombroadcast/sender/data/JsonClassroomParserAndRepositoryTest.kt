package tw.edu.hhvs.classroombroadcast.sender.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import java.io.File
import java.io.InputStream

class JsonClassroomParserAndRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parsesBomJsonAndPreservesExtraFields() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val body = """
            [
              {
                "RoomId": "R01",
                "RoomName": "資訊一甲",
                "IpAddress": "192.0.2.211",
                "Port": 55000,
                "DefaultSelected": true,
                "Building": "資訊館"
              }
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = JsonClassroomParser.parseBytes(bom + body)
        assertEquals(1, parsed.size)
        assertEquals("資訊一甲", parsed[0].roomName)
        assertTrue(parsed[0].extraFields.containsKey("Building"))

        val roundTripped = JsonClassroomParser.parseBytes(JsonClassroomParser.serialize(parsed))
        assertEquals(parsed, roundTripped)
    }

    @Test
    fun repositoryCreatesBackupOnImportAndPreservesCorruptedFile() {
        val dir = tempFolder.newFolder("sender-data")
        val repo = ClassroomRepository(dir)
        assertEquals(ClassroomLoadResult.Empty, repo.load())

        val first = listOf(ClassroomTarget("R01", "教室一", "192.0.2.10", 55000, true))
        repo.saveImported(first)
        val loaded = repo.load()
        assertTrue(loaded is ClassroomLoadResult.Loaded)
        assertEquals(first, (loaded as ClassroomLoadResult.Loaded).rooms)

        val second = listOf(ClassroomTarget("R02", "教室二", "192.0.2.11", 55000, false))
        repo.saveImported(second)
        val backups = dir.listFiles { _, name -> name.endsWith(".bak") } ?: emptyArray()
        assertEquals(1, backups.size)

        // Corrupt the file and verify load() reports Corrupted without overwriting it.
        val configFile = File(dir, ClassroomRepository.FILE_NAME)
        configFile.writeText("{corrupted")
        val corruptedResult = repo.load()
        assertTrue(corruptedResult is ClassroomLoadResult.Corrupted)
        assertEquals("{corrupted", configFile.readText())
    }

    @Test
    fun trimsRoomIdAndRoomNameAndRejectsStringBoolean() {
        val trimmedJson = """
            [
              {
                "RoomId": " R01 ",
                "RoomName": " 資訊一甲 ",
                "IpAddress": "192.0.2.211",
                "Port": 55000,
                "DefaultSelected": false
              }
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = JsonClassroomParser.parseBytes(trimmedJson)
        assertEquals(1, parsed.size)
        assertEquals("R01", parsed[0].roomId)
        assertEquals("資訊一甲", parsed[0].roomName)
        assertFalse(parsed[0].defaultSelected)

        val duplicateAfterTrimJson = """
            [
              {
                "RoomId": " R01 ",
                "RoomName": "教室一",
                "IpAddress": "192.0.2.211",
                "Port": 55000,
                "DefaultSelected": true
              },
              {
                "RoomId": "R01",
                "RoomName": "教室二",
                "IpAddress": "192.0.2.212",
                "Port": 55000,
                "DefaultSelected": true
              }
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)
        assertThrows(ClassroomImportException::class.java) {
            JsonClassroomParser.parseBytes(duplicateAfterTrimJson)
        }

        val stringTrueJson = """
            [
              {
                "RoomId": "R01",
                "RoomName": "資訊一甲",
                "IpAddress": "192.0.2.211",
                "Port": 55000,
                "DefaultSelected": "true"
              }
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val trueEx = assertThrows(ClassroomImportException::class.java) {
            JsonClassroomParser.parseBytes(stringTrueJson)
        }
        assertTrue(trueEx.message!!.contains("DefaultSelected"))

        val stringFalseJson = """
            [
              {
                "RoomId": "R01",
                "RoomName": "資訊一甲",
                "IpAddress": "192.0.2.211",
                "Port": 55000,
                "DefaultSelected": "false"
              }
            ]
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val falseEx = assertThrows(ClassroomImportException::class.java) {
            JsonClassroomParser.parseBytes(stringFalseJson)
        }
        assertTrue(falseEx.message!!.contains("DefaultSelected"))
    }

    @Test
    fun repositoryRetainsOnlyLatestTenBackups() {
        val dir = tempFolder.newFolder("backup-retention")
        val repo = ClassroomRepository(dir)
        repo.saveImported(listOf(ClassroomTarget("R00", "教室0", "192.0.2.1", 55000, true)))

        var oldestBackupName: String? = null
        for (i in 1..12) {
            repo.saveImported(listOf(ClassroomTarget("R$i", "教室$i", "192.0.2.${i + 1}", 55000, true)))
            if (i == 1) {
                val firstBak = dir.listFiles { _, name ->
                    name.startsWith("${ClassroomRepository.FILE_NAME}.") && name.endsWith(".bak")
                }!!.single()
                oldestBackupName = firstBak.name
                firstBak.setLastModified(System.currentTimeMillis() - 60_000L)
            }
        }

        val backups = dir.listFiles { _, name ->
            name.startsWith("${ClassroomRepository.FILE_NAME}.") && name.endsWith(".bak")
        } ?: emptyArray()
        assertEquals(ClassroomRepository.MAX_BACKUP_FILES, backups.size)
        assertFalse(backups.any { it.name == oldestBackupName })
        assertTrue(backups.any { it.readText().contains("\"R11\"") })
    }

    @Test
    fun parserRejectsJsonStreamOverTenMegabytes() {
        val oversized = object : InputStream() {
            private var remaining = 10L * 1024 * 1024 + 1L

            override fun read(): Int {
                if (remaining <= 0L) return -1
                remaining--
                return ' '.code
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (remaining <= 0L) return -1
                val count = minOf(len.toLong(), remaining).toInt()
                b.fill(' '.code.toByte(), off, off + count)
                remaining -= count
                return count
            }
        }

        val ex = assertThrows(ClassroomImportException::class.java) {
            JsonClassroomParser.parse(oversized)
        }
        assertTrue(ex.message!!.contains("10 MB"))
    }
}
