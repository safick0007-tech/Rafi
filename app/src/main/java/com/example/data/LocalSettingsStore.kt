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

    private fun parseJsonStringList(raw: String): List<String> {
        val result = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val k = arr.optString(i).trim()
                if (k.isNotEmpty() && !result.contains(k)) {
                    result.add(k)
                }
            }
        } catch (_: Exception) {
            // Reset safely if corrupted
        }
        return result
    }

    private fun readSettings(): StudioSettings {
        val keys = parseJsonStringList(prefs.getString(KEY_API_KEYS, "[]") ?: "[]")
        val activeIdx = prefs.getInt(KEY_ACTIVE_INDEX, 0)
            .coerceIn(0, (keys.size - 1).coerceAtLeast(0))
        val model = prefs.getString(KEY_MODEL, StudioSettings.DEFAULT_MODEL)
            ?.takeIf { it.isNotBlank() } ?: StudioSettings.DEFAULT_MODEL
        val activeModel = prefs.getString(KEY_ACTIVE_MODEL, model)
            ?.takeIf { it.isNotBlank() } ?: model
        val isVerified = keys.isNotEmpty() && prefs.getBoolean(KEY_VERIFIED, false)
        val banner = if (isVerified) {
            prefs.getString(KEY_VERIFIED_BANNER, StudioSettings.VERIFIED_BANNER_TEXT).orEmpty()
        } else {
            ""
        }
        val detail = if (isVerified) {
            prefs.getString(KEY_VERIFIED_DETAIL, "").orEmpty()
        } else {
            ""
        }

        val groqKeys = parseJsonStringList(prefs.getString(KEY_GROQ_KEYS, "[]") ?: "[]")
        val groqActiveIdx = prefs.getInt(KEY_GROQ_ACTIVE_INDEX, 0)
            .coerceIn(0, (groqKeys.size - 1).coerceAtLeast(0))
        val groqModel = prefs.getString(KEY_GROQ_MODEL, StudioSettings.DEFAULT_GROQ_MODEL)
            ?.takeIf { it.isNotBlank() } ?: StudioSettings.DEFAULT_GROQ_MODEL
        val groqActiveModel = prefs.getString(KEY_GROQ_ACTIVE_MODEL, groqModel)
            ?.takeIf { it.isNotBlank() } ?: groqModel
        val groqVerified = groqKeys.isNotEmpty() && prefs.getBoolean(KEY_GROQ_VERIFIED, false)
        val groqBanner = if (groqVerified) {
            prefs.getString(KEY_GROQ_VERIFIED_BANNER, StudioSettings.GROQ_VERIFIED_BANNER_TEXT).orEmpty()
        } else {
            ""
        }
        val groqDetail = if (groqVerified) {
            prefs.getString(KEY_GROQ_VERIFIED_DETAIL, "").orEmpty()
        } else {
            ""
        }

        return StudioSettings(
            preferredLanguage = TargetLanguage.fromWire(prefs.getString(KEY_LANG, null)),
            voiceEnabled = prefs.getBoolean(KEY_VOICE_ENABLED, true),
            defaultMode = MeetingMode.fromWire(prefs.getString(KEY_DEFAULT_MODE, null)),
            selectedModel = model,
            activeModelName = activeModel,
            apiKeys = keys,
            activeKeyIndex = activeIdx,
            isVerified = isVerified,
            verificationBanner = banner,
            verificationDetail = detail,
            groqApiKeys = groqKeys,
            groqActiveKeyIndex = groqActiveIdx,
            selectedGroqModel = groqModel,
            groqActiveModelName = groqActiveModel,
            isGroqVerified = groqVerified,
            groqVerificationBanner = groqBanner,
            groqVerificationDetail = groqDetail
        )
    }

    fun updatePreferences(
        preferredLanguage: TargetLanguage,
        voiceEnabled: Boolean,
        defaultMode: MeetingMode,
        selectedModel: String,
        apiKeys: List<String>,
        isVerified: Boolean = _settings.value.isVerified,
        verificationBanner: String = _settings.value.verificationBanner,
        verificationDetail: String = _settings.value.verificationDetail,
        activeModelName: String = selectedModel
    ) {
        val cleanKeys = apiKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanModel = selectedModel.trim().ifBlank { StudioSettings.DEFAULT_MODEL }
        val cleanActiveModel = activeModelName.trim().ifBlank { cleanModel }
        val arr = JSONArray()
        cleanKeys.forEach { arr.put(it) }
        val activeIdx = _settings.value.activeKeyIndex.coerceIn(0, (cleanKeys.size - 1).coerceAtLeast(0))
        val safeVerified = cleanKeys.isNotEmpty() && isVerified

        prefs.edit()
            .putString(KEY_LANG, preferredLanguage.wireValue)
            .putBoolean(KEY_VOICE_ENABLED, voiceEnabled)
            .putString(KEY_DEFAULT_MODE, defaultMode.wireValue)
            .putString(KEY_MODEL, cleanModel)
            .putString(KEY_ACTIVE_MODEL, cleanActiveModel)
            .putString(KEY_API_KEYS, arr.toString())
            .putInt(KEY_ACTIVE_INDEX, activeIdx)
            .putBoolean(KEY_VERIFIED, safeVerified)
            .putString(KEY_VERIFIED_BANNER, if (safeVerified) verificationBanner else "")
            .putString(KEY_VERIFIED_DETAIL, if (safeVerified) verificationDetail else "")
            .apply()

        _settings.value = _settings.value.copy(
            preferredLanguage = preferredLanguage,
            voiceEnabled = voiceEnabled,
            defaultMode = defaultMode,
            selectedModel = cleanModel,
            activeModelName = cleanActiveModel,
            apiKeys = cleanKeys,
            activeKeyIndex = activeIdx,
            isVerified = safeVerified,
            verificationBanner = if (safeVerified) verificationBanner else "",
            verificationDetail = if (safeVerified) verificationDetail else ""
        )
    }

    fun updateGroqSettings(
        groqKeys: List<String>,
        selectedGroqModel: String,
        isVerified: Boolean = _settings.value.isGroqVerified,
        verificationBanner: String = _settings.value.groqVerificationBanner,
        verificationDetail: String = _settings.value.groqVerificationDetail,
        activeModelName: String = selectedGroqModel
    ) {
        val cleanKeys = groqKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanModel = selectedGroqModel.trim().ifBlank { StudioSettings.DEFAULT_GROQ_MODEL }
        val cleanActiveModel = activeModelName.trim().ifBlank { cleanModel }
        val arr = JSONArray()
        cleanKeys.forEach { arr.put(it) }
        val activeIdx = _settings.value.groqActiveKeyIndex.coerceIn(0, (cleanKeys.size - 1).coerceAtLeast(0))
        val safeVerified = cleanKeys.isNotEmpty() && isVerified

        prefs.edit()
            .putString(KEY_GROQ_KEYS, arr.toString())
            .putInt(KEY_GROQ_ACTIVE_INDEX, activeIdx)
            .putString(KEY_GROQ_MODEL, cleanModel)
            .putString(KEY_GROQ_ACTIVE_MODEL, cleanActiveModel)
            .putBoolean(KEY_GROQ_VERIFIED, safeVerified)
            .putString(KEY_GROQ_VERIFIED_BANNER, if (safeVerified) verificationBanner else "")
            .putString(KEY_GROQ_VERIFIED_DETAIL, if (safeVerified) verificationDetail else "")
            .apply()

        _settings.value = _settings.value.copy(
            groqApiKeys = cleanKeys,
            groqActiveKeyIndex = activeIdx,
            selectedGroqModel = cleanModel,
            groqActiveModelName = cleanActiveModel,
            isGroqVerified = safeVerified,
            groqVerificationBanner = if (safeVerified) verificationBanner else "",
            groqVerificationDetail = if (safeVerified) verificationDetail else ""
        )
    }

    fun clearKeysAndVerification() {
        prefs.edit()
            .putString(KEY_API_KEYS, "[]")
            .putInt(KEY_ACTIVE_INDEX, 0)
            .putBoolean(KEY_VERIFIED, false)
            .putString(KEY_VERIFIED_BANNER, "")
            .putString(KEY_VERIFIED_DETAIL, "")
            .apply()
        _settings.value = _settings.value.copy(
            apiKeys = emptyList(),
            activeKeyIndex = 0,
            isVerified = false,
            verificationBanner = "",
            verificationDetail = "",
            activeModelName = _settings.value.selectedModel
        )
    }

    fun clearGroqKeysAndVerification() {
        prefs.edit()
            .putString(KEY_GROQ_KEYS, "[]")
            .putInt(KEY_GROQ_ACTIVE_INDEX, 0)
            .putBoolean(KEY_GROQ_VERIFIED, false)
            .putString(KEY_GROQ_VERIFIED_BANNER, "")
            .putString(KEY_GROQ_VERIFIED_DETAIL, "")
            .apply()
        _settings.value = _settings.value.copy(
            groqApiKeys = emptyList(),
            groqActiveKeyIndex = 0,
            isGroqVerified = false,
            groqVerificationBanner = "",
            groqVerificationDetail = "",
            groqActiveModelName = _settings.value.selectedGroqModel
        )
    }

    fun setActiveRoute(keyIndex: Int, modelName: String) {
        val keys = _settings.value.apiKeys
        if (keys.isEmpty()) return
        val safeIdx = ((keyIndex % keys.size) + keys.size) % keys.size
        val cleanModel = modelName.trim().ifBlank { _settings.value.selectedModel }
        prefs.edit()
            .putInt(KEY_ACTIVE_INDEX, safeIdx)
            .putString(KEY_ACTIVE_MODEL, cleanModel)
            .apply()
        _settings.value = _settings.value.copy(
            activeKeyIndex = safeIdx,
            activeModelName = cleanModel
        )
    }

    fun setActiveGroqRoute(keyIndex: Int, modelName: String) {
        val keys = _settings.value.groqApiKeys
        if (keys.isEmpty()) return
        val safeIdx = ((keyIndex % keys.size) + keys.size) % keys.size
        val cleanModel = modelName.trim().ifBlank { _settings.value.selectedGroqModel }
        prefs.edit()
            .putInt(KEY_GROQ_ACTIVE_INDEX, safeIdx)
            .putString(KEY_GROQ_ACTIVE_MODEL, cleanModel)
            .apply()
        _settings.value = _settings.value.copy(
            groqActiveKeyIndex = safeIdx,
            groqActiveModelName = cleanModel
        )
    }

    fun getApiKeys(): List<String> = _settings.value.apiKeys

    fun getActiveKeyIndex(): Int = _settings.value.activeKeyIndex

    fun getGroqApiKeys(): List<String> = _settings.value.groqApiKeys

    fun getGroqActiveKeyIndex(): Int = _settings.value.groqActiveKeyIndex

    // Default FALSE so agents listen 100% to the creator's words instead of commenting on camera
    fun isVisionEnabled(): Boolean = prefs.getBoolean(KEY_VISION_ENABLED, false)

    fun setVisionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VISION_ENABLED, enabled).apply()
    }

    // Default TRUE so all 6 agents naturally banter round after round until told to stop
    fun isUnlimitedDiscussionEnabled(): Boolean = prefs.getBoolean(KEY_UNLIMITED_DISCUSSION, true)

    fun setUnlimitedDiscussionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UNLIMITED_DISCUSSION, enabled).apply()
    }

    private companion object {
        const val PREFS_NAME = "creator_crew_local_prefs"
        const val KEY_LANG = "preferred_language"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val KEY_DEFAULT_MODE = "default_mode"
        const val KEY_MODEL = "selected_model"
        const val KEY_ACTIVE_MODEL = "active_model_name"
        const val KEY_API_KEYS = "gemini_api_keys_json"
        const val KEY_ACTIVE_INDEX = "gemini_active_key_index"
        const val KEY_VERIFIED = "gemini_keys_verified"
        const val KEY_VERIFIED_BANNER = "gemini_verified_banner"
        const val KEY_VERIFIED_DETAIL = "gemini_verified_detail"

        const val KEY_GROQ_KEYS = "groq_api_keys_json"
        const val KEY_GROQ_ACTIVE_INDEX = "groq_active_key_index"
        const val KEY_GROQ_MODEL = "groq_selected_model"
        const val KEY_GROQ_ACTIVE_MODEL = "groq_active_model_name"
        const val KEY_GROQ_VERIFIED = "groq_keys_verified"
        const val KEY_GROQ_VERIFIED_BANNER = "groq_verified_banner"
        const val KEY_GROQ_VERIFIED_DETAIL = "groq_verified_detail"

        const val KEY_VISION_ENABLED = "live_vision_enabled"
        const val KEY_UNLIMITED_DISCUSSION = "unlimited_discussion_enabled"
    }
}
