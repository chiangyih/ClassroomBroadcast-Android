package tw.edu.hhvs.classroombroadcast.sender.model

import kotlinx.serialization.json.JsonElement

enum class DeliveryStatus(val label: String) {
    Idle("待命"),
    Sending("發送中 / 重試中"),
    Displayed("已確認：成功顯示"),
    Queued("已排隊，尚未顯示"),
    QueueFull("佇列已滿，未接受"),
    ReceivedOnly("已確認：僅收到未顯示"),
    Unconfirmed("未確認 (逾時)"),
    Cancelled("已取消等待"),
    ImageRejected("接收端拒收附圖"),
    ImageDisplayFailed("附圖顯示失敗");

    val needsAttention: Boolean
        get() = this == Unconfirmed ||
            this == QueueFull ||
            this == ReceivedOnly ||
            this == Cancelled ||
            this == ImageRejected ||
            this == ImageDisplayFailed
}

data class ClassroomTarget(
    val roomId: String,
    val roomName: String,
    val ipAddress: String,
    val port: Int = DEFAULT_PORT,
    val defaultSelected: Boolean = true,
    val extraFields: Map<String, JsonElement> = emptyMap(),
    val isTemporary: Boolean = false,
) {
    /** Unique key for UI list identity; temporary target uses a dedicated key. */
    val key: String
        get() = if (isTemporary) "__temporary__" else roomId

    companion object {
        const val DEFAULT_PORT = 55000
    }
}

data class TargetRuntimeState(
    val target: ClassroomTarget,
    val isSelected: Boolean = target.defaultSelected,
    val status: DeliveryStatus = DeliveryStatus.Idle,
    val attemptCount: Int = 0,
    val maxAttempts: Int = 0,
    val remoteClientId: String = "",
    val lastAckTime: String = "",
) {
    val attemptText: String
        get() = if (maxAttempts == 0) "—" else "$attemptCount / $maxAttempts"
}

data class BroadcastSettings(
    val maxRetries: Int = DEFAULT_MAX_RETRIES,
    val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    val durationSeconds: Int = DEFAULT_DURATION_SECONDS,
) {
    fun isValid(): Boolean =
        maxRetries in 0..20 &&
            timeoutMs in 100..60_000 &&
            durationSeconds in 3..3600

    companion object {
        const val DEFAULT_MAX_RETRIES = 3
        const val DEFAULT_TIMEOUT_MS = 1500
        const val DEFAULT_DURATION_SECONDS = 15
    }
}

enum class ResultScope(val label: String) {
    All("所有目標"),
    Selected("目前勾選"),
    LastRound("最近一次發送"),
    Issues("未確認／失敗"),
}
