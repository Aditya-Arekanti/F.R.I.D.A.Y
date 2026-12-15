package dev.jarvis.screencast

import android.content.Context
import java.util.UUID

object OwnerAudioToken {
    private const val PREFS = "jarvis_owner_calls"
    private const val TOKEN_KEY = "audio_token"

    fun get(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(TOKEN_KEY, null)
        if (!existing.isNullOrBlank()) return existing

        val created = UUID.randomUUID().toString().replace("-", "") +
            UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(TOKEN_KEY, created).apply()
        return created
    }
}
