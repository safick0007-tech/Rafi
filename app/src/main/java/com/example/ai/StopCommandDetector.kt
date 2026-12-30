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
        "চুপ করো",
        "চুপ কর",
        "চুপ থাকো",
        "বন্ধ করো",
        "বন্ধ কর",
        "থাম"
    )

    private val exactEnglishPhrases = listOf(
        "stop",
        "quiet",
        "silence",
        "be quiet",
        "stop talking",
        "shut up",
        "hush",
        "chup",
        "shobai chup",
        "sobai chup",
        "sobai chup koro",
        "thamo",
        "chup koro",
        "chup kor",
        "chup thako"
    )

    private val banglaTokenRegex = Regex("(সবাই\\s+চুপ|চুপ\\s+করো|চুপ\\s+কর|চুপ\\s+থাকো|বন্ধ\\s+করো|চুপ|থামো|থাম)")
    private val asciiTokenRegex = Regex("\\b(stop|quiet|silence|be quiet|stop talking|chup|shobai chup|sobai chup|thamo|chup koro|chup kor)\\b")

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

        // For short barge-in commands (<= 4 words), allow trailing/leading filler words
        // e.g., "hey stop", "plz চুপ করো", "ok সবাই চুপ", "ria chup"
        val wordCount = cleaned.split(' ').count { it.isNotBlank() }
        if (wordCount <= 4) {
            if (banglaTokenRegex.containsMatchIn(cleaned) || asciiTokenRegex.containsMatchIn(cleaned)) {
                return true
            }
        }

        return false
    }
}
