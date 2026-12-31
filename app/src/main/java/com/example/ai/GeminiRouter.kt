package com.example.ai

import android.util.Log
import com.example.data.KeyStatus
import com.example.data.LocalSettingsStore
import com.example.data.StudioSettings
import com.example.data.VerificationReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val ROUTER_TAG = "GeminiRouter"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val RATE_LIMIT_COOLDOWN_MS = 60_000L
private const val INVALID_KEY_COOLDOWN_MS = 10 * 60_000L

data class GeminiRouteResult(
    val rawBody: String,
    val usedKeyIndex: Int,
    val usedModel: String,
    val rotatedMessage: String?
)

/**
 * Centralized Dual Auto-Rotation Engine (Multi-Key + Multi-Model Rotation)
 * handling all Gemini API requests across chat, voice, multimodal audits, and key verification.
 */
class GeminiRouter(
    private val settingsStore: LocalSettingsStore
) {
    private val sharedPool = ConnectionPool(4, 2, TimeUnit.MINUTES)

    private val client = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val fastClient = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val verifyClient = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val invalidKeyCooldowns = ConcurrentHashMap<String, Long>()
    private val keyModelCooldowns = ConcurrentHashMap<String, Long>()

    private val _keyStatuses = MutableStateFlow<Map<String, KeyStatus>>(emptyMap())
    val keyStatuses: StateFlow<Map<String, KeyStatus>> = _keyStatuses.asStateFlow()

    private val _activeModel = MutableStateFlow(settingsStore.settings.value.activeModelName)
    val activeModel: StateFlow<String> = _activeModel.asStateFlow()

    private val _routerStatus = MutableStateFlow<String?>(null)
    val routerStatus: StateFlow<String?> = _routerStatus.asStateFlow()

    fun buildModelChain(primaryModel: String, preferFastModelOrder: Boolean = false): List<String> {
        val cleanPrimary = primaryModel.trim().ifBlank { StudioSettings.DEFAULT_MODEL }
        val base = (listOf(cleanPrimary) + StudioSettings.FALLBACK_MODEL_PRIORITY).distinct()
        if (!preferFastModelOrder) return base
        // On slow 2G/3G networks, prioritize low-latency lite models first for instant replies
        val fastFirst = listOf("gemini-3.8-flash-lite", "gemini-3.5-flash-lite", "gemini-2.5-flash-lite")
        return (fastFirst.filter { it in base } + base).distinct()
    }

    fun clearRouterStatus() {
        _routerStatus.value = null
    }

    fun setRouterStatus(message: String?) {
        _routerStatus.value = message
    }

    fun resetHealthState() {
        invalidKeyCooldowns.clear()
        keyModelCooldowns.clear()
        _keyStatuses.value = emptyMap()
        _routerStatus.value = null
    }

    fun clearKeyStatus(key: String) {
        invalidKeyCooldowns.remove(key)
        keyModelCooldowns.keys.removeIf { it.startsWith("$key||") }
        val next = _keyStatuses.value.toMutableMap()
        next.remove(key)
        _keyStatuses.value = next
    }

    /**
     * Executes a Gemini generateContent JSON request using Dual Auto-Rotation:
     * 1) Key Rotation on HTTP 429, 401, 403 (or invalid API key error).
     * 2) Model Rotation on HTTP 404 (not available), 503 (overloaded), or when all keys hit 429 on a model.
     */
    suspend fun executeGenerateContent(
        payloadJson: String,
        overrideModels: List<String>? = null,
        updateActiveModel: Boolean = true,
        quietStatus: Boolean = false,
        preferFastModelOrder: Boolean = false,
        useFastClient: Boolean = false
    ): GeminiRouteResult = withContext(Dispatchers.IO) {
        val keys = settingsStore.getApiKeys()
        if (keys.isEmpty()) throw MissingApiKeyException()

        val activeHttpClient = if (useFastClient) fastClient else client
        val primaryModel = settingsStore.settings.value.selectedModel
        val modelChain = overrideModels?.takeIf { it.isNotEmpty() }
            ?: buildModelChain(primaryModel, preferFastModelOrder = preferFastModelOrder)
        val startKeyIdx = settingsStore.getActiveKeyIndex().coerceIn(0, keys.lastIndex)
        val now = System.currentTimeMillis()
        var lastError = "Unable to reach Gemini API."
        var anyRotationHappened = false
        var sawHardClientError: String? = null

        for (modelIdx in modelChain.indices) {
            val model = modelChain[modelIdx]
            var triedAnyKeyForModel = false
            var allKeysRateLimitedForModel = true

            // Try non-cooling keys first, starting from last active key index
            val candidateIndices = (0 until keys.size).map { (startKeyIdx + it) % keys.size }
            val orderedIndices = candidateIndices.sortedBy { idx ->
                val key = keys[idx]
                when {
                    isKeyInvalidCooling(key, now) -> 2
                    isKeyModelCooling(key, model, now) -> 1
                    else -> 0
                }
            }

            for (keyIdx in orderedIndices) {
                val apiKey = keys[keyIdx]
                if (isKeyInvalidCooling(apiKey, now)) {
                    anyRotationHappened = true
                    continue
                }
                triedAnyKeyForModel = true
                var shouldAdvanceModel = false

                val request = Request.Builder()
                    .url("$GEMINI_API_BASE/$model:generateContent")
                    .addHeader("x-goog-api-key", apiKey)
                    .post(payloadJson.toRequestBody(jsonMediaType))
                    .build()

                try {
                    activeHttpClient.newCall(request).execute().use { response ->
                        val rawBody = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            keyModelCooldowns.remove(cooldownKey(apiKey, model))
                            invalidKeyCooldowns.remove(apiKey)
                            updateKeyStatus(apiKey, KeyStatus.ACTIVE)
                            if (updateActiveModel) {
                                settingsStore.setActiveRoute(keyIdx, model)
                                _activeModel.value = model
                            }

                            val switched = anyRotationHappened || keyIdx != startKeyIdx || modelIdx > 0
                            val statusNote = if (switched && !quietStatus) {
                                "Switched to Key #${keyIdx + 1} • ${StudioSettings.shortModelName(model)}"
                            } else {
                                null
                            }
                            if (statusNote != null) {
                                _routerStatus.value = statusNote
                            }
                            return@withContext GeminiRouteResult(
                                rawBody = rawBody,
                                usedKeyIndex = keyIdx,
                                usedModel = model,
                                rotatedMessage = statusNote
                            )
                        }

                        val errorMsg = parseApiErrorMessage(rawBody, "HTTP ${response.code}")
                        lastError = errorMsg

                        when {
                            response.code == 404 -> {
                                Log.w(ROUTER_TAG, "Model $model unavailable (404); rotating to next model.")
                                anyRotationHappened = true
                                allKeysRateLimitedForModel = false
                                shouldAdvanceModel = true
                                if (!quietStatus) {
                                    _routerStatus.value = "Switched model from ${StudioSettings.shortModelName(model)}…"
                                }
                            }
                            response.code == 503 -> {
                                Log.w(ROUTER_TAG, "Model $model overloaded (503); rotating to next model.")
                                anyRotationHappened = true
                                allKeysRateLimitedForModel = false
                                shouldAdvanceModel = true
                                if (!quietStatus) {
                                    _routerStatus.value = "Model busy • rotating from ${StudioSettings.shortModelName(model)}…"
                                }
                            }
                            response.code == 429 || errorMsg.contains("quota", ignoreCase = true) ||
                                errorMsg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) -> {
                                Log.w(ROUTER_TAG, "Key #${keyIdx + 1} hit 429 on $model; cooling down & rotating key.")
                                keyModelCooldowns[cooldownKey(apiKey, model)] = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                                updateKeyStatus(apiKey, KeyStatus.RATE_LIMITED)
                                anyRotationHappened = true
                            }
                            response.code == 401 || response.code == 403 ||
                                (response.code == 400 && isInvalidKeyMessage(errorMsg)) -> {
                                Log.w(ROUTER_TAG, "Key #${keyIdx + 1} rejected (${response.code}); cooling down & rotating key.")
                                invalidKeyCooldowns[apiKey] = System.currentTimeMillis() + INVALID_KEY_COOLDOWN_MS
                                updateKeyStatus(apiKey, KeyStatus.INVALID)
                                anyRotationHappened = true
                                allKeysRateLimitedForModel = false
                            }
                            else -> {
                                sawHardClientError = "Gemini API error (${response.code}): $errorMsg"
                                allKeysRateLimitedForModel = false
                                shouldAdvanceModel = true
                                Log.w(ROUTER_TAG, "Non-rotatable error on $model key #${keyIdx + 1}: $errorMsg")
                            }
                        }
                    }

                    if (shouldAdvanceModel) {
                        if (sawHardClientError != null && modelIdx == modelChain.lastIndex) {
                            throw IllegalStateException(sawHardClientError)
                        }
                        break
                    }
                } catch (e: IllegalStateException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e.localizedMessage ?: "Network error contacting Gemini API."
                    allKeysRateLimitedForModel = false
                    anyRotationHappened = true
                    Log.w(ROUTER_TAG, "Request error on $model key #${keyIdx + 1}: $lastError")
                }
            }

            if (!triedAnyKeyForModel) {
                // Every key is currently in INVALID cooldown; don't spam remaining models
                break
            }
            if (allKeysRateLimitedForModel && modelIdx < modelChain.lastIndex) {
                _routerStatus.value = "All keys 429 on ${StudioSettings.shortModelName(model)} • rotating model…"
            }
        }

        throw IllegalStateException(
            sawHardClientError ?: "All keys & fallback models failed or hit rate limits: $lastError"
        )
    }

    /**
     * Tests every entered API key against the user's primary model and fallback chain.
     * Filters out invalid keys, records responding models, and returns a live VerificationReport.
     */
    suspend fun verifyKeys(
        rawKeys: List<String>,
        primaryModel: String
    ): VerificationReport = withContext(Dispatchers.IO) {
        val cleanKeys = rawKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanPrimary = primaryModel.trim().ifBlank { StudioSettings.DEFAULT_MODEL }
        if (cleanKeys.isEmpty()) {
            return@withContext VerificationReport(
                validKeys = emptyList(),
                removedInvalidCount = 0,
                rateLimitedKeysCount = 0,
                respondingModels = emptyList(),
                primaryModel = cleanPrimary,
                activeModel = cleanPrimary,
                bannerText = "",
                detailText = "Enter at least one Gemini API key to verify.",
                isSuccess = false
            )
        }

        // Fresh verification clears previous cooldowns
        invalidKeyCooldowns.clear()
        keyModelCooldowns.clear()

        val modelChain = buildModelChain(cleanPrimary)
        val pingPayload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "ok"))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().put("maxOutputTokens", 1)
            )
        }.toString()

        val validKeys = mutableListOf<String>()
        val respondingModels = linkedSetOf<String>()
        val nextStatuses = mutableMapOf<String, KeyStatus>()
        var invalidCount = 0
        var rateLimitedCount = 0

        for (apiKey in cleanKeys) {
            var keyVerified = false
            var keyRateLimited = false
            var keyInvalid = false

            for (model in modelChain) {
                val req = Request.Builder()
                    .url("$GEMINI_API_BASE/$model:generateContent")
                    .addHeader("x-goog-api-key", apiKey)
                    .post(pingPayload.toRequestBody(jsonMediaType))
                    .build()

                try {
                    verifyClient.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        val msg = parseApiErrorMessage(raw, "HTTP ${resp.code}")
                        when {
                            resp.isSuccessful -> {
                                keyVerified = true
                                respondingModels.add(model)
                            }
                            resp.code == 429 || msg.contains("quota", ignoreCase = true) ||
                                msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) -> {
                                // 429 confirms the API key is authenticated/valid, just rate-limited on this model
                                keyRateLimited = true
                            }
                            resp.code == 401 || resp.code == 403 ||
                                (resp.code == 400 && isInvalidKeyMessage(msg)) -> {
                                keyInvalid = true
                            }
                            resp.code == 404 || resp.code == 503 -> {
                                // Model unavailable or busy; try next fallback model with this same key
                            }
                            else -> {
                                // Keep trying fallback models before rejecting
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Transient network hiccup; try next model
                }

                if (keyVerified || keyInvalid) break
            }

            when {
                keyVerified -> {
                    validKeys.add(apiKey)
                    nextStatuses[apiKey] = if (validKeys.size == 1) KeyStatus.ACTIVE else KeyStatus.READY
                }
                keyRateLimited && !keyInvalid -> {
                    validKeys.add(apiKey)
                    rateLimitedCount++
                    nextStatuses[apiKey] = KeyStatus.RATE_LIMITED
                }
                else -> {
                    invalidCount++
                    nextStatuses[apiKey] = KeyStatus.INVALID
                }
            }
        }

        // Preserve statuses for UI visibility (invalid keys filtered out of saved pool)
        _keyStatuses.value = nextStatuses

        val chosenModel = respondingModels.firstOrNull() ?: cleanPrimary
        _activeModel.value = chosenModel

        if (validKeys.isEmpty()) {
            VerificationReport(
                validKeys = emptyList(),
                removedInvalidCount = invalidCount,
                rateLimitedKeysCount = 0,
                respondingModels = emptyList(),
                primaryModel = cleanPrimary,
                activeModel = cleanPrimary,
                bannerText = "",
                detailText = "No valid keys found ($invalidCount invalid). Check your Gemini API keys and try again.",
                isSuccess = false
            )
        } else {
            val parts = mutableListOf<String>()
            parts.add("${validKeys.size}/${cleanKeys.size} valid")
            if (invalidCount > 0) parts.add("$invalidCount removed")
            if (rateLimitedCount > 0) parts.add("$rateLimitedCount on 429 cooldown")
            if (respondingModels.isNotEmpty()) {
                parts.add("Ready: ${respondingModels.joinToString(", ") { StudioSettings.shortModelName(it) }}")
            } else {
                parts.add("Primary: ${StudioSettings.shortModelName(chosenModel)}")
            }

            VerificationReport(
                validKeys = validKeys,
                removedInvalidCount = invalidCount,
                rateLimitedKeysCount = rateLimitedCount,
                respondingModels = respondingModels.toList(),
                primaryModel = cleanPrimary,
                activeModel = chosenModel,
                bannerText = StudioSettings.VERIFIED_BANNER_TEXT,
                detailText = parts.joinToString(" • "),
                isSuccess = true
            )
        }
    }

    private fun isKeyInvalidCooling(key: String, now: Long): Boolean {
        val until = invalidKeyCooldowns[key] ?: return false
        if (now >= until) {
            invalidKeyCooldowns.remove(key)
            return false
        }
        return true
    }

    private fun isKeyModelCooling(key: String, model: String, now: Long): Boolean {
        val mapKey = cooldownKey(key, model)
        val until = keyModelCooldowns[mapKey] ?: return false
        if (now >= until) {
            keyModelCooldowns.remove(mapKey)
            return false
        }
        return true
    }

    private fun cooldownKey(apiKey: String, model: String): String = "$apiKey||$model"

    private fun updateKeyStatus(key: String, status: KeyStatus) {
        val next = _keyStatuses.value.toMutableMap()
        if (status == KeyStatus.ACTIVE) {
            next.entries.forEach { (k, v) ->
                if (v == KeyStatus.ACTIVE) next[k] = KeyStatus.READY
            }
        }
        next[key] = status
        _keyStatuses.value = next
    }

    private fun isInvalidKeyMessage(message: String): Boolean =
        message.contains("API key", ignoreCase = true) ||
            message.contains("API_KEY_INVALID", ignoreCase = true) ||
            message.contains("key not valid", ignoreCase = true)

    fun parseApiErrorMessage(raw: String, fallback: String): String =
        try {
            JSONObject(raw).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
}
