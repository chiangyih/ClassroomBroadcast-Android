package tw.edu.hhvs.classroombroadcast.sender.data

import android.content.Context
import tw.edu.hhvs.classroombroadcast.sender.model.BroadcastSettings

class SenderPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): BroadcastSettings {
        val loaded = BroadcastSettings(
            maxRetries = prefs.getInt(KEY_MAX_RETRIES, BroadcastSettings.DEFAULT_MAX_RETRIES),
            timeoutMs = prefs.getInt(KEY_TIMEOUT_MS, BroadcastSettings.DEFAULT_TIMEOUT_MS),
            durationSeconds = prefs.getInt(KEY_DURATION_SECONDS, BroadcastSettings.DEFAULT_DURATION_SECONDS),
        )
        return if (loaded.isValid()) loaded else BroadcastSettings()
    }

    fun saveSettings(settings: BroadcastSettings) {
        if (!settings.isValid()) return
        prefs.edit()
            .putInt(KEY_MAX_RETRIES, settings.maxRetries)
            .putInt(KEY_TIMEOUT_MS, settings.timeoutMs)
            .putInt(KEY_DURATION_SECONDS, settings.durationSeconds)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "classroom_broadcast_sender_prefs"
        private const val KEY_MAX_RETRIES = "max_retries"
        private const val KEY_TIMEOUT_MS = "timeout_ms"
        private const val KEY_DURATION_SECONDS = "duration_seconds"
    }
}
