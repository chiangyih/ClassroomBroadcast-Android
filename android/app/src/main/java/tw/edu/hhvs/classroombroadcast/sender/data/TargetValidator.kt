package tw.edu.hhvs.classroombroadcast.sender.data

import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.TargetRuntimeState

object TargetValidator {
    const val MAX_ID_OR_NAME_LENGTH = 100
    const val RESERVED_TEMPORARY_ID = "__temporary__"

    fun isValidRoomId(id: String?): Boolean =
        !id.isNullOrBlank() &&
            id.length <= MAX_ID_OR_NAME_LENGTH &&
            id.none { it.isISOControl() } &&
            !id.trim().equals(RESERVED_TEMPORARY_ID, ignoreCase = true)

    fun isValidRoomName(name: String?): Boolean =
        !name.isNullOrBlank() && name.length <= MAX_ID_OR_NAME_LENGTH && name.none { it.isISOControl() }

    fun isValidPort(port: Int): Boolean = port in 1..65535

    /**
     * Parses a strict dotted-decimal IPv4 unicast address (rejecting leading zeros, 0/8, and 224/4+).
     * Matches Windows TemporaryTarget.TryCreate rules.
     */
    fun parseUnicastIpv4(text: String?): Result<String> {
        if (text.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("請輸入臨時目標的 IPv4 位址。"))
        }
        val parts = text.trim().split('.')
        if (parts.size != 4) {
            return Result.failure(IllegalArgumentException("請輸入標準 IPv4 位址，使用四組以小數點分隔的數字。"))
        }
        val octets = IntArray(4)
        for (i in 0..3) {
            val octet = parseOctet(parts[i])
                ?: return Result.failure(IllegalArgumentException("請輸入標準 IPv4 位址，使用四組以小數點分隔的數字。"))
            octets[i] = octet
        }
        if (octets[0] == 0 || octets[0] >= 224) {
            return Result.failure(
                IllegalArgumentException("臨時目標必須是 IPv4 單播位址，不能是未指定、多播或廣播位址。"),
            )
        }
        return Result.success("${octets[0]}.${octets[1]}.${octets[2]}.${octets[3]}")
    }

    fun createTemporaryTarget(
        ipText: String?,
        existingRooms: List<TargetRuntimeState>,
    ): Result<ClassroomTarget> {
        val ip = parseUnicastIpv4(ipText).getOrElse { return Result.failure(it) }
        val conflict = existingRooms.any { state ->
            state.isSelected &&
                !state.target.isTemporary &&
                state.target.port == ClassroomTarget.DEFAULT_PORT &&
                state.target.ipAddress == ip
        }
        if (conflict) {
            return Result.failure(
                IllegalArgumentException("臨時目標與已勾選教室的 IP 和連接埠相同；請取消該教室的勾選或改用另一個位址。"),
            )
        }
        return Result.success(
            ClassroomTarget(
                roomId = "temporary",
                roomName = "臨時目標",
                ipAddress = ip,
                port = ClassroomTarget.DEFAULT_PORT,
                defaultSelected = true,
                isTemporary = true,
            ),
        )
    }

    fun validateNewClassroom(
        roomId: String,
        roomName: String,
        ipText: String,
        portText: String,
        defaultSelected: Boolean,
        existingRooms: List<ClassroomTarget>,
    ): Result<ClassroomTarget> {
        val trimmedId = roomId.trim()
        val trimmedName = roomName.trim()
        if (trimmedId.equals(RESERVED_TEMPORARY_ID, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("教室 ID 不可使用系統保留字「$RESERVED_TEMPORARY_ID」。"))
        }
        if (!isValidRoomId(trimmedId)) {
            return Result.failure(IllegalArgumentException("教室 ID 不可空白、超過 100 個字元或包含控制字元。"))
        }
        if (existingRooms.any { it.roomId.equals(trimmedId, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("教室 ID「$trimmedId」已存在。"))
        }
        if (!isValidRoomName(trimmedName)) {
            return Result.failure(IllegalArgumentException("教室名稱不可空白、超過 100 個字元或包含控制字元。"))
        }
        val ip = parseUnicastIpv4(ipText).getOrElse {
            return Result.failure(IllegalArgumentException("請輸入有效的標準 IPv4 單播位址。"))
        }
        val port = portText.trim().toIntOrNull()
        if (port == null || !isValidPort(port)) {
            return Result.failure(IllegalArgumentException("連接埠須為 1–65535 的整數。"))
        }
        if (existingRooms.any { it.ipAddress == ip && it.port == port }) {
            return Result.failure(IllegalArgumentException("此 IP 與連接埠組合已存在於清單中。"))
        }
        return Result.success(
            ClassroomTarget(
                roomId = trimmedId,
                roomName = trimmedName,
                ipAddress = ip,
                port = port,
                defaultSelected = defaultSelected,
            ),
        )
    }

    fun hasDuplicateIpForImage(selected: List<ClassroomTarget>): Boolean =
        selected.map { it.ipAddress }.distinct().size != selected.size

    private fun parseOctet(part: String): Int? {
        if (part.isEmpty() || part.length > 3) return null
        if (part.length > 1 && part[0] == '0') return null
        if (part.any { it !in '0'..'9' }) return null
        val value = part.toIntOrNull() ?: return null
        return if (value in 0..255) value else null
    }
}
