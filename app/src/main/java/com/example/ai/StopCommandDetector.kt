package com.example.ai

/**
 * Detects instant voice barge-in stop/silence commands in Bengali, English, and Banglish.
 * Uses strict phrase / short-utterance matching to avoid false triggers inside longer questions
 * like "how do I stop scrolling on Reels?".
 */
object StopCommandDetector {
    private val exactBanglaPhrases = listOf(
        "চুপ",
        "সবাই চুপ",
        "থামো",
        "থামেন",
        "থামুন",
        "চুপ করো",
        "চুপ কর",
        "চুপ থাকো",
        "বন্ধ করো",
        "বন্ধ কর",
        "থাম",
        "থেমে যাও",
        "থেমে যা",
        "স্টপ",
        "স্টপ করো",
        "স্টপ কর",
        "চুপ হও",
        "চুপ হয়ে যাও",
        "চুপ হয়ে যাও"
    )

    private val exactEnglishPhrases = listOf(
        "stop",
        "quiet",
        "silence",
        "be quiet",
        "stop talking",
        "shut up",
        "hush",
        "pause",
        "chup",
        "shobai chup",
        "sobai chup",
        "sobai chup koro",
        "thamo",
        "tham",
        "chup koro",
        "chup kor",
        "chup thako"
    )

    private val banglaTokenRegex = Regex("(সবাই\\s+চুপ|চুপ\\s+করো|চুপ\\s+কর|চুপ\\s+থাকো|চুপ\\s+হও|চুপ\\s+হয়ে\\s+যাও|চুপ\\s+হয়ে\\s+যাও|বন্ধ\\s+করো|বন্ধ\\s+কর|স্টপ\\s+করো|স্টপ\\s+কর|থেমে\\s+যাও|থেমে\\s+যা|স্টপ|চুপ|থামো|থামেন|থামুন|থাম)")
    private val asciiTokenRegex = Regex("\\b(stop|quiet|silence|be quiet|stop talking|pause|chup|shobai chup|sobai chup|thamo|tham|chup koro|chup kor)\\b")

    fun isStopCommand(rawText: String): Boolean {
        val cleaned = rawText
            .trim()
            .lowercase()
            .replace(Regex("[.,!?।\"'`]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (cleaned.isEmpty()) return false

        // Exact match always wins
        if (cleaned in exactBanglaPhrases || cleaned in exactEnglishPhrases) {
            return true
        }

        // For short natural barge-in commands (<= 6 words), allow conversational fillers
        // e.g., "আরে সবাই চুপ করো", "এবার একটু থামো", "ok guys stop talking"
        val wordCount = cleaned.split(' ').count { it.isNotBlank() }
        if (wordCount <= 6) {
            if (banglaTokenRegex.containsMatchIn(cleaned) || asciiTokenRegex.containsMatchIn(cleaned)) {
                return true
            }
        }

        return false
    }
}
