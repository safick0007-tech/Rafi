package com.example.ai

import com.example.data.TargetLanguage
import com.example.data.TrendFormat
import com.example.data.TrendPlatform
import com.example.data.TrendingVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TrendFetchResult(
    val items: List<TrendingVideoItem>,
    val isLiveGrounded: Boolean,
    val note: String? = null
)

/**
 * Fetches live viral YouTube (Shorts & Long) and Facebook (Reels & Long) trends
 * using Gemini Google Search Grounding directly via the user's existing GeminiRouter API key pool.
 */
class TrendRadarService(
    private val router: GeminiRouter
) {
    suspend fun fetchLiveTrends(
        niche: String,
        language: TargetLanguage,
        networkProfile: NetworkProfile
    ): TrendFetchResult = withContext(Dispatchers.IO) {
        val cleanNiche = niche.trim()
        val langRule = when (language) {
            TargetLanguage.BN -> "Write titles, hookAnalysis, whyViral, and remakeIdea in natural Bengali (বাংলা). Keep channel names and URLs original."
            TargetLanguage.EN -> "Write all descriptions in crisp English."
            TargetLanguage.AUTO -> "Use natural Bengali (বাংলা) if describing Bangla/Bangladesh/India viral topics, otherwise concise Bengali or English."
        }
        val regionFocus = when (language) {
            TargetLanguage.EN -> "global and South Asian audiences"
            else -> "Bangladesh, West Bengal (India), and Bengali/global viral audiences"
        }
        val nicheLine = if (cleanNiche.isNotEmpty()) {
            "Focus strictly on the niche/topic: \"$cleanNiche\"."
        } else {
            "Cover top viral entertainment, tech, storytelling, vlog, news/explainer, and creator formats currently blowing up."
        }
        val targetCount = if (networkProfile.isLowBandwidth) 6 else 8

        val prompt = """
            Use Google Search to find CURRENT real-world trending & high-view viral videos and viral formats on BOTH:
            1) YouTube Shorts (short vertical videos)
            2) YouTube Long-form videos (8–20 min viral videos)
            3) Facebook Reels (short viral reels)
            4) Facebook Long videos (viral watch/page videos)

            Region/audience: $regionFocus.
            $nicheLine
            $langRule

            Return ONLY a valid raw JSON array (no markdown commentary outside JSON) of $targetCount items balancing YouTube & Facebook and BOTH SHORT and LONG formats.
            Each object in the JSON array MUST have these exact keys:
            - "title": string (real trending video title or viral trend topic found via search)
            - "platform": "YOUTUBE" or "FACEBOOK"
            - "format": "SHORT" or "LONG"
            - "creator": string (creator/channel/page name if found, else "")
            - "viewsSignal": string (e.g. "~2.4M views", "Trending #1", "Viral Reels trend" — ONLY cite numbers found in search results, otherwise write "High-velocity trend")
            - "hookAnalysis": string (how the first 3 seconds hook viewers)
            - "whyViral": string (1 crisp sentence explaining why it gets millions of views)
            - "remakeIdea": string (1 concrete step-by-step original video idea the host can shoot next)
            - "sourceUrl": string (exact https:// URL from search result if available, else "")
        """.trimIndent()

        val groundedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-3.8-flash-lite"
        )

        val routeResult = router.executeGenerateContent(
            payloadJson = buildGroundedPayload(prompt, useSearchTool = true, isLowBandwidth = networkProfile.isLowBandwidth),
            overrideModels = groundedModels,
            updateActiveModel = false,
            quietStatus = true
        )

        val groundingSources = extractGroundingSources(routeResult.rawBody)
        val rawText = extractFirstText(routeResult.rawBody)
        val parsed = parseTrendsJson(
            rawText = rawText,
            groundingUrls = groundingSources,
            isLiveGrounded = groundingSources.isNotEmpty()
        )
        if (parsed.isEmpty()) {
            throw IllegalStateException("Couldn't parse live trend results. Please try again.")
        }
        TrendFetchResult(
            items = parsed,
            isLiveGrounded = groundingSources.isNotEmpty(),
            note = if (groundingSources.isNotEmpty()) {
                "Synced ${parsed.size} live YouTube & Facebook trends"
            } else {
                "Synced ${parsed.size} trend topics for Riya"
            }
        )
    }

    /**
     * Analyzes any YouTube/Facebook URL or video title pasted by the user so Riya understands
     * its hook, format, and viral remake angle right away.
     */
    suspend fun analyzeCustomTrend(
        input: String,
        language: TargetLanguage
    ): TrendingVideoItem = withContext(Dispatchers.IO) {
        val clean = input.trim()
        if (clean.isEmpty()) {
            throw IllegalArgumentException("Paste a YouTube/Facebook link or viral video title.")
        }
        val detectedPlatform = detectPlatform(clean)
        val detectedFormat = detectFormat(clean)
        val langRule = when (language) {
            TargetLanguage.BN -> "Reply in natural Bengali (বাংলা)."
            TargetLanguage.EN -> "Reply in concise English."
            TargetLanguage.AUTO -> if (MultiAgentOrchestrator.containsBengali(clean)) {
                "Reply in natural Bengali (বাংলা)."
            } else {
                "Reply in natural Bengali (বাংলা) or match the topic language."
            }
        }
        val isUrl = clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)

        val prompt = """
            The creator wants Riya (Research & Idea Agent) to understand this trending video/topic:
            "$clean"
            Detected platform hint: ${detectedPlatform.label}
            Detected format hint: ${detectedFormat.label}
            $langRule

            ${if (isUrl) "Use Google Search if helpful to identify the video title, channel, and topic from the link." else "Analyze why this topic can get millions of views and how to remake it."}

            Return ONLY a single raw JSON object (no extra commentary) with exact keys:
            - "title": string (clear concise video title/topic)
            - "platform": "YOUTUBE" or "FACEBOOK"
            - "format": "SHORT" or "LONG"
            - "creator": string (channel/page name if known, else "")
            - "viewsSignal": string (e.g. "Host trend link", or verified view info if found)
            - "hookAnalysis": string (strongest 0:03 hook idea inspired by this video)
            - "whyViral": string (1 crisp sentence on why audiences watch/share it)
            - "remakeIdea": string (1 step-by-step original angle for our next video)
            - "sourceUrl": string (the original https:// URL if provided, else "")
        """.trimIndent()

        val routeResult = try {
            router.executeGenerateContent(
                payloadJson = buildGroundedPayload(prompt, useSearchTool = isUrl, isLowBandwidth = false),
                overrideModels = if (isUrl) listOf("gemini-2.5-flash", "gemini-2.5-flash-lite") else null,
                updateActiveModel = false,
                quietStatus = true
            )
        } catch (_: Exception) {
            // Fallback without search tool if key/model rejects search grounding on a custom link
            router.executeGenerateContent(
                payloadJson = buildGroundedPayload(prompt, useSearchTool = false, isLowBandwidth = false),
                updateActiveModel = false,
                quietStatus = true
            )
        }

        val groundingSources = extractGroundingSources(routeResult.rawBody)
        val rawText = extractFirstText(routeResult.rawBody)
        val cleanJson = extractJsonObjectString(rawText)
        val obj = JSONObject(cleanJson)
        val finalUrl = sanitizeHttpsUrl(
            obj.optString("sourceUrl").takeIf { it.isNotBlank() }
                ?: if (isUrl) clean else groundingSources.firstOrNull().orEmpty()
        )
        TrendingVideoItem(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            title = obj.optString("title").trim().ifBlank { clean.take(80) },
            platform = TrendPlatform.fromWire(obj.optString("platform").ifBlank { detectedPlatform.wire }),
            format = TrendFormat.fromWire(obj.optString("format").ifBlank { detectedFormat.wire }),
            creatorOrChannel = obj.optString("creator").trim(),
            viewsSignal = obj.optString("viewsSignal").trim().ifBlank { "Added for Riya" },
            hookAnalysis = obj.optString("hookAnalysis").trim(),
            whyViral = obj.optString("whyViral").trim(),
            remakeIdea = obj.optString("remakeIdea").trim(),
            sourceUrl = finalUrl,
            isLiveGrounded = groundingSources.isNotEmpty(),
            isCustom = true,
            fetchedAt = System.currentTimeMillis()
        )
    }

    private fun buildGroundedPayload(
        prompt: String,
        useSearchTool: Boolean,
        isLowBandwidth: Boolean
    ): String = JSONObject().apply {
        put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            )
        )
        if (useSearchTool) {
            put(
                "tools",
                JSONArray().put(JSONObject().put("google_search", JSONObject()))
            )
        }
        put(
            "generationConfig",
            JSONObject().apply {
                put("temperature", 0.4)
                put("maxOutputTokens", if (isLowBandwidth) 1536 else 3072)
            }
        )
    }.toString()

    private fun extractFirstText(rawBody: String): String {
        val root = JSONObject(rawBody)
        val parts = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IllegalStateException("Gemini returned no trend content.")
        val builder = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (t.isNotBlank()) builder.append(t)
        }
        val combined = builder.toString().trim()
        if (combined.isEmpty()) throw IllegalStateException("Gemini returned empty trend response.")
        return combined
    }

    private fun extractGroundingSources(rawBody: String): List<String> {
        val urls = linkedSetOf<String>()
        try {
            val chunks = JSONObject(rawBody)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("groundingMetadata")
                ?.optJSONArray("groundingChunks")
                ?: return emptyList()
            for (i in 0 until chunks.length()) {
                val uri = chunks.optJSONObject(i)
                    ?.optJSONObject("web")
                    ?.optString("uri")
                    ?.trim()
                    .orEmpty()
                val safe = sanitizeHttpsUrl(uri)
                if (safe.isNotEmpty()) urls.add(safe)
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return urls.toList()
    }

    private fun parseTrendsJson(
        rawText: String,
        groundingUrls: List<String>,
        isLiveGrounded: Boolean
    ): List<TrendingVideoItem> {
        val jsonArrayStr = extractJsonArrayString(rawText)
        val arr = JSONArray(jsonArrayStr)
        val now = System.currentTimeMillis()
        val items = mutableListOf<TrendingVideoItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isEmpty()) continue
            val explicitUrl = sanitizeHttpsUrl(obj.optString("sourceUrl"))
            val safeUrl = explicitUrl.ifBlank {
                groundingUrls.getOrNull(i).orEmpty()
            }
            items.add(
                TrendingVideoItem(
                    id = "live_${now}_$i",
                    title = title,
                    platform = TrendPlatform.fromWire(obj.optString("platform")),
                    format = TrendFormat.fromWire(obj.optString("format")),
                    creatorOrChannel = obj.optString("creator").trim(),
                    viewsSignal = obj.optString("viewsSignal").trim().ifBlank { "Trending now" },
                    hookAnalysis = obj.optString("hookAnalysis").trim(),
                    whyViral = obj.optString("whyViral").trim(),
                    remakeIdea = obj.optString("remakeIdea").trim(),
                    sourceUrl = safeUrl,
                    isLiveGrounded = isLiveGrounded || explicitUrl.isNotEmpty(),
                    isCustom = false,
                    fetchedAt = now
                )
            )
        }
        return items
    }

    private fun extractJsonArrayString(raw: String): String {
        val stripped = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = stripped.indexOf('[')
        val end = stripped.lastIndexOf(']')
        if (start >= 0 && end > start) {
            return stripped.substring(start, end + 1)
        }
        throw IllegalStateException("Trend response was not formatted as a JSON list.")
    }

    private fun extractJsonObjectString(raw: String): String {
        val stripped = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return stripped.substring(start, end + 1)
        }
        throw IllegalStateException("Trend response was not formatted as JSON.")
    }

    private fun detectPlatform(text: String): TrendPlatform {
        val lower = text.lowercase()
        return if (lower.contains("facebook.com") || lower.contains("fb.watch") ||
            lower.contains("fb.com") || lower.contains("reel") || lower.contains("ফেসবুক")
        ) {
            TrendPlatform.FACEBOOK
        } else {
            TrendPlatform.YOUTUBE
        }
    }

    private fun detectFormat(text: String): TrendFormat {
        val lower = text.lowercase()
        return if (lower.contains("/shorts") || lower.contains("/reel") ||
            lower.contains("short") || lower.contains("reel") ||
            lower.contains("শর্ট") || lower.contains("রিল")
        ) {
            TrendFormat.SHORT
        } else {
            TrendFormat.LONG
        }
    }

    private fun sanitizeHttpsUrl(raw: String): String {
        val clean = raw.trim()
        return if (clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("http://", ignoreCase = true)
        ) {
            clean
        } else {
            ""
        }
    }
}
