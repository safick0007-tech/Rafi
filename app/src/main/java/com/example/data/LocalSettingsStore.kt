package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

class LocalSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<StudioSettings> = _settings.asStateFlow()

    private fun readSettings(): StudioSettings {
        val rawKeys = prefs.getString(KEY_API_KEYS, "[]") ?: "[]"
        val keys = mutableListOf<String>()
        try {
            val arr = JSONArray(rawKeys)
            for (i in 0 until arr.length()) {
                val k = arr.optString(i).trim()
                if (k.isNotEmpty() && !keys.contains(k)) {
                    keys.add(k)
                }
            }
        } catch (_: Exception) {
            // Reset safely if corrupted
        }
        val activeIdx = prefs.getInt(KEY_ACTIVE_INDEX, 0)
            .coerceIn(0, (keys.size - 1).coerceAtLeast(0))
        val model = prefs.getString(KEY_MODEL, StudioSettings.DEFAULT_MODEL)
            ?.takeIf { it.isNotBlank() } ?: StudioSettings.DEFAULT_MODEL

        return StudioSettings(
            preferredLanguage = TargetLanguage.fromWire(prefs.getString(KEY_LANG, null)),
            voiceEnabled = prefs.getBoolean(KEY_VOICE_ENABLED, true),
            defaultMode = MeetingMode.fromWire(prefs.getString(KEY_DEFAULT_MODE, null)),
            selectedModel = model,
            apiKeys = keys,
            activeKeyIndex = activeIdx
        )
    }

    fun updatePreferences(
        preferredLanguage: TargetLanguage,
        voiceEnabled: Boolean,
        defaultMode: MeetingMode,
        selectedModel: String,
        apiKeys: List<String>
    ) {
        val cleanKeys = apiKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val arr = JSONArray()
        cleanKeys.forEach { arr.put(it) }
        val activeIdx = _settings.value.activeKeyIndex.coerceIn(0, (cleanKeys.size - 1).coerceAtLeast(0))

        prefs.edit()
            .putString(KEY_LANG, preferredLanguage.wireValue)
            .putBoolean(KEY_VOICE_ENABLED, voiceEnabled)
            .putString(KEY_DEFAULT_MODE, defaultMode.wireValue)
            .putString(KEY_MODEL, selectedModel)
            .putString(KEY_API_KEYS, arr.toString())
            .putInt(KEY_ACTIVE_INDEX, activeIdx)
            .apply()

        _settings.value = StudioSettings(
            preferredLanguage = preferredLanguage,
            voiceEnabled = voiceEnabled,
            defaultMode = defaultMode,
            selectedModel = selectedModel,
            apiKeys = cleanKeys,
            activeKeyIndex = activeIdx
        )
    }

    fun setActiveKeyIndex(index: Int) {
        val keys = _settings.value.apiKeys
        if (keys.isEmpty()) return
        val safeIdx = ((index % keys.size) + keys.size) % keys.size
        prefs.edit().putInt(KEY_ACTIVE_INDEX, safeIdx).apply()
        _settings.value = _settings.value.copy(activeKeyIndex = safeIdx)
    }

    fun getApiKeys(): List<String> = _settings.value.apiKeys

    fun getActiveKeyIndex(): Int = _settings.value.activeKeyIndex

    private companion object {
        const val PREFS_NAME = "creator_crew_local_prefs"
        const val KEY_LANG = "preferred_language"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val KEY_DEFAULT_MODE = "default_mode"
        const val KEY_MODEL = "selected_model"
        const val KEY_API_KEYS = "gemini_api_keys_json"
        const val KEY_ACTIVE_INDEX = "gemini_active_key_index"
    }
}
