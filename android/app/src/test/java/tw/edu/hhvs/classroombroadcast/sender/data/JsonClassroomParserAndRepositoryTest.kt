package tw.edu.hhvs.classroombroadcast.sender.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import java.io.File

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
}
