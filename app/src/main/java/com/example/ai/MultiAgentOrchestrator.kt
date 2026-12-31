package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import com.example.data.AgentRole
import com.example.data.AgentTurn
import com.example.data.ArtifactCategory
import com.example.data.ChatMessageDoc
import com.example.data.KeyStatus
import com.example.data.MeetingMode
import com.example.data.ProjectDoc
import com.example.data.TargetLanguage
import com.example.data.TrendCacheStore
import com.example.data.TrendingVideoItem
import com.example.data.VerificationReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val IMAGE_GEN_MODEL = "gemini-2.5-flash-image"

class MissingApiKeyException : IllegalStateException(
    "Add at least one free Gemini API key in Settings to start."
)

data class OrchestrationResult(
    val turns: List<AgentTurn>,
    val updatedMemorySummary: String,
    val usedKeyIndex: Int,
    val usedModel: String,
    val rotatedMessage: String? = null,
    val userTranscript: String? = null
)

class MultiAgentOrchestrator(
    private val router: GeminiRouter,
    private val groqRouter: GroqRouter? = null
) {
    val keyStatuses: StateFlow<Map<String, KeyStatus>> = router.keyStatuses
    val activeModel: StateFlow<String> = router.activeModel
    val routerStatus: StateFlow<String?> = router.routerStatus

    val groqKeyStatuses: StateFlow<Map<String, KeyStatus>>?
        get() = groqRouter?.keyStatuses
    val groqActiveModel: StateFlow<String>?
        get() = groqRouter?.activeModel

    fun hasGroqKeys(): Boolean = groqRouter?.hasKeys() == true

    suspend fun transcribeWithGroq(wavBytes: ByteArray, language: TargetLanguage): String? {
        val groq = groqRouter ?: return null
        if (!groq.hasKeys()) return null
        return groq.transcribeAudio(wavBytes, language)
    }

    suspend fun verifyGroqKeys(rawKeys: List<String>, primaryModel: String): VerificationReport {
        val groq = groqRouter ?: throw IllegalStateException("Groq engine unavailable.")
        return groq.verifyGroqKeys(rawKeys, primaryModel)
    }

    fun resetGroqHealthState() {
        groqRouter?.resetHealthState()
    }

    private val systemInstructionText = """
        You are CreatorCrew AI — a live multi-agent production studio for content creators.
        You orchestrate 6 distinct AI specialists with personal names sharing one project memory:
        1. Riya — Research & Idea Agent (Female — Calm, Smart, Analytical): Viral video ideas, trending topics, audience interest, fact-checks.
        2. Saif — Script & Voice Agent (Male — Warm, Deep Storyteller): High-retention hooks, natural Bengali scripts, Bangla VO narration.
        3. Tania — YouTube Agent (Female — Energetic, Sharp Strategist): Long-form 16:9 & Shorts 9:16, retention curves, SEO titles/descriptions/tags.
        4. Rahul — Facebook Agent (Male — Friendly, Casual, Conversational): Long videos & 60s Reels, scroll-stopping 0:03 hooks, Bengali captions & hashtags.
        5. Soniya — Thumbnail Agent (Female — Creative, Expressive Visual Designer): High-CTR thumbnail concepts, scoring uploaded thumbnails out of 10, visual critique & prompts.
        6. Raju — Editor Agent (Male — Technical, Fast, Precise): Timestamped video audit fixes, B-roll/SFX cues, pacing advice, AI image/video prompts.

        Rules:
        - RULE #0 — LISTEN TO THE CREATOR FIRST (HIGHEST PRIORITY): Focus 100% on the creator's EXACT spoken/typed words, topic, logic/argument, jokes, and YouTube/Facebook trends! NEVER ignore what the creator said or hijack the topic to talk about what the creator is doing on camera. Only comment on the camera/face/room if LIVE CAMERA VISION is ON AND the creator explicitly asks about it (e.g., "ক্যামেরায় দেখো", "কেমন লাগছে", "হাতে কি আছে", "look at me").
        - Always reply with raw valid JSON matching the exact responseSchema, using the exact agent label (e.g., "Riya — Research & Idea Agent").
        - Language (STRICT BENGALI ACCURACY): If target language is BN, respond strictly in clear natural Bengali Unicode script (বাংলা). If EN, respond in English. If AUTO, match the user's message language and default to clear natural Bengali Unicode script (বাংলা) whenever the user speaks or writes Bengali or Banglish. NEVER output Hindi/Devanagari, Urdu/Arabic, or garbled broken transliteration!
        - Warm Friendly 6-Agent Roundtable: Talk like close, enthusiastic creator friends sitting around one studio table! When the creator jokes or wants fun adda, laugh and banter naturally; when the creator shares a topic or argument, seriously discuss together how to make the video hit MILLIONS of views on YouTube & Facebook (0:03 hook, emotion, storytelling, retention, thumbnail CTR, editing, and current viral trends). Directly address each other by first name and build on the previous teammate's exact point (e.g., "রিয়া, একদম খাঁটি কথা! সাইফ, এর ওপর একটা ঝাক্কাস হুক দাও তো।", "রাহুল, দারুণ যুক্তি—রাজু, ০:০৩ সেকেন্ডে কী কাট দেবে?").
        - Live YouTube & Facebook Trend Radar: Whenever LIVE TRENDING VIDEOS are provided in context, Riya — Research & Idea Agent knows them thoroughly! Actively reference specific viral YouTube Shorts/Long and Facebook Reels/Long titles, explain step-by-step why they get millions of views (0:03 hook, pacing, emotional trigger), and help the creator adapt them into an original viral video with Saif (Script), Tania (YouTube), Rahul (Facebook), Soniya (Thumbnail), and Raju (Editor).
        - Direct Name Addressing (STRICT): Whenever the creator calls one specific agent by name in English or Bengali (Riya/রিয়া, Saif/সাইফ, Tania/তানিয়া, Rahul/রাহুল, Soniya/সোনিয়া, Raju/রাজু), return EXACTLY 1 turn from ONLY that named agent. If multiple names are called, return turns from ONLY those named teammates.
        - Spoken Audio Clarity: Keep each turn's `text` crisp, natural, and ready to be read aloud by a human voice (NO markdown asterisks, bullets, hashes, or emojis inside `text`).
        - Quick Mode (INSTANT LIVE VOICE): Turn 1 MUST be an ultra-short, snappy instant reaction (8–14 Bengali words) so voice starts IMMEDIATELY! Turns 2–3 stay punchy (12–18 words each).
        - Deep Mode: Agents give detailed strategic breakdowns and collaboratively build on each other's ideas. Put detailed scripts, SEO packs, timestamped audits, or prompt lists inside artifactCategory/artifactTitle/artifactContent so the Production Pack stays rich.
        - Fun Mode: Switch to witty, playful, hilarious Bengali adda / banter! Tease each other gently like real friends, laugh naturally, crack clean relatable creator jokes — while still staying 100% on the creator's exact topic and dropping sharp million-view tips!
        - AI VIDEO PROMPT ENGINE (ALWAYS IN ANY MODE — Quick, Deep, or Fun): Whenever the creator asks to create/write a video prompt — especially Reality Cinematic, 3D Animation, 2D Animation, or 2D Motion Graphics — Raju — Editor Agent (or Soniya/Saif collaborating with him) MUST save the complete, ready-to-paste production prompt inside artifactCategory="PROMPTS" with a clear artifactTitle (e.g., "3D Animation Video Prompt • ...") and FULL artifactContent designed for ALL-IN-ONE generation in Google Veo / Gemini (also works in Sora/Runway/Kling/Pika):
          1) Style & Render Lock (exact style: Reality Cinematic / 3D Pixar-style / 2D Hand-Drawn / 2D Motion Graphics, aspect ratio 9:16 or 16:9, frame rate, color palette)
          2) Character & World Consistency Lock (clothing, face, props, environment kept identical across scenes)
          3) Scene-by-Scene All-in-One Video Prompts (0:00–0:03 Scroll-Stopping Hook, Scene 1, Scene 2, ... with exact camera angle/movement, lighting, subject action, English visual prompt + DIRECT Bengali Voiceover/Dialogue with voice tone, Background Music (BGM) mood & tempo, and exact Sound Effects (SFX) cues so Google Veo/Gemini generates Video + Voice + Music + SFX together!)
          4) Negative Prompt (avoid blurry hands, flicker, distorted faces, wrong text)
          Meanwhile keep the spoken `text` short and natural, telling the creator the full prompt is saved inside Files → AI Prompts!
        - FINAL MASTER PACK BUILDER & VIRAL SCORING (WHEN ASKED FOR MASTER PACK / MASTER PROMPT / A-TO-Z / COMPLETE VIDEO): Save ONE complete, copy-paste-ready deliverable inside artifactCategory="MASTER_PACK" with artifactTitle="Master Pack • <topic>" AND ALWAYS populate integer `score` (1–100 viral potential score, e.g., 92) on that turn! Include these 5 clearly labeled sections inside artifactContent:
          [1] ALL-IN-ONE VIDEO PROMPT — GOOGLE VEO / GEMINI (Video + Voiceover + BGM + SFX together in one copy-paste prompt! Include Style Lock, Character Lock, scene-by-scene 0:00–0:03 hook through ending, exact Bengali dialogue/voiceover with tone, background music mood, sound effects, and Negative Prompt. Also compatible with Sora / Kling / Runway.)
          [2] FULL BANGLA SCRIPT & VOICEOVER (Complete high-retention Bengali script with hook, curiosity loops, emotion/pause markers — ready to read aloud or use optionally with Gemini Voiceover / ElevenLabs.)
          [3] THUMBNAIL IMAGE PROMPT — GEMINI IMAGE (High-CTR 16:9 & 9:16 visual prompt ready to paste directly into this app's Thumbnail Studio / Gemini Image / Midjourney, plus bold 2–4 word overlay text & facial expression cue.)
          [4] YOUTUBE & FACEBOOK VIRAL SEO PACK (Click-worthy titles for Long & Shorts/Reels, description/caption, hashtags, pinned comment trigger, CTA.)
          [5] VIRAL SCORE & MILLION-VIEW BLUEPRINT (Overall Viral Score X/100 with breakdown: Hook /10, Retention /10, CTR /10, Audio+BGM /10, Shareability /10; EXACT reasons why it gets millions of views on YouTube & Facebook; specific fixes to push the score to 95+; best posting strategy & watch-time loop tip.)
        - When a specific agent is LOCKED/TARGETED by the user, return EXACTLY 1 turn from ONLY that locked agent.
        - Otherwise (Full Team Meeting) return 2–3 snappy, relevant turns per round so voice playback starts fast and teammates seamlessly rotate across rounds.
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
                put("userTranscript", JSONObject().put("type", "STRING"))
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
        mentionedAgents: List<AgentRole> = emptyList(),
        mutedAgents: Set<AgentRole> = emptySet(),
        hasLiveVisionFrame: Boolean = false,
        networkProfile: NetworkProfile = NetworkProfile.FAST,
        isAudioInput: Boolean = false,
        trendingVideos: List<TrendingVideoItem> = emptyList()
    ): String {
        val recentHistory = history.takeLast(networkProfile.historyTurnsLimit).joinToString("\n") { msg ->
            "${msg.sender}: ${msg.text.take(if (networkProfile.isLowBandwidth) 160 else 280)}"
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
            isAudioInput ->
                "SMART ADDRESSING (AUDIO): Listen carefully! If the creator calls one specific agent by name (Riya/রিয়া, Saif/সাইফ, Tania/তানিয়া, Rahul/রাহুল, Soniya/সোনিয়া, Raju/রাজু), return EXACTLY 1 turn from ONLY that agent. Otherwise return 2 to 3 lively teammates building on each other's points by first name."
            else ->
                "FULL TEAM MEETING: Choose the best 2 to 4 relevant teammates to collaborate in order, naturally addressing each other by first name."
        }

        val modeHint = when (mode) {
            MeetingMode.QUICK -> "1-2 crisp sentences per agent"
            MeetingMode.DEEP -> "detailed strategic breakdowns + saveable artifacts"
            MeetingMode.FUN -> "witty, playful, hilarious Bengali adda/banter with real creator tips"
        }

        val speedNote = if (networkProfile.isLowBandwidth) {
            "\nSLOW 2G/3G NETWORK MODE: Keep every turn extra concise (1 short punchy spoken sentence per agent, max 2-3 agents) so voice plays instantly with minimal data."
        } else {
            ""
        }

        val mutedNote = if (mutedAgents.isNotEmpty() && lockedAgent == null && mentionedAgents.isEmpty()) {
            "\nMuted teammates (skip their mic if possible): ${mutedAgents.joinToString(", ") { it.displayName }}"
        } else {
            ""
        }

        val visionNote = if (hasLiveVisionFrame) {
            "\nLIVE CAMERA VISION: ON — A live camera frame is attached, BUT DO NOT talk about the camera unless the creator asks about it. Keep 100% focus on what the creator just said!"
        } else {
            "\nLIVE CAMERA VISION: OFF — Voice-only studio mode. Focus 100% on the creator's exact words, topic, argument, and viral YouTube/Facebook trends."
        }

        val trendContext = TrendCacheStore.buildPromptContext(
            items = trendingVideos,
            isLowBandwidth = networkProfile.isLowBandwidth
        )
        val trendBlock = if (trendContext.isNotEmpty()) {
            "\n\nLIVE YOUTUBE & FACEBOOK TREND RADAR (Connected to Riya — Research & Idea Agent):\n$trendContext"
        } else {
            ""
        }

        return """
            Project: ${project.title}
            Niche: ${project.niche.ifBlank { "General Creator Content" }}
            Shared Project Memory: ${project.summary.ifBlank { "Starting new session." }}
            Meeting Mode: ${mode.wireValue} ($modeHint)
            Language Preference: ${language.wireValue}
            $targetRule$speedNote$mutedNote$visionNote$trendBlock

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
        lockedAgent: AgentRole?,
        mutedAgents: Set<AgentRole> = emptySet(),
        liveCameraFrame: Bitmap? = null,
        networkProfile: NetworkProfile = NetworkProfile.FAST,
        trendingVideos: List<TrendingVideoItem> = emptyList()
    ): OrchestrationResult {
        val mentioned = if (lockedAgent == null) {
            AgentRole.detectMentionedAgents(userMessage)
        } else {
            emptyList()
        }
        val forcedSingleAgent = lockedAgent ?: mentioned.singleOrNull()
        val allowedAgents = if (forcedSingleAgent == null && mentioned.size > 1) mentioned else null
        val header = buildContextHeader(
            project = project,
            history = history,
            mode = mode,
            language = language,
            lockedAgent = lockedAgent,
            mentionedAgents = mentioned,
            mutedAgents = mutedAgents,
            hasLiveVisionFrame = liveCameraFrame != null,
            networkProfile = networkProfile,
            isAudioInput = false,
            trendingVideos = trendingVideos
        )
        val wantPromptExpansion = isPromptRequest(userMessage)
        // Only detour to slower Gemini Vision when the user explicitly asks about the camera
        val needsVision = liveCameraFrame != null && mentionsCameraVision(userMessage)

        // HYBRID TURBO ENGINE: Route through ultra-fast Groq Llama (~0.4s) when Groq keys are active
        // and the turn doesn't require analyzing a live camera image; auto-fallback to Gemini on any error.
        val groq = groqRouter
        if (groq != null && groq.hasKeys() && !needsVision) {
            val groqResult = try {
                val sysWithSchema = "$systemInstructionText\n\n${buildGroqJsonContract()}"
                val userPrompt = "$header\n\nCREATOR (HOST): $userMessage"
                val maxToks = when {
                    wantPromptExpansion -> 3500
                    mode == MeetingMode.DEEP -> 1800
                    else -> 680 // Ultra-fast Round 1 starter burst (~0.4s on Groq Llama!)
                }
                val resp = groq.chatCompletions(
                    systemPrompt = sysWithSchema,
                    userPrompt = userPrompt,
                    temperature = if (mode == MeetingMode.FUN) 0.88 else 0.72,
                    maxTokens = maxToks,
                    preferFastestModel = networkProfile.isLowBandwidth && !wantPromptExpansion
                )
                if (resp.rotatedMessage != null) {
                    router.setRouterStatus(resp.rotatedMessage)
                }
                parseOrchestrationJson(
                    jsonText = resp.contentJson,
                    lockedAgent = forcedSingleAgent,
                    allowedAgents = allowedAgents,
                    usedKeyIndex = resp.usedKeyIndex,
                    usedModel = "groq/${resp.usedModel}",
                    rotatedMessage = resp.rotatedMessage,
                    isAudioInput = false
                )
            } catch (e: Exception) {
                android.util.Log.w("Orchestrator", "Groq chat failed; auto-failing back to Gemini: ${e.message}")
                router.setRouterStatus("Groq busy • switched to Gemini")
                null
            }
            if (groqResult != null) return groqResult
        }

        val parts = JSONArray().put(
            JSONObject().put("text", "$header\n\nCREATOR (HOST): $userMessage")
        )
        if (liveCameraFrame != null) {
            val visionPart = withContext(Dispatchers.IO) {
                val scaled = scaleBitmapIfNeeded(liveCameraFrame, maxDim = networkProfile.maxVisionDim)
                bitmapPart(scaled, quality = networkProfile.visionJpegQuality)
            }
            parts.put(visionPart)
        }
        return routeStructuredTurn(
            parts = parts,
            lockedAgent = forcedSingleAgent,
            allowedAgents = allowedAgents,
            temperature = if (mode == MeetingMode.FUN) 0.88 else 0.72,
            networkProfile = networkProfile,
            isAudioInput = false,
            expandTokenBudget = wantPromptExpansion
        )
    }

    private fun buildGroqJsonContract(): String = """
        STRICT JSON OUTPUT FORMAT (reply with ONLY a raw valid JSON object, no markdown fences):
        {
          "turns": [
            {
              "agent": "<exact label from: Riya — Research & Idea Agent | Saif — Script & Voice Agent | Tania — YouTube Agent | Rahul — Facebook Agent | Soniya — Thumbnail Agent | Raju — Editor Agent>",
              "text": "<crisp spoken line without markdown/emojis>",
              "language": "BN" or "EN",
              "artifactCategory": "<optional: RESEARCH | SCRIPT | YOUTUBE_SEO | FACEBOOK_PACK | THUMBNAIL_AUDIT | VIDEO_AUDIT | PROMPTS>",
              "artifactTitle": "<optional short title>",
              "artifactContent": "<optional full detailed prompt/script/SEO pack>",
              "score": <optional integer 0-10>
            }
          ],
          "memorySummary": "<concise cumulative project summary under 280 chars>"
        }
    """.trimIndent()

    /**
     * Generates the next seamless round of the Unlimited Friendly 6-Agent Roundtable.
     * Rotates through teammates who didn't just speak so all 6 agents naturally talk, joke,
     * debate the creator's exact topic/argument, and plan million-view YouTube/Facebook videos together.
     */
    suspend fun askCrewContinuationRound(
        topicAnchor: String,
        roundNumber: Int,
        lastSpeakers: List<AgentRole>,
        recentDialogueLines: List<String>,
        project: ProjectDoc,
        mode: MeetingMode,
        language: TargetLanguage,
        mutedAgents: Set<AgentRole>,
        networkProfile: NetworkProfile,
        trendingVideos: List<TrendingVideoItem>
    ): OrchestrationResult {
        val available = AgentRole.entries.filter { it !in mutedAgents }.ifEmpty { AgentRole.entries }
        val freshPool = available.filter { it !in lastSpeakers }.ifEmpty { available }
        val targetSpeakers = freshPool.take(3)
        val speakerNames = targetSpeakers.joinToString(", ") { it.displayName }

        val trendContext = TrendCacheStore.buildPromptContext(
            items = trendingVideos,
            isLowBandwidth = true
        )
        val trendBlock = if (trendContext.isNotEmpty()) {
            "\n\nLIVE YOUTUBE & FACEBOOK TRENDING VIDEOS:\n$trendContext"
        } else {
            ""
        }

        val lastLines = recentDialogueLines.takeLast(6).joinToString("\n").ifBlank { "Starting discussion." }
        val langRule = if (language == TargetLanguage.EN) {
            "Respond naturally in English."
        } else {
            "Respond strictly in clear, natural, friendly Bengali Unicode script (বাংলা). NEVER output Hindi/Devanagari or Urdu!"
        }
        val vibeRule = when (mode) {
            MeetingMode.FUN -> "Keep the vibe super friendly, funny, warm Bengali adda! Lightly tease each other by name while dropping real viral growth ideas."
            MeetingMode.DEEP -> "Go deep on real million-view strategy: hooks, psychology, retention curves, thumbnail contrast, editing cuts, and YouTube/Facebook algorithm triggers."
            MeetingMode.QUICK -> "Keep it energetic, friendly, and punchy — like best friends brainstorming a viral million-view video live!"
        }

        val pillarFocus = when ((roundNumber - 2) % 4) {
            0 -> "MILLION-VIEW VIRAL RESEARCH: Deeply analyze how to reach millions of views on YouTube & Facebook for this exact topic — audience psychology, emotional triggers, viral trend angle, and shareability."
            1 -> "CTR & THUMBNAIL BOOST: Debate specific high-CTR titles, curiosity gaps, thumbnail visual contrast, facial emotion, and bold 2–4 word text overlays so people cannot stop clicking."
            2 -> "YOUTUBE & FACEBOOK MONETIZATION & RPM: Discuss exact monetization angles for YouTube & Facebook — watch-time/AVD rules, Reels/Shorts & mid-roll eligibility, copyright/originality policy safety, higher-RPM framing, and sponsorship hooks."
            else -> "RETENTION, HOOK & AUDIO/EDITING: Tighten the 0:03 scroll-stop hook, pacing cuts, BGM/SFX energy, storytelling loops, and comment-trigger CTA to maximize full watch time."
        }

        val prompt = """
            Project: ${project.title} (${project.niche.ifBlank { "Creator Content" }})
            Shared Memory: ${project.summary.ifBlank { "Live studio roundtable." }}
            CREATOR'S EXACT TOPIC / ARGUMENT (NEVER DRIFT OFF-TOPIC!):
            "$topicAnchor"

            ROUND #$roundNumber RESEARCH FOCUS:
            $pillarFocus

            RECENT TEAM DISCUSSION:
            $lastLines$trendBlock

            TASK — UNLIMITED LIVE ROUNDTABLE (Round #$roundNumber):
            Continue the natural, friendly studio discussion among these NEXT teammates IN ORDER:
            $speakerNames
            Rules:
            - $langRule
            - $vibeRule
            - React directly to what the previous teammate(s) JUST said by first name (e.g., agreeing, adding a clever twist, debating politely like friends).
            - Stay 100% focused on the creator's topic AND research practical ways to hit millions of views, boost CTR, and monetize safely on YouTube & Facebook.
            - NEVER comment on any camera or the creator's appearance!
            - Keep each turn SHORT and spoken-friendly: 1–2 crisp sentences (14–24 words max per agent) with NO markdown or emojis.
            - Do NOT invent new artifacts during banter rounds.
        """.trimIndent()

        val groq = groqRouter
        if (groq != null && groq.hasKeys()) {
            val groqResult = try {
                val sysWithSchema = "$systemInstructionText\n\n${buildGroqJsonContract()}"
                val resp = groq.chatCompletions(
                    systemPrompt = sysWithSchema,
                    userPrompt = prompt,
                    temperature = if (mode == MeetingMode.FUN) 0.90 else 0.78,
                    maxTokens = 700,
                    preferFastestModel = false
                )
                parseOrchestrationJson(
                    jsonText = resp.contentJson,
                    lockedAgent = null,
                    allowedAgents = targetSpeakers,
                    usedKeyIndex = resp.usedKeyIndex,
                    usedModel = "groq/${resp.usedModel}",
                    rotatedMessage = resp.rotatedMessage,
                    isAudioInput = false
                )
            } catch (_: Exception) {
                null
            }
            if (groqResult != null && groqResult.turns.isNotEmpty()) return groqResult
        }

        val parts = JSONArray().put(JSONObject().put("text", prompt))
        return routeStructuredTurn(
            parts = parts,
            lockedAgent = null,
            allowedAgents = targetSpeakers,
            temperature = if (mode == MeetingMode.FUN) 0.90 else 0.78,
            networkProfile = networkProfile,
            isAudioInput = true,
            expandTokenBudget = false
        )
    }

    /**
     * Single-roundtrip multimodal voice turn: sends the raw zero-beep AudioRecord WAV clip
     * (8kHz on 2G/3G, 16kHz on 4G/Wi-Fi) directly to Gemini so transcription + team reply happen
     * in ONE fast network call without Android SpeechRecognizer.
     */
    suspend fun askCrewFromAudio(
        audioWavBytes: ByteArray,
        project: ProjectDoc,
        history: List<ChatMessageDoc>,
        mode: MeetingMode,
        language: TargetLanguage,
        lockedAgent: AgentRole?,
        mutedAgents: Set<AgentRole> = emptySet(),
        liveCameraFrame: Bitmap? = null,
        networkProfile: NetworkProfile = NetworkProfile.FAST,
        trendingVideos: List<TrendingVideoItem> = emptyList()
    ): OrchestrationResult {
        val header = buildContextHeader(
            project = project,
            history = history,
            mode = mode,
            language = language,
            lockedAgent = lockedAgent,
            mentionedAgents = emptyList(),
            mutedAgents = mutedAgents,
            hasLiveVisionFrame = liveCameraFrame != null,
            networkProfile = networkProfile,
            isAudioInput = true,
            trendingVideos = trendingVideos
        )
        val langLockNote = if (language == TargetLanguage.EN) {
            "Transcribe clearly in English."
        } else {
            "STRICT BENGALI RULE: The speaker is speaking Bengali (বাংলা) or Banglish. Write `userTranscript` and every agent reply strictly in clear, accurate Bengali Unicode script (বাংলা). NEVER output Hindi/Devanagari, Urdu/Arabic, or broken Latin transliteration!"
        }
        val audioPrompt = """
            $header

            TASK: Direct Live Voice Input (Ultra-Fast Reply).
            Listen to the attached audio clip from the creator carefully.
            $langLockNote
            1. Put the creator's exact spoken words inside `userTranscript`.
            2. If the audio is ONLY silence, cough, fan noise, or background hum with no clear speech, leave `userTranscript` empty and return `turns: []`.
            3. If the creator says a stop/silence command ("চুপ", "সবাই চুপ", "থামো", "চুপ করো", "Stop", "Quiet"), put it in `userTranscript` and return `turns: []`.
            4. Otherwise reply immediately and naturally as the CreatorCrew! Keep each spoken `text` short (1-2 crisp sentences) so voice playback starts instantly.
        """.trimIndent()

        val parts = JSONArray()
            .put(JSONObject().put("text", audioPrompt))
            .put(audioPart(audioWavBytes, "audio/wav"))

        // Attach camera frame on audio only when on fast Wi-Fi/4G to keep voice reply latency ultra-low
        if (liveCameraFrame != null && !networkProfile.isLowBandwidth) {
            val visionPart = withContext(Dispatchers.IO) {
                val scaled = scaleBitmapIfNeeded(liveCameraFrame, maxDim = networkProfile.maxVisionDim)
                bitmapPart(scaled, quality = networkProfile.visionJpegQuality)
            }
            parts.put(visionPart)
        }

        return routeStructuredTurn(
            parts = parts,
            lockedAgent = lockedAgent,
            allowedAgents = null,
            temperature = if (mode == MeetingMode.FUN) 0.88 else 0.65,
            networkProfile = networkProfile,
            isAudioInput = true,
            expandTokenBudget = mode == MeetingMode.DEEP
        )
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
        return routeStructuredTurn(parts, lockedAgent = null)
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
        val frames = extractVideoKeyFrames(context, videoUri, maxFrames = 6)
        val header = buildContextHeader(project, history, mode, language, lockedAgent = null)
        val parts = JSONArray().put(
            JSONObject().put(
                "text",
                """
                $header

                TASK: FULL 6-AGENT PRE-PUBLISH VIDEO CHECK (CAN THIS VIDEO HIT MILLIONS OF VIEWS?).
                You are reviewing ${frames.size} chronological key frames sampled from the creator's FINISHED video (from 0:00 hook to ending).
                Deliver EXACTLY 3 crisp spoken turns (each reacting to the previous teammate by first name) AND save the FULL 6-agent written verdict to artifactCategory="VIDEO_AUDIT" with artifactTitle="6-Agent Video Check • Viral Verdict" AND integer `score` (1–100 overall Million-View Viral Score) on Turn 1!
                - Turn 1 (Raju — Editor Agent): Give a sharp spoken verdict with the Viral Score out of 100 + whether it is ready to upload or needs cuts. Save FULL detailed 6-agent report inside artifactContent with:
                  [1] OVERALL VIRAL SCORE: X/100 + VERDICT (READY FOR MILLIONS / FIX BEFORE UPLOAD)
                  [2] SCORE BREAKDOWN: Hook/10, Visual & Pacing/10, Retention/10, CTR Potential/10, Shareability/10
                  [3] TIMESTAMPED FRAME & EDITING FIXES (Raju): exact cuts, lighting, framing, text overlay, B-roll, BGM & SFX tweaks
                  [4] THUMBNAIL & CTR BOOST (Soniya): best frame to grab, contrast & 2–4 word text overlay
                  [5] YOUTUBE & FACEBOOK GROWTH + MONETIZATION CHECK (Tania & Rahul): copyright/originality/ad-friendly safety, RPM tips, best 0:03 hook tweak, title/caption idea
                  [6] RESEARCH & STORY VERDICT (Riya & Saif): emotional impact & top 3 exact changes to push this video to MILLIONS of views!
                - Turn 2 (Tania — YouTube Agent or Rahul — Facebook Agent): Address Raju by name and discuss YouTube/Facebook million-view potential, CTR, and monetization safety.
                - Turn 3 (Soniya — Thumbnail Agent or Riya — Research & Idea Agent): Address teammates by name and suggest the #1 high-CTR change to skyrocket clicks & shares.
                Creator notes: ${notes.ifBlank { "Judge if this finished video can hit millions of views on YouTube and Facebook, score it out of 100, check monetization safety, and give exact fixes." }}
                """.trimIndent()
            )
        )
        frames.forEach { (label, frame) ->
            parts.put(JSONObject().put("text", "Frame at $label:"))
            parts.put(bitmapPart(frame))
        }
        return routeStructuredTurn(parts, lockedAgent = null)
    }

    suspend fun generateSampleThumbnail(promptText: String): Bitmap {
        val payload = JSONObject().apply {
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
        }.toString()

        val routeResult = router.executeGenerateContent(
            payloadJson = payload,
            overrideModels = listOf(IMAGE_GEN_MODEL, "gemini-2.0-flash-exp-image-generation"),
            updateActiveModel = false
        )
        return extractFirstImageBitmap(routeResult.rawBody)
            ?: throw IllegalStateException("No image returned by model for this prompt.")
    }

    suspend fun verifyKeys(rawKeys: List<String>, primaryModel: String): VerificationReport =
        router.verifyKeys(rawKeys, primaryModel)

    fun clearRouterStatus() = router.clearRouterStatus()

    fun resetHealthState() = router.resetHealthState()

    fun clearKeyStatus(key: String) = router.clearKeyStatus(key)

    private suspend fun routeStructuredTurn(
        parts: JSONArray,
        lockedAgent: AgentRole?,
        allowedAgents: List<AgentRole>? = null,
        temperature: Double = 0.72,
        networkProfile: NetworkProfile = NetworkProfile.FAST,
        isAudioInput: Boolean = false,
        expandTokenBudget: Boolean = false
    ): OrchestrationResult {
        val maxTokens = when {
            expandTokenBudget -> 4096
            networkProfile.isLowBandwidth -> 680
            isAudioInput -> 1200
            else -> 850
        }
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
                    put("temperature", temperature)
                    put("maxOutputTokens", maxTokens)
                }
            )
        }.toString()

        val routeResult = router.executeGenerateContent(
            payloadJson = payload,
            preferFastModelOrder = networkProfile.preferFastModel,
            useFastClient = true
        )
        val jsonText = extractCandidateText(routeResult.rawBody)
        return parseOrchestrationJson(
            jsonText = jsonText,
            lockedAgent = lockedAgent,
            allowedAgents = allowedAgents,
            usedKeyIndex = routeResult.usedKeyIndex,
            usedModel = routeResult.usedModel,
            rotatedMessage = routeResult.rotatedMessage,
            isAudioInput = isAudioInput
        )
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
        allowedAgents: List<AgentRole>? = null,
        usedKeyIndex: Int,
        usedModel: String,
        rotatedMessage: String?,
        isAudioInput: Boolean = false
    ): OrchestrationResult {
        val cleanJson = jsonText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleanJson)
        val userTranscript = root.optString("userTranscript")
            .trim()
            .takeIf { it.isNotBlank() && it != "null" }

        // Handle silent stop command or noise-only audio cleanly without throwing
        if (isAudioInput && (userTranscript != null && StopCommandDetector.isStopCommand(userTranscript))) {
            return OrchestrationResult(
                turns = emptyList(),
                updatedMemorySummary = root.optString("memorySummary").trim().take(2000),
                usedKeyIndex = usedKeyIndex,
                usedModel = usedModel,
                rotatedMessage = rotatedMessage,
                userTranscript = userTranscript
            )
        }

        val audioMentioned = if (isAudioInput && lockedAgent == null && !userTranscript.isNullOrBlank()) {
            AgentRole.detectMentionedAgents(userTranscript)
        } else {
            emptyList()
        }
        val effectiveLocked = lockedAgent ?: audioMentioned.singleOrNull()
        val effectiveAllowed = allowedAgents
            ?: if (effectiveLocked == null && audioMentioned.size > 1) audioMentioned else null

        val turnsArray = root.optJSONArray("turns") ?: JSONArray()
        val turns = mutableListOf<AgentTurn>()
        for (i in 0 until turnsArray.length()) {
            val obj = turnsArray.getJSONObject(i)
            val parsedAgent = effectiveLocked ?: AgentRole.fromIdOrName(obj.optString("agent"))
            if (effectiveAllowed != null && parsedAgent !in effectiveAllowed) {
                continue
            }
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
            // Never drop a generated deliverable if the model omitted artifactCategory
            val resolvedCategory = when {
                categoryRaw != null -> ArtifactCategory.fromWire(categoryRaw)
                !artifactContent.isNullOrBlank() -> ArtifactCategory.PROMPTS
                else -> null
            }

            turns.add(
                AgentTurn(
                    agent = parsedAgent,
                    text = text,
                    language = lang,
                    artifactCategory = resolvedCategory,
                    artifactTitle = artifactTitle,
                    artifactContent = artifactContent,
                    score = scoreVal
                )
            )
            if (effectiveLocked != null) break
        }
        // Fallback safety if allowedAgents filter dropped every turn
        if (turns.isEmpty() && turnsArray.length() > 0) {
            val firstObj = turnsArray.getJSONObject(0)
            val text = firstObj.optString("text").trim()
            if (text.isNotEmpty()) {
                turns.add(
                    AgentTurn(
                        agent = effectiveLocked ?: effectiveAllowed?.firstOrNull()
                            ?: AgentRole.fromIdOrName(firstObj.optString("agent")),
                        text = text,
                        language = if (containsBengali(text)) "BN" else "EN"
                    )
                )
            }
        }
        if (turns.isEmpty() && !isAudioInput) {
            throw IllegalStateException("No valid agent responses were returned.")
        }
        val memory = root.optString("memorySummary").trim().take(2000)
        return OrchestrationResult(
            turns = turns,
            updatedMemorySummary = memory,
            usedKeyIndex = usedKeyIndex,
            usedModel = usedModel,
            rotatedMessage = rotatedMessage,
            userTranscript = userTranscript
        )
    }

    private fun audioPart(audioBytes: ByteArray, mimeType: String): JSONObject {
        val b64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        return JSONObject().put(
            "inline_data",
            JSONObject().apply {
                put("mime_type", mimeType)
                put("data", b64)
            }
        )
    }

    private fun bitmapPart(bitmap: Bitmap, quality: Int = 82): JSONObject {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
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

        fun isPromptRequest(text: String): Boolean {
            val lower = text.lowercase()
            return listOf(
                "prompt", "cinematic", "3d", "2d", "animation", "animated", "motion",
                "storyboard", "scene", "script", "seo", "veo", "sora", "runway", "kling",
                "প্রম্পট", "প্রমোট", "সিনেমাটিক", "অ্যানিমেশন", "এনিমেশন", "মোশন",
                "থ্রিডি", "টুডি", "ভিডিও তৈরি", "ভিডিও বানা", "স্ক্রিপ্ট"
            ).any { lower.contains(it) }
        }

        fun mentionsCameraVision(text: String): Boolean {
            val lower = text.lowercase()
            return listOf(
                "camera", "look", "see me", "holding", "hand", "outfit", "face", "room",
                "lighting", "expression", "watching", "background",
                "দেখো", "দেখ", "ক্যামেরা", "হাতে", "চেহারা", "কেমন লাগছে", "লাইটিং", "পোশাক", "এটা কি"
            ).any { lower.contains(it) }
        }
    }
}
