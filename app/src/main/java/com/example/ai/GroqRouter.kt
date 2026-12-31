package com.example.ai

import android.util.Log
import com.example.data.KeyStatus
import com.example.data.LocalSettingsStore
import com.example.data.StudioSettings
import com.example.data.TargetLanguage
import com.example.data.VerificationReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val GROQ_TAG = "GroqRouter"
private const val GROQ_TRANSCRIBE_URL = "https://api.groq.com/openai/v1/audio/transcriptions"
private const val GROQ_CHAT_URL = "https://api.groq.com/openai/v1/chat/completions"
private const val GROQ_RATE_LIMIT_COOLDOWN_MS = 45_000L
private const val GROQ_INVALID_COOLDOWN_MS = 10 * 60_000L

data class GroqChatResult(
    val contentJson: String,
    val usedKeyIndex: Int,
    val usedModel: String,
    val rotatedMessage: String?
)

/**
 * Ultra-low-latency Groq Turbo Engine with Dual Auto-Rotation (multi-key + multi-model):
 * - Whisper (`whisper-large-v3-turbo` -> `whisper-large-v3`) transcribes Bengali/Banglish/English in ~0.3s
 * - Fast LLM (`llama-3.3-70b-versatile` / `openai/gpt-oss-120b` / `qwen/qwen3-32b` / `llama-3.1-8b-instant`)
 *   routes the 6-agent studio meeting in ~0.4s with strict JSON output.
 */
class GroqRouter(
    private val settingsStore: LocalSettingsStore
) {
    private val sharedPool = ConnectionPool(4, 2, TimeUnit.MINUTES)

    private val client = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(14, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val verifyClient = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val wavMediaType = "audio/wav".toMediaType()

    private val invalidKeyCooldowns = ConcurrentHashMap<String, Long>()
    private val keyModelCooldowns = ConcurrentHashMap<String, Long>()

    private val _keyStatuses = MutableStateFlow<Map<String, KeyStatus>>(emptyMap())
    val keyStatuses: StateFlow<Map<String, KeyStatus>> = _keyStatuses.asStateFlow()

    private val _activeModel = MutableStateFlow(settingsStore.settings.value.groqActiveModelName)
    val activeModel: StateFlow<String> = _activeModel.asStateFlow()

    fun hasKeys(): Boolean = settingsStore.getGroqApiKeys().isNotEmpty()

    fun resetHealthState() {
        invalidKeyCooldowns.clear()
        keyModelCooldowns.clear()
        _keyStatuses.value = emptyMap()
    }

    /**
     * Transcribes a PCM16 mono WAV clip with Groq Whisper (`whisper-large-v3-turbo` first).
     * Returns empty string when the clip is only silence/noise hallucinations.
     */
    suspend fun transcribeAudio(
        wavBytes: ByteArray,
        language: TargetLanguage
    ): String = withContext(Dispatchers.IO) {
        val keys = settingsStore.getGroqApiKeys()
        if (keys.isEmpty()) throw IllegalStateException("No Groq API key configured.")

        // Use full whisper-large-v3 FIRST for Bengali/Auto (vastly more accurate Bengali script & accent recognition!)
        val models = if (language == TargetLanguage.EN) {
            listOf("whisper-large-v3-turbo", "whisper-large-v3")
        } else {
            listOf("whisper-large-v3", "whisper-large-v3-turbo")
        }
        val startKeyIdx = settingsStore.getGroqActiveKeyIndex().coerceIn(0, keys.lastIndex)
        val now = System.currentTimeMillis()
        var lastErr = "Groq Whisper transcription failed."

        // Lock language="bn" for both BN and AUTO so Whisper NEVER mis-detects Bengali as Hindi/Urdu/Arabic/gibberish!
        val whisperLangCode = if (language == TargetLanguage.EN) "en" else "bn"
        val hintPrompt = if (whisperLangCode == "bn") {
            "রিয়া, সাইফ, তানিয়া, রাহুল, সোনিয়া, রাজু। ইউটিউব, ফেসবুক, শর্টস, রিলস, থাম্বনেইল, স্ক্রিপ্ট, প্রম্পট, ভিডিও, এডিটিং, সিনেমাটিক, অ্যানিমেশন, থ্রিডি, টুডি, চুপ, থামো।"
        } else {
            "CreatorCrew studio: Riya, Saif, Tania, Rahul, Soniya, Raju. YouTube Shorts, Facebook Reels, Thumbnail, Script, Prompt, Stop."
        }

        for (model in models) {
            val orderedIndices = orderedKeyIndices(keys, startKeyIdx, model, now)
            for (keyIdx in orderedIndices) {
                val apiKey = keys[keyIdx]
                if (isKeyInvalidCooling(apiKey, now)) continue

                val bodyBuilder = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", "speech.wav", wavBytes.toRequestBody(wavMediaType))
                    .addFormDataPart("model", model)
                    .addFormDataPart("response_format", "verbose_json")
                    .addFormDataPart("temperature", "0")
                    .addFormDataPart("language", whisperLangCode)
                    .addFormDataPart("prompt", hintPrompt)

                val request = Request.Builder()
                    .url(GROQ_TRANSCRIBE_URL)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .post(bodyBuilder.build())
                    .build()

                try {
                    client.newCall(request).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            keyModelCooldowns.remove(cooldownKey(apiKey, model))
                            updateKeyStatus(apiKey, KeyStatus.ACTIVE)
                            settingsStore.setActiveGroqRoute(keyIdx, settingsStore.settings.value.groqActiveModelName)
                            val parsedText = extractConfidentTranscript(raw, whisperLangCode, hintPrompt)
                            return@withContext filterWhisperHallucination(parsedText, whisperLangCode, hintPrompt)
                        }
                        val errMsg = parseError(raw, "HTTP ${resp.code}")
                        lastErr = errMsg
                        handleErrorStatus(apiKey, keyIdx, model, resp.code, errMsg)
                        if (resp.code == 404 || resp.code == 503) break
                    }
                } catch (e: Exception) {
                    lastErr = e.localizedMessage ?: "Network error contacting Groq Whisper."
                    Log.w(GROQ_TAG, "Whisper error key #${keyIdx + 1} model=$model: $lastErr")
                }
            }
        }
        throw IllegalStateException(lastErr)
    }

    /**
     * Generates structured JSON agent replies using Groq's ultra-fast LLM endpoints.
     */
    suspend fun chatCompletions(
        systemPrompt: String,
        userPrompt: String,
        temperature: Double = 0.72,
        maxTokens: Int = 2048,
        preferFastestModel: Boolean = false
    ): GroqChatResult = withContext(Dispatchers.IO) {
        val keys = settingsStore.getGroqApiKeys()
        if (keys.isEmpty()) throw IllegalStateException("No Groq API key configured.")

        val primary = settingsStore.settings.value.selectedGroqModel.ifBlank { StudioSettings.DEFAULT_GROQ_MODEL }
        val baseChain = (listOf(primary) + StudioSettings.GROQ_FALLBACK_PRIORITY).distinct()
        val modelChain = if (preferFastestModel) {
            (listOf("llama-3.1-8b-instant") + baseChain).distinct()
        } else {
            baseChain
        }

        val startKeyIdx = settingsStore.getGroqActiveKeyIndex().coerceIn(0, keys.lastIndex)
        val now = System.currentTimeMillis()
        var lastErr = "Groq chat request failed."
        var anyRotation = false

        for ((modelIdx, model) in modelChain.withIndex()) {
            val orderedIndices = orderedKeyIndices(keys, startKeyIdx, model, now)
            for (keyIdx in orderedIndices) {
                val apiKey = keys[keyIdx]
                if (isKeyInvalidCooling(apiKey, now)) {
                    anyRotation = true
                    continue
                }

                val payload = JSONObject().apply {
                    put("model", model)
                    put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", systemPrompt))
                            .put(JSONObject().put("role", "user").put("content", userPrompt))
                    )
                    put("temperature", temperature)
                    put("max_tokens", maxTokens)
                    put("response_format", JSONObject().put("type", "json_object"))
                }.toString()

                val request = Request.Builder()
                    .url(GROQ_CHAT_URL)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()

                try {
                    client.newCall(request).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            keyModelCooldowns.remove(cooldownKey(apiKey, model))
                            invalidKeyCooldowns.remove(apiKey)
                            updateKeyStatus(apiKey, KeyStatus.ACTIVE)
                            settingsStore.setActiveGroqRoute(keyIdx, model)
                            _activeModel.value = model

                            val content = JSONObject(raw)
                                .optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("message")
                                ?.optString("content")
                                ?.trim()
                                .orEmpty()
                            if (content.isEmpty()) {
                                throw IllegalStateException("Groq returned empty content.")
                            }
                            val switched = anyRotation || keyIdx != startKeyIdx || modelIdx > 0
                            val note = if (switched) {
                                "Groq Key #${keyIdx + 1} • ${StudioSettings.shortGroqModelName(model)}"
                            } else {
                                null
                            }
                            return@withContext GroqChatResult(
                                contentJson = content,
                                usedKeyIndex = keyIdx,
                                usedModel = model,
                                rotatedMessage = note
                            )
                        }
                        val errMsg = parseError(raw, "HTTP ${resp.code}")
                        lastErr = errMsg
                        anyRotation = true
                        handleErrorStatus(apiKey, keyIdx, model, resp.code, errMsg)
                        if (resp.code == 400 || resp.code == 404 || resp.code == 503) {
                            break
                        }
                    }
                } catch (e: IllegalStateException) {
                    throw e
                } catch (e: Exception) {
                    lastErr = e.localizedMessage ?: "Network error contacting Groq API."
                    anyRotation = true
                    Log.w(GROQ_TAG, "Groq chat error key #${keyIdx + 1} model=$model: $lastErr")
                }
            }
        }
        throw IllegalStateException(lastErr)
    }

    suspend fun verifyGroqKeys(
        rawKeys: List<String>,
        primaryModel: String
    ): VerificationReport = withContext(Dispatchers.IO) {
        val cleanKeys = rawKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanPrimary = primaryModel.trim().ifBlank { StudioSettings.DEFAULT_GROQ_MODEL }
        if (cleanKeys.isEmpty()) {
            return@withContext VerificationReport(
                validKeys = emptyList(),
                removedInvalidCount = 0,
                rateLimitedKeysCount = 0,
                respondingModels = emptyList(),
                primaryModel = cleanPrimary,
                activeModel = cleanPrimary,
                bannerText = "",
                detailText = "Enter at least one Groq API key (gsk_...) to verify.",
                isSuccess = false
            )
        }

        invalidKeyCooldowns.clear()
        keyModelCooldowns.clear()

        val modelChain = (listOf(cleanPrimary) + StudioSettings.GROQ_FALLBACK_PRIORITY).distinct()
        val validKeys = mutableListOf<String>()
        val respondingModels = linkedSetOf<String>()
        val nextStatuses = mutableMapOf<String, KeyStatus>()
        var invalidCount = 0
        var rateLimitedCount = 0

        for (apiKey in cleanKeys) {
            var verified = false
            var rateLimited = false
            var invalid = false

            for (model in modelChain) {
                val pingPayload = JSONObject().apply {
                    put("model", model)
                    put(
                        "messages",
                        JSONArray().put(JSONObject().put("role", "user").put("content", "ok"))
                    )
                    put("max_tokens", 1)
                }.toString()

                val req = Request.Builder()
                    .url(GROQ_CHAT_URL)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .post(pingPayload.toRequestBody(jsonMediaType))
                    .build()

                try {
                    verifyClient.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        val msg = parseError(raw, "HTTP ${resp.code}")
                        when {
                            resp.isSuccessful -> {
                                verified = true
                                respondingModels.add(model)
                            }
                            resp.code == 429 -> rateLimited = true
                            resp.code == 401 || resp.code == 403 -> invalid = true
                            else -> Unit
                        }
                    }
                } catch (_: Exception) {
                    // Try fallback model
                }
                if (verified || invalid) break
            }

            when {
                verified -> {
                    validKeys.add(apiKey)
                    nextStatuses[apiKey] = if (validKeys.size == 1) KeyStatus.ACTIVE else KeyStatus.READY
                }
                rateLimited && !invalid -> {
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
                detailText = "No valid Groq keys found ($invalidCount invalid). Get a free key at console.groq.com.",
                isSuccess = false
            )
        } else {
            val parts = mutableListOf<String>()
            parts.add("${validKeys.size}/${cleanKeys.size} valid")
            if (invalidCount > 0) parts.add("$invalidCount removed")
            if (rateLimitedCount > 0) parts.add("$rateLimitedCount on cooldown")
            parts.add("Whisper + ${StudioSettings.shortGroqModelName(chosenModel)}")

            VerificationReport(
                validKeys = validKeys,
                removedInvalidCount = invalidCount,
                rateLimitedKeysCount = rateLimitedCount,
                respondingModels = respondingModels.toList(),
                primaryModel = cleanPrimary,
                activeModel = chosenModel,
                bannerText = StudioSettings.GROQ_VERIFIED_BANNER_TEXT,
                detailText = parts.joinToString(" • "),
                isSuccess = true
            )
        }
    }

    private fun handleErrorStatus(apiKey: String, keyIdx: Int, model: String, code: Int, msg: String) {
        when (code) {
            429 -> {
                Log.w(GROQ_TAG, "Groq key #${keyIdx + 1} hit 429 on $model; cooling down.")
                keyModelCooldowns[cooldownKey(apiKey, model)] = System.currentTimeMillis() + GROQ_RATE_LIMIT_COOLDOWN_MS
                updateKeyStatus(apiKey, KeyStatus.RATE_LIMITED)
            }
            401, 403 -> {
                Log.w(GROQ_TAG, "Groq key #${keyIdx + 1} rejected ($code); cooling down.")
                invalidKeyCooldowns[apiKey] = System.currentTimeMillis() + GROQ_INVALID_COOLDOWN_MS
                updateKeyStatus(apiKey, KeyStatus.INVALID)
            }
            else -> Log.w(GROQ_TAG, "Groq error ($code) on $model: $msg")
        }
    }

    /**
     * Parses Whisper verbose_json output and drops low-confidence noise/silence segments
     * so background hum never shows up as garbled text.
     */
    private fun extractConfidentTranscript(rawJson: String, langCode: String, hintPrompt: String): String {
        val root = JSONObject(rawJson)
        val segments = root.optJSONArray("segments")
        if (segments == null || segments.length() == 0) {
            return root.optString("text").trim()
        }
        val kept = StringBuilder()
        for (i in 0 until segments.length()) {
            val seg = segments.optJSONObject(i) ?: continue
            val noSpeechProb = seg.optDouble("no_speech_prob", 0.0)
            val avgLogProb = seg.optDouble("avg_logprob", 0.0)
            val compressionRatio = seg.optDouble("compression_ratio", 1.0)
            val segText = seg.optString("text").trim()
            if (segText.isEmpty()) continue
            // Reject obvious silence, garbled mumbling, or looping whisper hallucinations
            if (noSpeechProb > 0.65 || avgLogProb < -1.2 || compressionRatio > 2.6) {
                Log.d(GROQ_TAG, "Dropped low-conf segment (noSpeech=$noSpeechProb logProb=$avgLogProb): $segText")
                continue
            }
            if (segText == hintPrompt) continue
            if (kept.isNotEmpty()) kept.append(' ')
            kept.append(segText)
        }
        return kept.toString().trim()
    }

    private fun filterWhisperHallucination(raw: String, langCode: String, hintPrompt: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        if (clean == hintPrompt) return ""
        // Drop Whisper prompt-echo leaks where it merely repeats the vocabulary list
        if (clean.startsWith("রিয়া, সাইফ, তানিয়া, রাহুল")) return ""
        val lower = clean.lowercase().trimEnd('.', '!', '?', '।')
        val junkPhrases = setOf(
            "thank you",
            "thanks for watching",
            "thank you for watching",
            "you",
            "bye",
            "subscribe",
            "subtitles by the amara.org community",
            "amara.org",
            "ধন্যবাদ",
            "সাবস্ক্রাইব করুন",
            "ভিডিওটি দেখার জন্য ধন্যবাদ",
            "আগামী পর্বে দেখা হবে"
        )
        if (lower in junkPhrases) return ""
        // When expecting Bengali, reject pure foreign scripts (Devanagari, Arabic/Urdu, Cyrillic, CJK)
        if (langCode == "bn") {
            val hasBengali = clean.any { it in '\u0980'..'\u09FF' }
            val hasLatin = clean.any { it in 'a'..'z' || it in 'A'..'Z' }
            val foreignCount = clean.count { ch ->
                ch in '\u0900'..'\u097F' || // Devanagari (Hindi)
                    ch in '\u0600'..'\u06FF' || // Arabic / Urdu
                    ch in '\u0400'..'\u04FF' || // Cyrillic
                    ch in '\u4E00'..'\u9FFF'    // CJK
            }
            if (!hasBengali && !hasLatin && foreignCount > 0) return ""
            if (foreignCount > clean.length / 2) return ""
        }
        return clean
    }

    private fun orderedKeyIndices(keys: List<String>, startIdx: Int, model: String, now: Long): List<Int> {
        val rotated = keys.indices.map { (startIdx + it) % keys.size }
        return rotated.sortedBy { idx ->
            val key = keys[idx]
            when {
                isKeyInvalidCooling(key, now) -> 2
                isKeyModelCooling(key, model, now) -> 1
                else -> 0
            }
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

    private fun parseError(raw: String, fallback: String): String =
        try {
            JSONObject(raw).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
}
