package tw.edu.hhvs.classroombroadcast.sender.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * Parses and serializes Windows-compatible classrooms.json files, preserving extra JSON fields
 * and stripping optional UTF-8 BOM.
 */
object JsonClassroomParser {
    private const val MAX_FILE_BYTES = 10L * 1024 * 1024
    private const val MAX_ROWS = 1000
    private val KNOWN_KEYS = setOf("RoomId", "RoomName", "IpAddress", "Port", "DefaultSelected")

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    @Throws(IOException::class)
    fun parse(input: InputStream): List<ClassroomTarget> {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > MAX_FILE_BYTES) {
                throw ClassroomImportException("JSON 設定檔不可超過 10 MB。")
            }
            out.write(buf, 0, read)
        }
        return parseBytes(out.toByteArray())
    }

    @Throws(IOException::class)
    fun parseBytes(bytes: ByteArray): List<ClassroomTarget> {
        val offset = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0
        val text = String(bytes, offset, bytes.size - offset, Charsets.UTF_8)

        val root = try {
            prettyJson.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw ClassroomImportException("教室設定檔 JSON 格式錯誤。", e)
        } catch (e: IllegalArgumentException) {
            throw ClassroomImportException("教室設定檔 JSON 格式錯誤。", e)
        }

        val array = try {
            root.jsonArray
        } catch (e: IllegalArgumentException) {
            throw ClassroomImportException("教室設定檔根節點須為 JSON 陣列。", e)
        }

        if (array.isEmpty()) {
            throw ClassroomImportException("教室清單為空。")
        }
        if (array.size > MAX_ROWS) {
            throw ClassroomImportException("最多可匯入 $MAX_ROWS 間教室。")
        }

        val rooms = ArrayList<ClassroomTarget>(array.size)
        val seenIds = HashSet<String>()
        val seenEndpoints = HashSet<String>()

        array.forEachIndexed { idx, element ->
            val obj = try {
                element.jsonObject
            } catch (e: IllegalArgumentException) {
                throw ClassroomImportException("第 ${idx + 1} 筆教室資料格式錯誤。", e)
            }

            val id = obj.stringField("RoomId")?.trim()
            val name = obj.stringField("RoomName")?.trim()
            val ipRaw = obj.stringField("IpAddress")
            val port = obj.intField("Port")
            val defaultSelected = obj.booleanField("DefaultSelected", defaultValue = true)

            if (!TargetValidator.isValidRoomId(id) || !seenIds.add(id!!.lowercase())) {
                throw ClassroomImportException("第 ${idx + 1} 筆資料的教室 ID 空白、無效或重複。")
            }
            if (!TargetValidator.isValidRoomName(name)) {
                throw ClassroomImportException("第 ${idx + 1} 筆資料的教室名稱無效。")
            }
            val ip = TargetValidator.parseUnicastIpv4(ipRaw).getOrElse {
                throw ClassroomImportException("第 ${idx + 1} 筆資料的 IPv4 位址無效。")
            }
            if (port == null || !TargetValidator.isValidPort(port)) {
                throw ClassroomImportException("第 ${idx + 1} 筆資料的連接埠無效。")
            }
            if (!seenEndpoints.add("$ip:$port")) {
                throw ClassroomImportException("第 ${idx + 1} 筆資料的 IP 與連接埠重複。")
            }

            val extras = obj.filterKeys { it !in KNOWN_KEYS }
            rooms.add(
                ClassroomTarget(
                    roomId = id,
                    roomName = name!!,
                    ipAddress = ip,
                    port = port,
                    defaultSelected = defaultSelected,
                    extraFields = extras,
                ),
            )
        }
        return rooms
    }

    fun serialize(rooms: List<ClassroomTarget>): ByteArray {
        val array = JsonArray(
            rooms.map { room ->
                val map = LinkedHashMap<String, JsonElement>()
                map["RoomId"] = JsonPrimitive(room.roomId)
                map["RoomName"] = JsonPrimitive(room.roomName)
                map["IpAddress"] = JsonPrimitive(room.ipAddress)
                map["Port"] = JsonPrimitive(room.port)
                map["DefaultSelected"] = JsonPrimitive(room.defaultSelected)
                for ((k, v) in room.extraFields) {
                    if (k !in KNOWN_KEYS) map[k] = v
                }
                JsonObject(map)
            },
        )
        return prettyJson.encodeToString(JsonArray.serializer(), array).toByteArray(Charsets.UTF_8)
    }

    private fun JsonObject.stringField(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return if (primitive.isString) primitive.content else null
    }

    private fun JsonObject.intField(key: String): Int? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return if (!primitive.isString) primitive.intOrNull else null
    }

    private fun JsonObject.booleanField(key: String, defaultValue: Boolean): Boolean {
        val element = this[key] ?: return defaultValue
        val primitive = element as? JsonPrimitive
            ?: throw ClassroomImportException("$key 欄位須為布林值。")
        if (primitive.isString) {
            throw ClassroomImportException("$key 欄位須為布林值。")
        }
        return primitive.booleanOrNull
            ?: throw ClassroomImportException("$key 欄位須為布林值。")
    }
}
