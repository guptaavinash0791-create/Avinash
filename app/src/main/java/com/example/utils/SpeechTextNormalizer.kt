package com.example.utils

/**
 * Context-aware speech normalizer for Mikasa AI.
 *
 * Cleans markdown/emojis/URLs/UI labels AND fixes Hindi/Hinglish pronunciation edge cases
 * (such as singular "hai" vs plural/respectful "hain" and first-person "Main ... hoon")
 * strictly for spoken TTS output without altering the displayed chat transcript.
 */
object SpeechTextNormalizer {

    private val fencedCodeRegex = Regex("""```[\s\S]*?```""")
    private val unclosedCodeRegex = Regex("""```[\s\S]*$""")
    private val inlineCodeRegex = Regex("""`([^`]*)`""")
    private val urlRegex = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)
    private val markdownLinkRegex = Regex("""\[([^\]]+)]\((https?://[^)]+)\)""")
    private val markdownFormattingRegex = Regex("""[*_~#>|]+""")
    private val uiBadgeRegex = Regex(
        """\[(Copy|Copied|Setup|Setup Permission|Open AI Settings|Save|Not Now|Confirm|Cancel)]""",
        RegexOption.IGNORE_CASE
    )
    private val standaloneUiLineRegex = Regex(
        """(?im)(?:^|\n)\s*(?:copied\.?|copy code|tap to retry|setup permission|open ai settings)\s*(?=\n|$)"""
    )
    private val emojiAndSymbolRegex = Regex(
        """[\u200D\uFE0E\uFE0F\uD83C-\uDBFF\uDC00-\uDFFF\u2600-\u27BF\u2300-\u23FF\u2B50\u2B55\u2728\u2764♡♥★☆✓⚠▶🔊→←↑↓▪◦]"""
    )
    private val programmingSymbolsRegex = Regex("""[{}\[\]()<>=+/\\;@$%^&]+""")
    private val repeatPunctuationRegex = Regex("""([!?.,।]){2,}""")
    private val multiSpaceRegex = Regex("""\s+""")

    // First-person "Main ... hai/hain" -> "Main ... hoon"
    private val firstPersonHaiRegex = Regex(
        """(?i)\b(main|mai)\b([^.!?।\n]{0,60}?)\b(hai|hain)\b(?=[.!?,।\s]|$)"""
    )

    // Unmistakable singular clauses where "hain" should be spoken as singular "hai"
    private val singularHainPatterns: List<Regex> = listOf(
        Regex("""(?i)\b(ye|yeh|wo|woh)\s+(kya|kaun|kaisa|kaisi|kahan|kab|kyu|kyun)\s+hain\b"""),
        Regex("""(?i)\b(sab|sabhi|sabkuch|sab\s+kuch|sb)\s+(theek|thik|sahi|ready|ok|okay|done|badhiya)\s+hain\b"""),
        Regex("""(?i)\b(ye|yeh|wo|woh)\s+(theek|thik|sahi|achha|accha|galat|ready)\s+hain\b"""),
        Regex("""(?i)\b(mera|meri|tera|teri|tumhara|tumhari|uska|uski|iska|iski)\s+[a-z]+\s+hain\b"""),
        Regex("""(?i)\b(kya|kuch|koi|battery|weather|time|network|wifi|wi-fi|internet)\s+([^.!?।\n]{0,30}?)\bhain\b"""),
        Regex("""(?i)\b(hota|hoti|raha|rahi|gaya|gayi|chuka|chuki|karna|padna|milna|lagta|lagti)\s+hain\b""")
    )

    // Plural/respectful markers where "hain" MUST be preserved
    private val pluralOrRespectfulMarkers = Regex(
        """(?i)\b(aap|log|logon|parents|mummy|papa|teachers|friends|dost|hum|ham|ve|unke|inke|sab\s+log|ye\s+log|woh\s+log|wo\s+log)\b"""
    )

    // Mid-sentence boundary after greeting/affirmation before a new capitalized clause (when emoji/newline was stripped)
    private val greetingCommaPauseRegex = Regex(
        """(?i)\b(bilkul|haan|hanji|ji|theek|thik|achha|accha|sorry|sun|suno|avinash)\b\s+(?=(?:main|mai|aap|tum|ye|yeh|abhi|maine)\b)"""
    )

    private val inlineJsonIntentRegex = Regex("""\{\s*"intent"\s*:\s*"[^"]+"[^}]*\}""")

    fun normalizeForSpeech(
        rawText: String,
        applyPronunciationAndPauseRules: Boolean = true
    ): String {
        val trimmedInput = rawText.trim()
        if (trimmedInput.isBlank()) return ""

        // Never read raw JSON command payloads aloud
        val unwrapped = trimmedInput
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if ((unwrapped.startsWith("{") && unwrapped.endsWith("}")) ||
            (unwrapped.startsWith("[") && unwrapped.endsWith("]"))
        ) {
            if (unwrapped.contains("\"intent\"") || unwrapped.contains("\":")) {
                return ""
            }
        }

        var cleaned = rawText
            .replace(inlineJsonIntentRegex, " ")
            .replace(markdownLinkRegex, "$1")
            .replace(uiBadgeRegex, " ")
            .replace(standaloneUiLineRegex, " ")
            .replace(fencedCodeRegex, " Code screen par diya gaya hai. ")
            .replace(unclosedCodeRegex, " Code screen par diya gaya hai. ")
            .replace(inlineCodeRegex, "$1")
            .replace(urlRegex, " ")
            .replace(markdownFormattingRegex, " ")
            .replace(Regex("""([.!?।])\s*""" + emojiAndSymbolRegex.pattern), "$1 ")
            .replace(emojiAndSymbolRegex, ", ")
            .replace(programmingSymbolsRegex, " ")
            .replace("•", ", ")
            .replace("—", ", ")
            .replace("–", ", ")
            .replace(repeatPunctuationRegex, "$1")
            .replace(Regex("""\s*,\s*,"""), ",")
            .replace(Regex("""([.!?।])\s*,"""), "$1")
            .replace(Regex(""",\s*([.!?।])"""), "$1")
            .replace(multiSpaceRegex, " ")
            .trim()

        cleaned = cleaned.trimStart('.', ',', '-', ':', ';').trimEnd(',', '-', ':', ';').trim()
        if (cleaned.isBlank()) return ""

        if (applyPronunciationAndPauseRules) {
            cleaned = normalizeHindiHinglishPronunciation(cleaned)
            cleaned = smoothConversationalPauses(cleaned)
        }

        return cleaned
            .replace(multiSpaceRegex, " ")
            .replace(Regex("""\s+([,.!?।])"""), "$1")
            .trim()
    }

    /**
     * Context-aware Hindi/Hinglish normalization:
     * - Fixes "Main ready hai" -> "Main ready hoon"
     * - Fixes singular "Ye kya hain?" / "Sab theek hain." -> "hai"
     * - Preserves plural/respectful "Aap kaise hain?", "Parents ghar par hain.", "Woh log ready hain."
     * - Preserves singular "Kaise hai?", "Sab theek hai.", "Ye kya hai?"
     */
    fun normalizeHindiHinglishPronunciation(text: String): String {
        if (text.isBlank()) return ""

        // Process sentence by sentence so plural/respectful markers stay scoped to their own clause
        val sentences = splitIntoSpeakableSentences(text)
        return sentences.joinToString(" ") { clause ->
            var normalized = clause

            // 1. Fix first-person "Main ... hai/hain" -> "Main ... hoon"
            // Skip if the sentence contains a third-person/possessive noun like "mera naam" or "is me"
            if (!Regex("""(?i)\b(mera|meri|mere|isme|usme|yahan|wahan)\b""").containsMatchIn(normalized)) {
                normalized = firstPersonHaiRegex.replace(normalized) { match ->
                    val pronoun = match.groupValues[1]
                    val middle = match.groupValues[2]
                    if (Regex("""(?i)\b(kya|kaun|kaisa|kaisi|hai)\b""").containsMatchIn(middle)) {
                        match.value
                    } else {
                        val replacement = if (match.groupValues[3].first().isUpperCase()) "Hoon" else "hoon"
                        "$pronoun$middle$replacement"
                    }
                }
            }

            // 2. Fix unmistakable singular "hain" -> "hai" unless plural/respectful marker governs the clause
            val hasPluralOrRespectful = pluralOrRespectfulMarkers.containsMatchIn(normalized)
            if (!hasPluralOrRespectful) {
                for (pattern in singularHainPatterns) {
                    normalized = pattern.replace(normalized) { match ->
                        match.value.replace(Regex("""(?i)\bhain\b""")) { wordMatch ->
                            if (wordMatch.value.first().isUpperCase()) "Hai" else "hai"
                        }
                    }
                }
            }

            normalized
        }
    }

    private fun smoothConversationalPauses(text: String): String {
        var smoothed = greetingCommaPauseRegex.replace(text) { match ->
            "${match.groupValues[1]}, "
        }
        // Lowercase trailing "Main" after comma ("Bilkul Avinash, Main help..." -> "Bilkul Avinash, main help...")
        smoothed = smoothed.replace(Regex(""",\s+Main\b"""), ", main")
        return smoothed
    }

    fun hasSpeakableContent(rawText: String, applyPronunciationAndPauseRules: Boolean = true): Boolean {
        return normalizeForSpeech(rawText, applyPronunciationAndPauseRules).isNotBlank()
    }

    fun splitIntoSpeakableSentences(cleanedText: String): List<String> {
        if (cleanedText.isBlank()) return emptyList()
        val parts = cleanedText
            .split(Regex("""(?<=[.!?।])\s+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return if (parts.isEmpty()) listOf(cleanedText) else parts
    }
}
