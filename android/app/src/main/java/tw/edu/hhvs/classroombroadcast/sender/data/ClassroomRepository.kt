package tw.edu.hhvs.classroombroadcast.sender.data

import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

sealed interface ClassroomLoadResult {
    data object Empty : ClassroomLoadResult
    data class Loaded(val rooms: List<ClassroomTarget>) : ClassroomLoadResult
    data class Corrupted(val message: String) : ClassroomLoadResult
}

/**
 * Atomic file repository for classrooms.json with .bak backup on full import replacement.
 */
class ClassroomRepository(private val dataDir: File) {
    private val configFile: File
        get() = File(dataDir, FILE_NAME)

    private val backupFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")

    fun load(): ClassroomLoadResult {
        val file = configFile
        if (!file.exists()) return ClassroomLoadResult.Empty
        return try {
            val bytes = file.readBytes()
            val rooms = JsonClassroomParser.parseBytes(bytes)
            ClassroomLoadResult.Loaded(rooms)
        } catch (e: ClassroomImportException) {
            ClassroomLoadResult.Corrupted("教室設定檔格式錯誤，原檔已保留。請匯入正確的 Excel 或 JSON 清單。（${e.message}）")
        } catch (e: IOException) {
            ClassroomLoadResult.Corrupted("無法讀取教室設定檔：${e.message}")
        }
    }

    @Throws(IOException::class)
    fun saveImported(rooms: List<ClassroomTarget>) {
        if (rooms.isEmpty()) throw IllegalArgumentException("匯入清單不可空白。")
        writeAtomically(rooms, createBackup = true)
    }

    @Throws(IOException::class)
    fun saveRooms(rooms: List<ClassroomTarget>) {
        if (rooms.isEmpty()) {
            // Allow deleting the last classroom cleanly.
            val file = configFile
            if (file.exists()) {
                createBackupIfPresent(file)
                file.delete()
            }
            return
        }
        writeAtomically(rooms, createBackup = false)
    }

    private fun writeAtomically(rooms: List<ClassroomTarget>, createBackup: Boolean) {
        if (!dataDir.exists() && !dataDir.mkdirs()) {
            throw IOException("無法建立設定檔目錄。")
        }
        val bytes = JsonClassroomParser.serialize(rooms)
        val tempFile = File(dataDir, ".classrooms.${UUID.randomUUID().toString().replace("-", "")}.tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            val target = configFile
            if (createBackup && target.exists()) {
                createBackupIfPresent(target)
            }
            try {
                Files.move(
                    tempFile.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: IOException) {
                Files.move(
                    tempFile.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun createBackupIfPresent(target: File) {
        val stamp = LocalDateTime.now().format(backupFormatter)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        val backup = File(dataDir, "$FILE_NAME.$stamp.$suffix.bak")
        Files.copy(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        pruneOldBackups(keepFile = backup)
    }

    private fun pruneOldBackups(keepFile: File) {
        val others = dataDir.listFiles { file ->
            file.isFile &&
                file.name.startsWith("$FILE_NAME.") &&
                file.name.endsWith(".bak") &&
                file.name != keepFile.name
        } ?: return

        val stale = others
            .sortedWith(
                compareByDescending<File> { it.lastModified() }
                    .thenByDescending { it.name },
            )
            .drop(MAX_BACKUP_FILES - 1)

        for (old in stale) {
            old.delete()
        }
    }

    companion object {
        const val FILE_NAME = "classrooms.json"
        const val MAX_BACKUP_FILES = 10
    }
}
