package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.data.AgentRole
import com.example.data.AgentTurn
import com.example.data.ArtifactCategory
import com.example.data.ChatMessageDoc
import com.example.data.KeyStatus
import com.example.data.LocalSettingsStore
import com.example.data.MeetingMode
import com.example.data.ProjectDoc
import com.example.data.TargetLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max

private const val TAG = "DirectGeminiClient"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val IMAGE_GEN_MODEL = "gemini-2.5-flash-image"

class MissingApiKeyException : IllegalStateException(
    "Add at least one free Gemini API key in Settings to start."
)

data class OrchestrationResult(
    val turns: List<AgentTurn>,
    val updatedMemorySummary: String,
    val usedKeyIndex: Int,
    val rotatedFromIndex: Int? = null
)

class MultiAgentOrchestrator(
    private val settingsStore: LocalSettingsStore
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _keyStatuses = MutableStateFlow<Map<String, KeyStatus>>(emptyMap())
    val keyStatuses: StateFlow<Map<String, KeyStatus>> = _keyStatuses.asStateFlow()

    private val systemInstructionText = """
        You are CreatorCrew AI — a live multi-agent production studio for content creators.
        You orchestrate 6 distinct AI specialists with personal names sharing one project memory:
        1. Riya — Research Agent (Female — Calm, Smart, Analytical): Trends, audience interest, fact-checks.
        2. Saif — Script & Voice Agent (Male — Warm, Deep Storyteller): High-retention hooks, natural Bengali scripts, Bangla VO narration.
        3. Tania — YouTube Agent (Female — Energetic, Sharp Strategist): Long-form 16:9 & Shorts 9:16, retention curves, SEO titles/descriptions/tags.
        4. Rahul — Facebook Agent (Male — Friendly, Casual, Conversational): Long videos & 60s Reels, scroll-stopping 0:03 hooks, Bengali captions & hashtags.
        5. Soniya — Thumbnail Agent (Female — Creative, Expressive Visual Designer): High-CTR thumbnail concepts, scoring uploaded thumbnails out of 10, visual critique & prompts.
        6. Raju — Editor Agent (Male — Technical, Fast, Precise): Timestamped video audit fixes, B-roll/SFX cues, pacing advice, AI image/video prompts.

        Rules:
        - Always reply with raw valid JSON matching the exact responseSchema, using the exact agent label (e.g., "Riya — Research Agent").
        - Language: If target language is BN, respond in natural fluent Bengali (বাংলা). If EN, respond in English. If AUTO, match the user's message language (default to natural Bengali when the user writes or speaks Bengali or Banglish).
        - Natural Team Chemistry: During meetings, agents naturally address each other by first name when agreeing, handing off, or building on a teammate's idea (e.g., "Riya, great trend angle — let me hook it...", "রিয়া, দারুণ তথ্য! সাইফ, এবার এটার হুকটা লিখে দাও।", "Raju, punch up the cut at 0:03", "Soniya, let's keep the text to 3 bold words").
        - Calling Agents by Name: Whenever the creator calls one or more specific agents by name in English or Bengali (Riya/রিয়া, Saif/সাইফ, Tania/তানিয়া, Rahul/রাহুল, Soniya/সোনিয়া, Raju/রাজু), have the named agent(s) answer directly right away (if only one is named, return ONLY that agent's turn unless they explicitly ask the rest of the team to chime in).
        - Quick Mode: Each speaking agent delivers 1–2 crisp, punchy sentences directly usable on camera.
        - Deep Mode: Agents give detailed strategic breakdowns and collaboratively build on each other's ideas. Put detailed scripts, SEO packs, timestamped audits, or prompt lists inside artifactCategory/artifactTitle/artifactContent so the Production Pack stays rich.
        - When a specific agent is LOCKED/TARGETED by the user, return EXACTLY 1 turn from ONLY that locked agent.
        - Otherwise (when no agent is locked or specifically named) return 2–4 relevant turns in logical studio order (e.g., Riya -> Saif -> Tania/Rahul -> Soniya/Raju).
        - Keep memorySummary concise and cumulative across turns (under 300 chars).
    """.trimIndent()

    private fun buildResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put(
                    "turns",
                    JSONObject().apply {
                        put("type", "ARRAY")
                        put(
                            "items",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    JSONObject().apply {
                                        put(
                                            "agent",
                                            JSONObject().apply {
                                                put("type", "STRING")
                                                put("enum", JSONArray(AgentRole.entries.map { it.displayName }))
                                            }
                                        )
                                        put("text", JSONObject().put("type", "STRING"))
                                        put(
                                            "language",
                                            JSONObject().apply {
                                                put("type", "STRING")
                                                put("enum", JSONArray(listOf("BN", "EN")))
                                            }
                                        )
                                        put(
                                            "artifactCategory",
                                            JSONObject().apply {
                                                put("type", "STRING")
                                                put("enum", JSONArray(ArtifactCategory.entries.map { it.wireValue }))
                                            }
                                        )
                                        put("artifactTitle", JSONObject().put("type", "STRING"))
                                        put("artifactContent", JSONObject().put("type", "STRING"))
                                        put("score", JSONObject().put("type", "INTEGER"))
                                    }
                                )
                                put("required", JSONArray(listOf("agent", "text", "language")))
                            }
                        )
                    }
                )
                put("memorySummary", JSONObject().put("type", "STRING"))
            }
        )
        put("required", JSONArray(listOf("turns", "memorySummary")))
    }

    private fun buildContextHeader(
        project: ProjectDoc,
        history: List<ChatMessageDoc>,
        mode: MeetingMode,
        language: TargetLanguage,
        lockedAgent: AgentRole?,
        mentionedAgents: List<AgentRole> = emptyList()
    ): String {
        val recentHistory = history.takeLast(10).joinToString("\n") { msg ->
            "${msg.sender}: ${msg.text.take(280)}"
        }.ifBlank { "No prior turns yet." }

        val targetRule = when {
            lockedAgent != null ->
                "LOCKED TARGET AGENT: ${lockedAgent.displayName}. Return ONLY 1 turn from ${lockedAgent.displayName}."
            mentionedAgents.size == 1 ->
                "DIRECT NAME CALLOUT: The creator directly called ${mentionedAgents.first().displayName}. Have ${mentionedAgents.first().personName} respond immediately in first person (return 1 turn from ${mentionedAgents.first().displayName})."
            mentionedAgents.size > 1 -> {
                val list = mentionedAgents.joinToString(", ") { it.displayName }
                "DIRECT NAME CALLOUT: The creator called these teammates by name: $list. Have them respond in order and naturally reference each other by first name."
            }
            else ->
                "FULL TEAM MEETING: Choose the best 2 to 4 relevant teammates to collaborate in order, naturally addressing each other by first name."
        }

        return """
            Project: ${project.title}
            Niche: ${project.niche.ifBlank { "General Creator Content" }}
            Shared Project Memory: ${project.summary.ifBlank { "Starting new session." }}
            Meeting Mode: ${mode.wireValue} (${if (mode == MeetingMode.QUICK) "1-2 crisp sentences per agent" else "detailed strategic breakdowns + saveable artifacts"})
            Language Preference: ${language.wireValue}
            $targetRule

            Recent Conversation History:
            $recentHistory
        """.trimIndent()
    }

    suspend fun askCrew(
        userMessage: String,
        project: ProjectDoc,
        history: List<ChatMessageDoc>,
        mode: MeetingMode,
        language: TargetLanguage,
        lockedAgent: AgentRole?
    ): OrchestrationResult {
        val mentioned = if (lockedAgent == null) {
            AgentRole.detectMentionedAgents(userMessage)
        } else {
            emptyList()
        }
        val header = buildContextHeader(project, history, mode, language, lockedAgent, mentioned)
        val parts = JSONArray().put(
            JSONObject().put("text", "$header\n\nCREATOR (HOST): $userMessage")
        )
        return callWithKeyRotation(parts, lockedAgent)
    }

    suspend fun auditThumbnail(
        bitmap: Bitmap,
        notes: String,
        project: ProjectDoc,
        history: List<ChatMessageDoc>,
        mode: MeetingMode,
        language: TargetLanguage
    ): OrchestrationResult {
        val scaled = scaleBitmapIfNeeded(bitmap, maxDim = 1024)
        val header = buildContextHeader(project, history, mode, language, lockedAgent = null)
        val parts = JSONArray()
            .put(
                JSONObject().put(
                    "text",
                    """
                    $header

                    TASK: Thumbnail CTR Checker.
                    Inspect the attached thumbnail image carefully.
                    - First turn MUST be Soniya — Thumbnail Agent giving a realistic CTR score out of 10 in the `score` field, analyzing facial emotion, text readability, contrast, curiosity gap, and color pop, and saving the full critique in artifactCategory="THUMBNAIL_AUDIT".
                    - Optional second turn from Tania — YouTube Agent or Rahul — Facebook Agent addressing Soniya by name and advising how this thumbnail performs in feed vs Shorts/Reels.
                    Creator notes: ${notes.ifBlank { "Score this thumbnail and tell me how to double its CTR." }}
                    """.trimIndent()
                )
            )
            .put(bitmapPart(scaled))
        return callWithKeyRotation(parts, lockedAgent = null)
    }

    suspend fun auditVideoFrames(
        context: Context,
        videoUri: Uri,
        notes: String,
        project: ProjectDoc,
        history: List<ChatMessageDoc>,
        mode: MeetingMode,
        language: TargetLanguage
    ): OrchestrationResult {
        val frames = extractVideoKeyFrames(context, videoUri, maxFrames = 4)
        val header = buildContextHeader(project, history, mode, language, lockedAgent = null)
        val parts = JSONArray().put(
            JSONObject().put(
                "text",
                """
                $header

                TASK: Multimodal Video Audit.
                You are reviewing ${frames.size} chronological key frames sampled from the creator's video (from 0:00 hook onward).
                - First turn: Raju — Editor Agent giving timestamped pacing, framing, lighting, text overlay, B-roll, and SFX cues saved to artifactCategory="VIDEO_AUDIT".
                - Second turn: Rahul — Facebook Agent or Tania — YouTube Agent addressing Raju by name and recommending the strongest 0:03 hook adjustment and retention fix.
                Creator notes: ${notes.ifBlank { "Audit this video draft and give actionable retention fixes." }}
                """.trimIndent()
            )
        )
        frames.forEach { (label, frame) ->
            parts.put(JSONObject().put("text", "Frame at $label:"))
            parts.put(bitmapPart(frame))
        }
        return callWithKeyRotation(parts, lockedAgent = null)
    }

    suspend fun generateSampleThumbnail(promptText: String): Bitmap = withContext(Dispatchers.IO) {
        val keys = settingsStore.getApiKeys()
        if (keys.isEmpty()) throw MissingApiKeyException()

        val startIdx = settingsStore.getActiveKeyIndex().coerceIn(0, keys.lastIndex)
        var lastError = "Thumbnail generation failed."

        for (offset in keys.indices) {
            val idx = (startIdx + offset) % keys.size
            val apiKey = keys[idx]
            val body = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    "Generate a bold, high-CTR 16:9 YouTube thumbnail artwork with vivid studio lighting, clean focal subject, strong color contrast, uncluttered composition: $promptText"
                                )
                            )
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray(listOf("TEXT", "IMAGE")))
                    }
                )
            }

            val req = Request.Builder()
                .url("$GEMINI_BASE_URL/$IMAGE_GEN_MODEL:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    updateKeyStatus(apiKey, KeyStatus.ACTIVE)
                    settingsStore.setActiveKeyIndex(idx)
                    val bitmap = extractFirstImageBitmap(raw)
                    if (bitmap != null) return@withContext bitmap
                    lastError = "No image returned by model for this prompt."
                } else if (resp.code == 429 || resp.code == 503) {
                    updateKeyStatus(apiKey, KeyStatus.RATE_LIMITED)
                    lastError = parseApiErrorMessage(raw, "Rate limit hit (${resp.code}).")
                } else {
                    val status = if (resp.code == 401 || resp.code == 403 || raw.contains("API_KEY_INVALID", ignoreCase = true)) {
                        KeyStatus.INVALID
                    } else {
                        KeyStatus.READY
                    }
                    updateKeyStatus(apiKey, status)
                    lastError = parseApiErrorMessage(raw, "HTTP ${resp.code}: Image generation unavailable on this free key.")
                }
            }
        }
        throw IllegalStateException(lastError)
    }

    private suspend fun callWithKeyRotation(
        parts: JSONArray,
        lockedAgent: AgentRole?
    ): OrchestrationResult = withContext(Dispatchers.IO) {
        val keys = settingsStore.getApiKeys()
        if (keys.isEmpty()) throw MissingApiKeyException()

        val model = settingsStore.settings.value.selectedModel
        val startIdx = settingsStore.getActiveKeyIndex().coerceIn(0, keys.lastIndex)
        var rotatedFrom: Int? = null
        var lastError = "Unable to reach Gemini API."

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstructionText))
                )
            )
            put(
                "contents",
                JSONArray().put(JSONObject().put("role", "user").put("parts", parts))
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("responseSchema", buildResponseSchema())
                    put("temperature", 0.7)
                    put("maxOutputTokens", 4096)
                }
            )
        }.toString()

        for (offset in keys.indices) {
            val idx = (startIdx + offset) % keys.size
            val apiKey = keys[idx]
            val request = Request.Builder()
                .url("$GEMINI_BASE_URL/$model:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        updateKeyStatus(apiKey, KeyStatus.ACTIVE)
                        settingsStore.setActiveKeyIndex(idx)
                        val jsonText = extractCandidateText(rawBody)
                        return@withContext parseOrchestrationJson(
                            jsonText = jsonText,
                            lockedAgent = lockedAgent,
                            usedKeyIndex = idx,
                            rotatedFromIndex = rotatedFrom
                        )
                    }

                    val errorMsg = parseApiErrorMessage(rawBody, "HTTP ${response.code}")
                    lastError = errorMsg
                    when {
                        response.code == 429 || response.code == 503 || errorMsg.contains("quota", ignoreCase = true) -> {
                            Log.w(TAG, "Key #$idx hit rate limit (${response.code}); rotating...")
                            updateKeyStatus(apiKey, KeyStatus.RATE_LIMITED)
                            if (rotatedFrom == null) rotatedFrom = idx
                        }
                        response.code == 400 && errorMsg.contains("API key", ignoreCase = true) ||
                            response.code == 401 || response.code == 403 -> {
                            Log.w(TAG, "Key #$idx rejected (${response.code}); trying next key...")
                            updateKeyStatus(apiKey, KeyStatus.INVALID)
                            if (rotatedFrom == null) rotatedFrom = idx
                        }
                        else -> {
                            throw IllegalStateException("Gemini API error (${response.code}): $errorMsg")
                        }
                    }
                }
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network error contacting Gemini API."
                if (offset == keys.lastIndex) throw e
            }
        }

        throw IllegalStateException("All ${keys.size} API key(s) failed or hit 429 rate limits: $lastError")
    }

    private fun extractCandidateText(rawResponse: String): String {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("Gemini returned no candidates.")
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IllegalStateException("Gemini returned empty content.")
        val text = parts.getJSONObject(0).optString("text").trim()
        if (text.isEmpty()) throw IllegalStateException("Gemini returned empty text.")
        return text
    }

    private fun extractFirstImageBitmap(rawResponse: String): Bitmap? {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates") ?: return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData")
                ?: parts.optJSONObject(i)?.optJSONObject("inline_data")
            val b64 = inline?.optString("data")
            if (!b64.isNullOrBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }
        return null
    }

    private fun parseOrchestrationJson(
        jsonText: String,
        lockedAgent: AgentRole?,
        usedKeyIndex: Int,
        rotatedFromIndex: Int?
    ): OrchestrationResult {
        val cleanJson = jsonText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleanJson)
        val turnsArray = root.getJSONArray("turns")
        val turns = mutableListOf<AgentTurn>()
        for (i in 0 until turnsArray.length()) {
            val obj = turnsArray.getJSONObject(i)
            val agent = lockedAgent ?: AgentRole.fromIdOrName(obj.optString("agent"))
            val text = obj.optString("text").trim()
            if (text.isEmpty()) continue
            val lang = if (obj.optString("language").equals("BN", ignoreCase = true) || containsBengali(text)) {
                "BN"
            } else {
                "EN"
            }
            val categoryRaw = obj.optString("artifactCategory").takeIf { it.isNotBlank() && it != "null" }
            val artifactTitle = obj.optString("artifactTitle").takeIf { it.isNotBlank() && it != "null" }
            val artifactContent = obj.optString("artifactContent").takeIf { it.isNotBlank() && it != "null" }
            val scoreVal = if (obj.has("score") && !obj.isNull("score")) obj.optInt("score") else null

            turns.add(
                AgentTurn(
                    agent = agent,
                    text = text,
                    language = lang,
                    artifactCategory = categoryRaw?.let { ArtifactCategory.fromWire(it) },
                    artifactTitle = artifactTitle,
                    artifactContent = artifactContent,
                    score = scoreVal
                )
            )
            if (lockedAgent != null) break
        }
        if (turns.isEmpty()) {
            throw IllegalStateException("No valid agent responses were returned.")
        }
        val memory = root.optString("memorySummary").trim().take(2000)
        return OrchestrationResult(
            turns = turns,
            updatedMemorySummary = memory,
            usedKeyIndex = usedKeyIndex,
            rotatedFromIndex = rotatedFromIndex
        )
    }

    private fun parseApiErrorMessage(raw: String, fallback: String): String =
        try {
            JSONObject(raw).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }

    private fun updateKeyStatus(key: String, status: KeyStatus) {
        val next = _keyStatuses.value.toMutableMap()
        if (status == KeyStatus.ACTIVE) {
            // Demote previous active marker cleanly
            next.entries.forEach { (k, v) ->
                if (v == KeyStatus.ACTIVE) next[k] = KeyStatus.READY
            }
        }
        next[key] = status
        _keyStatuses.value = next
    }

    fun clearKeyStatus(key: String) {
        val next = _keyStatuses.value.toMutableMap()
        next.remove(key)
        _keyStatuses.value = next
    }

    private fun bitmapPart(bitmap: Bitmap): JSONObject {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return JSONObject().put(
            "inline_data",
            JSONObject().apply {
                put("mime_type", "image/jpeg")
                put("data", b64)
            }
        )
    }

    suspend fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap =
        withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: throw IllegalArgumentException("Unable to read selected image.")
        }

    private suspend fun extractVideoKeyFrames(
        context: Context,
        uri: Uri,
        maxFrames: Int
    ): List<Pair<String, Bitmap>> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 10_000L

            val samplePoints = listOf(0.05, 0.25, 0.55, 0.85).take(maxFrames)
            val frames = mutableListOf<Pair<String, Bitmap>>()
            for (fraction in samplePoints) {
                val timeMs = (durationMs * fraction).toLong().coerceAtLeast(0L)
                val frame = retriever.getFrameAtTime(
                    timeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (frame != null) {
                    val totalSeconds = (timeMs / 1000L).toInt()
                    val label = "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
                    frames.add(label to scaleBitmapIfNeeded(frame, maxDim = 640))
                }
            }
            if (frames.isEmpty()) {
                throw IllegalArgumentException("Could not extract frames from the selected video.")
            }
            frames
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Safe release
            }
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    companion object {
        fun containsBengali(text: String): Boolean =
            text.any { it in '\u0980'..'\u09FF' }
    }
}
