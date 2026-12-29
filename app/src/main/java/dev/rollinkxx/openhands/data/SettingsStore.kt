package dev.rollinkxx.openhands.data

import android.content.Context

data class ApiSettings(
    val baseUrl: String,
    val apiKey: String,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("openhands_settings", Context.MODE_PRIVATE)

    fun load(): ApiSettings? {
        val key = prefs.getString("api_key", null)?.trim().orEmpty()
        if (key.isEmpty()) return null
        val base = prefs.getString("base_url", DEFAULT_BASE_URL)?.trim().orEmpty()
        return ApiSettings(base.ifEmpty { DEFAULT_BASE_URL }, key)
    }

    fun save(baseUrl: String, apiKey: String) {
        val base = baseUrl.trim().trimEnd('/').ifEmpty { DEFAULT_BASE_URL }
        prefs.edit()
            .putString("base_url", base)
            .putString("api_key", apiKey.trim())
            .apply()
    }

    fun clear() {
        prefs.edit().remove("api_key").apply()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://app.all-hands.dev"
    }
}
