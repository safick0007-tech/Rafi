package com.example.data

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.ui.theme.EditorBgBottom
import com.example.ui.theme.EditorBgTop
import com.example.ui.theme.EditorBorder
import com.example.ui.theme.EditorPrimary
import com.example.ui.theme.FacebookBgBottom
import com.example.ui.theme.FacebookBgTop
import com.example.ui.theme.FacebookBorder
import com.example.ui.theme.FacebookPrimary
import com.example.ui.theme.ResearchBgBottom
import com.example.ui.theme.ResearchBgTop
import com.example.ui.theme.ResearchBorder
import com.example.ui.theme.ResearchPrimary
import com.example.ui.theme.ScriptBgBottom
import com.example.ui.theme.ScriptBgTop
import com.example.ui.theme.ScriptBorder
import com.example.ui.theme.ScriptPrimary
import com.example.ui.theme.ThumbnailBgBottom
import com.example.ui.theme.ThumbnailBgTop
import com.example.ui.theme.ThumbnailBorder
import com.example.ui.theme.ThumbnailPrimary
import com.example.ui.theme.YouTubeBgBottom
import com.example.ui.theme.YouTubeBgTop
import com.example.ui.theme.YouTubeBorder
import com.example.ui.theme.YouTubePrimary

enum class AgentRole(
    val id: String,
    val personName: String,
    val roleName: String,
    val subtitle: String,
    val gender: String,
    val voicePersona: String,
    val systemSpecialty: String,
    @DrawableRes val avatarRes: Int,
    val accent: Color,
    val bgTop: Color,
    val bgBottom: Color,
    val borderColor: Color,
    val ttsPitch: Float,
    val ttsRate: Float,
    val prefersFemaleVoice: Boolean,
    val geminiVoiceName: String,
    val ttsStyleCue: String,
    val aliases: List<String>
) {
    RESEARCH(
        id = "research",
        personName = "Riya",
        roleName = "Research & Idea Agent",
        subtitle = "Viral Ideas • Trends • Fact-Check",
        gender = "Female",
        voicePersona = "Calm, Smart, Analytical",
        systemSpecialty = "Brainstorms viral video ideas, finds trending topics, checks audience interest, verifies facts, and surfaces data-backed content angles.",
        avatarRes = R.drawable.img_mascot_research,
        accent = ResearchPrimary,
        bgTop = ResearchBgTop,
        bgBottom = ResearchBgBottom,
        borderColor = ResearchBorder,
        ttsPitch = 1.12f,
        ttsRate = 0.96f,
        prefersFemaleVoice = true,
        geminiVoiceName = "Kore",
        ttsStyleCue = "calm, smart, analytical female strategist",
        aliases = listOf("riya", "ria", "রিয়া", "রিয়া")
    ),
    SCRIPT(
        id = "script",
        personName = "Saif",
        roleName = "Script & Voice Agent",
        subtitle = "Story • Bangla VO",
        gender = "Male",
        voicePersona = "Warm, Deep Storyteller",
        systemSpecialty = "Writes high-retention hooks, natural Bengali scripts/dialogues, and expressive Bangla voiceover narration.",
        avatarRes = R.drawable.img_mascot_script,
        accent = ScriptPrimary,
        bgTop = ScriptBgTop,
        bgBottom = ScriptBgBottom,
        borderColor = ScriptBorder,
        ttsPitch = 0.78f,
        ttsRate = 0.88f,
        prefersFemaleVoice = false,
        geminiVoiceName = "Charon",
        ttsStyleCue = "warm, deep, engaging male storyteller",
        aliases = listOf("saif", "সাইফ")
    ),
    YOUTUBE(
        id = "youtube",
        personName = "Tania",
        roleName = "YouTube Agent",
        subtitle = "Long • Shorts • SEO",
        gender = "Female",
        voicePersona = "Energetic, Sharp Strategist",
        systemSpecialty = "Expert in YouTube Long-form (16:9) & Shorts (9:16), retention curves, SEO titles, descriptions, chapters, and tags.",
        avatarRes = R.drawable.img_mascot_youtube,
        accent = YouTubePrimary,
        bgTop = YouTubeBgTop,
        bgBottom = YouTubeBgBottom,
        borderColor = YouTubeBorder,
        ttsPitch = 1.24f,
        ttsRate = 1.08f,
        prefersFemaleVoice = true,
        geminiVoiceName = "Leda",
        ttsStyleCue = "energetic, sharp, upbeat female strategist",
        aliases = listOf("tania", "taniya", "তানিয়া", "তানিয়া")
    ),
    FACEBOOK(
        id = "facebook",
        personName = "Rahul",
        roleName = "Facebook Agent",
        subtitle = "Long • Reels • Tags",
        gender = "Male",
        voicePersona = "Friendly, Casual, Conversational",
        systemSpecialty = "Expert in Facebook Long videos & 60s Reels, scroll-stopping 0:03 hooks, engaging Bengali captions, and hashtags.",
        avatarRes = R.drawable.img_mascot_facebook,
        accent = FacebookPrimary,
        bgTop = FacebookBgTop,
        bgBottom = FacebookBgBottom,
        borderColor = FacebookBorder,
        ttsPitch = 0.90f,
        ttsRate = 1.04f,
        prefersFemaleVoice = false,
        geminiVoiceName = "Puck",
        ttsStyleCue = "friendly, casual, conversational male host",
        aliases = listOf("rahul", "রাহুল")
    ),
    THUMBNAIL(
        id = "thumbnail",
        personName = "Soniya",
        roleName = "Thumbnail Agent",
        subtitle = "CTR Score • Visuals",
        gender = "Female",
        voicePersona = "Creative, Expressive Designer",
        systemSpecialty = "Designs high-CTR thumbnail concepts, scores uploaded thumbnails out of 10 with concrete visual fixes, and crafts prompts.",
        avatarRes = R.drawable.img_mascot_thumbnail,
        accent = ThumbnailPrimary,
        bgTop = ThumbnailBgTop,
        bgBottom = ThumbnailBgBottom,
        borderColor = ThumbnailBorder,
        ttsPitch = 1.18f,
        ttsRate = 1.02f,
        prefersFemaleVoice = true,
        geminiVoiceName = "Aoede",
        ttsStyleCue = "creative, expressive, warm female designer",
        aliases = listOf("soniya", "sonia", "সোনিয়া", "সোনিয়া", "সনিয়া", "সনিয়া")
    ),
    EDITOR(
        id = "editor",
        personName = "Raju",
        roleName = "Editor Agent",
        subtitle = "Video Audit • Prompts",
        gender = "Male",
        voicePersona = "Technical, Fast, Precise",
        systemSpecialty = "Delivers timestamped video audit fixes, B-roll/SFX cues, pacing advice, and scene-by-scene AI video/image prompts.",
        avatarRes = R.drawable.img_mascot_editor,
        accent = EditorPrimary,
        bgTop = EditorBgTop,
        bgBottom = EditorBgBottom,
        borderColor = EditorBorder,
        ttsPitch = 0.84f,
        ttsRate = 1.14f,
        prefersFemaleVoice = false,
        geminiVoiceName = "Orus",
        ttsStyleCue = "fast, crisp, technical, precise male editor",
        aliases = listOf("raju", "রাজু")
    );

    val displayName: String
        get() = "$personName — $roleName"

    companion object {
        fun fromIdOrName(raw: String): AgentRole {
            val norm = raw.trim().lowercase()
            entries.firstOrNull { role ->
                role.id == norm ||
                    role.personName.lowercase() == norm ||
                    role.roleName.lowercase() == norm ||
                    role.displayName.lowercase() == norm ||
                    role.aliases.any { it == norm }
            }?.let { return it }

            return entries.firstOrNull { role ->
                norm.contains(role.id) ||
                    role.aliases.any { alias ->
                        val isAscii = alias.all { it.code < 128 }
                        if (isAscii) {
                            Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(norm)
                        } else {
                            norm.contains(alias)
                        }
                    }
            } ?: RESEARCH
        }

        fun detectMentionedAgents(message: String): List<AgentRole> {
            val lower = message.lowercase()
            return entries.filter { role ->
                role.aliases.any { alias ->
                    val isAscii = alias.all { it.code < 128 }
                    if (isAscii) {
                        Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(lower)
                    } else {
                        lower.contains(alias)
                    }
                }
            }
        }
    }
}

enum class MeetingMode(val wireValue: String, val label: String) {
    QUICK("QUICK", "Quick"),
    DEEP("DEEP", "Deep"),
    FUN("FUN", "Fun");

    companion object {
        fun fromWire(raw: String?): MeetingMode =
            entries.firstOrNull { it.wireValue == raw } ?: QUICK
    }
}

enum class TargetLanguage(val wireValue: String, val label: String) {
    AUTO("AUTO", "Auto (BN/EN)"),
    BN("BN", "বাংলা (Bangla)"),
    EN("EN", "English");

    companion object {
        fun fromWire(raw: String?): TargetLanguage =
            entries.firstOrNull { it.wireValue == raw } ?: AUTO
    }
}

enum class ArtifactCategory(val wireValue: String, val label: String) {
    MASTER_PACK("MASTER_PACK", "Master Pack"),
    RESEARCH("RESEARCH", "Research"),
    SCRIPT("SCRIPT", "Script & VO"),
    YOUTUBE_SEO("YOUTUBE_SEO", "YouTube SEO"),
    FACEBOOK_PACK("FACEBOOK_PACK", "Facebook Pack"),
    THUMBNAIL_AUDIT("THUMBNAIL_AUDIT", "Thumbnail Score"),
    VIDEO_AUDIT("VIDEO_AUDIT", "Video Audit"),
    PROMPTS("PROMPTS", "AI Prompts");

    companion object {
        fun fromWire(raw: String?): ArtifactCategory =
            entries.firstOrNull { it.wireValue == raw } ?: RESEARCH
    }
}

enum class KeyStatus {
    READY,
    ACTIVE,
    RATE_LIMITED,
    INVALID
}

data class ApiKeyEntry(
    val key: String,
    val label: String = "",
    val status: KeyStatus = KeyStatus.READY
) {
    fun masked(): String {
        val clean = key.trim()
        return if (clean.length <= 10) "••••••"
        else "${clean.take(6)}…${clean.takeLast(4)}"
    }
}

data class ProjectDoc(
    val id: String = "",
    val title: String = "",
    val niche: String = "",
    val targetLanguage: String = TargetLanguage.AUTO.wireValue,
    val summary: String = "",
    val mode: String = MeetingMode.QUICK.wireValue,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class ChatMessageDoc(
    val id: String = "",
    val projectId: String = "",
    val sender: String = "",
    val agentId: String = "host",
    val text: String = "",
    val language: String = "EN",
    val createdAt: Long = 0L
)

data class ProductionArtifactDoc(
    val id: String = "",
    val projectId: String = "",
    val category: String = ArtifactCategory.RESEARCH.wireValue,
    val title: String = "",
    val agentId: String = AgentRole.RESEARCH.id,
    val content: String = "",
    val score: Int? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class ModelChipOption(
    val shortLabel: String,
    val fullName: String
)

data class StudioSettings(
    val preferredLanguage: TargetLanguage = TargetLanguage.AUTO,
    val voiceEnabled: Boolean = true,
    val defaultMode: MeetingMode = MeetingMode.QUICK,
    val selectedModel: String = DEFAULT_MODEL,
    val activeModelName: String = DEFAULT_MODEL,
    val apiKeys: List<String> = emptyList(),
    val activeKeyIndex: Int = 0,
    val isVerified: Boolean = false,
    val verificationBanner: String = "",
    val verificationDetail: String = "",
    val groqApiKeys: List<String> = emptyList(),
    val groqActiveKeyIndex: Int = 0,
    val selectedGroqModel: String = DEFAULT_GROQ_MODEL,
    val groqActiveModelName: String = DEFAULT_GROQ_MODEL,
    val isGroqVerified: Boolean = false,
    val groqVerificationBanner: String = "",
    val groqVerificationDetail: String = ""
) {
    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"
        const val VERIFIED_BANNER_TEXT =
            "Verified – Key is valid. Live voice is available (Gemini 3.8 Live)"
        const val GROQ_VERIFIED_BANNER_TEXT =
            "Verified – Groq Turbo active (Whisper STT + instant chat)"

        val MODEL_CHIPS = listOf(
            ModelChipOption("3.8-flash", "gemini-3.8-flash"),
            ModelChipOption("3.8-flash-lite", "gemini-3.8-flash-lite"),
            ModelChipOption("3.5-flash-lite", "gemini-3.5-flash-lite"),
            ModelChipOption("2.5-flash-lite", "gemini-2.5-flash-lite"),
            ModelChipOption("2.5-pro", "gemini-2.5-pro")
        )

        val GROQ_MODEL_CHIPS = listOf(
            ModelChipOption("llama-3.3-70b", "llama-3.3-70b-versatile"),
            ModelChipOption("llama-3.1-8b", "llama-3.1-8b-instant"),
            ModelChipOption("gpt-oss-120b", "openai/gpt-oss-120b"),
            ModelChipOption("qwen3-32b", "qwen/qwen3-32b")
        )

        val GROQ_FALLBACK_PRIORITY = listOf(
            "llama-3.3-70b-versatile",
            "openai/gpt-oss-120b",
            "qwen/qwen3-32b",
            "llama-3.1-8b-instant"
        )

        val SUPPORTED_MODELS = MODEL_CHIPS.map { it.fullName }

        val FALLBACK_MODEL_PRIORITY = listOf(
            "gemini-3.8-flash-lite",
            "gemini-3.5-flash-lite",
            "gemini-2.5-flash-lite"
        )

        fun shortModelName(fullModel: String): String =
            fullModel.trim().removePrefix("models/").removePrefix("gemini-")

        fun shortGroqModelName(fullModel: String): String =
            fullModel.trim().substringAfter('/').removeSuffix("-versatile").removeSuffix("-instant")

        fun parseKeysInput(raw: String): List<String> =
            raw.split(',', '\n', '\r', ';', ' ', '\t')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
    }
}

data class VerificationReport(
    val validKeys: List<String>,
    val removedInvalidCount: Int,
    val rateLimitedKeysCount: Int,
    val respondingModels: List<String>,
    val primaryModel: String,
    val activeModel: String,
    val bannerText: String,
    val detailText: String,
    val isSuccess: Boolean
)

data class AgentTurn(
    val agent: AgentRole,
    val text: String,
    val language: String = "EN",
    val artifactCategory: ArtifactCategory? = null,
    val artifactTitle: String? = null,
    val artifactContent: String? = null,
    val score: Int? = null
)

sealed interface ThumbnailGenState {
    data object Idle : ThumbnailGenState
    data object Loading : ThumbnailGenState
    data class Success(val bitmap: android.graphics.Bitmap, val prompt: String) : ThumbnailGenState
    data class Error(val message: String) : ThumbnailGenState
}

enum class TrendPlatform(val wire: String, val label: String) {
    YOUTUBE("YOUTUBE", "YouTube"),
    FACEBOOK("FACEBOOK", "Facebook");

    companion object {
        fun fromWire(raw: String?): TrendPlatform =
            if (raw.equals("FACEBOOK", ignoreCase = true) || raw?.contains("fb", ignoreCase = true) == true) {
                FACEBOOK
            } else {
                YOUTUBE
            }
    }
}

enum class TrendFormat(val wire: String, val label: String) {
    SHORT("SHORT", "Short / Reel"),
    LONG("LONG", "Long Video");

    companion object {
        fun fromWire(raw: String?): TrendFormat {
            val norm = raw?.trim()?.lowercase().orEmpty()
            return if (norm.contains("short") || norm.contains("reel")) SHORT else LONG
        }
    }
}

data class TrendingVideoItem(
    val id: String,
    val title: String,
    val platform: TrendPlatform,
    val format: TrendFormat,
    val creatorOrChannel: String = "",
    val viewsSignal: String = "",
    val hookAnalysis: String = "",
    val whyViral: String = "",
    val remakeIdea: String = "",
    val sourceUrl: String = "",
    val isLiveGrounded: Boolean = false,
    val isCustom: Boolean = false,
    val fetchedAt: Long = System.currentTimeMillis()
)

sealed interface TrendRadarState {
    data object Idle : TrendRadarState
    data object Loading : TrendRadarState
    data class Error(val message: String) : TrendRadarState
}

