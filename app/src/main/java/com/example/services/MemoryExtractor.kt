package com.example.services

import com.example.types.MemoryConsentProposal
import com.example.types.MemoryItem
import com.example.types.MemoryType
import com.example.utils.Helpers

data class MemoryExtractionOutcome(
    val directSaveItem: MemoryItem? = null,
    val consentProposal: MemoryConsentProposal? = null,
    val blockedSensitive: Boolean = false
)

/**
 * Classifies user messages into structured memories, resolves preference keys
 * for contradictory updates, blocks sensitive credentials, and decides when to
 * ask for optional consent vs save explicitly requested memories.
 */
class MemoryExtractor {

    fun inferPreferenceKey(content: String, type: MemoryType): String? {
        val lower = content.lowercase()
        return when {
            lower.contains("hinglish") || lower.contains("hindi") || lower.contains("english") -> {
                if (lower.contains("prefer") || lower.contains("reply") || lower.contains("baat") ||
                    lower.contains("language") || lower.contains("speak")
                ) {
                    "language_pref"
                } else null
            }
            lower.contains("concise") || lower.contains("short answer") || lower.contains("brief") ||
                lower.contains("detailed answer") || lower.contains("detail me") -> "response_style"
            lower.contains("purple") || lower.contains("violet") || lower.contains("cyan") ||
                lower.contains("sakura") || lower.contains("dark mode") -> "ui_theme"
            type == MemoryType.CODING_CONTEXT && (lower.contains("working on") || lower.contains("project")) ->
                "active_project"
            else -> null
        }
    }

    fun analyzeMessage(
        rawMessage: String,
        existingMemories: List<MemoryItem>
    ): MemoryExtractionOutcome {
        val trimmed = rawMessage.trim()
        if (trimmed.length < 6) return MemoryExtractionOutcome()

        if (Helpers.containsSensitiveData(trimmed)) {
            return MemoryExtractionOutcome(blockedSensitive = true)
        }

        val lower = trimmed.lowercase()

        // 1. Explicit user instruction to remember ("Isse yaad rakhna" / "Remember that...")
        val explicitTrigger = lower.contains("yaad rakh") ||
            lower.contains("remember that") ||
            lower.contains("remember this") ||
            lower.contains("save to memory") ||
            lower.contains("memory me save")

        if (explicitTrigger) {
            val cleanedFact = cleanExplicitMemoryPhrase(trimmed)
            if (cleanedFact.length < 3 || Helpers.containsSensitiveData(cleanedFact)) {
                return MemoryExtractionOutcome(blockedSensitive = Helpers.containsSensitiveData(cleanedFact))
            }
            val type = classifyText(cleanedFact)
            val prefKey = inferPreferenceKey(cleanedFact, type)
            return MemoryExtractionOutcome(
                directSaveItem = MemoryItem(
                    type = type,
                    content = cleanedFact.take(240),
                    preferenceKey = prefKey,
                    isPinned = true
                )
            )
        }

        // 2. Implicit high-signal preferences / study / coding context -> Optional Consent Proposal
        val proposal = detectConsentProposal(trimmed, lower)
        if (proposal != null) {
            val alreadyExists = existingMemories.any {
                it.content.equals(proposal.content, ignoreCase = true) ||
                    (proposal.preferenceKey != null &&
                        it.preferenceKey == proposal.preferenceKey &&
                        it.content.equals(proposal.content, ignoreCase = true))
            }
            if (!alreadyExists) {
                return MemoryExtractionOutcome(consentProposal = proposal)
            }
        }

        return MemoryExtractionOutcome()
    }

    fun classifyText(text: String): MemoryType {
        val lower = text.lowercase()
        return when {
            lower.contains("hinglish") || lower.contains("hindi") || lower.contains("english") ||
                lower.contains("concise") || lower.contains("short answer") || lower.contains("prefer") ||
                lower.contains("pasand") -> MemoryType.USER_PREFERENCE
            lower.contains("purple") || lower.contains("violet") || lower.contains("ui") ||
                lower.contains("theme") || lower.contains("mera naam") || lower.contains("my name") ->
                MemoryType.PERSONALIZATION
            lower.contains("exam") || lower.contains("study") || lower.contains("padhai") ||
                lower.contains("syllabus") || lower.contains("revision") || lower.contains("weak topic") ->
                MemoryType.STUDY_CONTEXT
            lower.contains("kotlin") || lower.contains("python") || lower.contains("javascript") ||
                lower.contains("typescript") || lower.contains("mikasa ai") || lower.contains("coding") ||
                lower.contains("project") -> MemoryType.CODING_CONTEXT
            lower.contains("routine") || lower.contains("schedule") || lower.contains("roz") ||
                lower.contains("daily") -> MemoryType.ROUTINE
            else -> MemoryType.IMPORTANT_CONTEXT
        }
    }

    private fun detectConsentProposal(trimmed: String, lower: String): MemoryConsentProposal? {
        return when {
            lower.contains("hinglish") && (lower.contains("prefer") || lower.contains("pasand") || lower.contains("baat")) ->
                MemoryConsentProposal(
                    type = MemoryType.USER_PREFERENCE,
                    content = "User prefers Hinglish responses.",
                    preferenceKey = "language_pref",
                    promptMessage = "Maine note kiya ki tum Hinglish responses prefer karte ho. Kya ise memory me save karun?"
                )

            lower.contains("hindi") && (lower.contains("prefer") || lower.contains("reply in hindi") || lower.contains("hindi me baat")) ->
                MemoryConsentProposal(
                    type = MemoryType.USER_PREFERENCE,
                    content = "User prefers Hindi responses.",
                    preferenceKey = "language_pref",
                    promptMessage = "Maine note kiya ki tum Hindi responses prefer karte ho. Kya ise memory me save karun?"
                )

            (lower.contains("english me baat") || lower.contains("reply in english") || lower.contains("prefer english")) ->
                MemoryConsentProposal(
                    type = MemoryType.USER_PREFERENCE,
                    content = "User prefers English responses.",
                    preferenceKey = "language_pref",
                    promptMessage = "Maine note kiya ki tum English responses prefer karte ho. Kya ise memory me save karun?"
                )

            (lower.contains("concise") || lower.contains("short answer") || lower.contains("chhota answer")) ->
                MemoryConsentProposal(
                    type = MemoryType.USER_PREFERENCE,
                    content = "User prefers concise answers.",
                    preferenceKey = "response_style",
                    promptMessage = "Maine note kiya ki tum concise answers pasand karte ho. Kya ise memory me save karun?"
                )

            (lower.contains("detailed answer") || lower.contains("detail me samjhao")) && lower.contains("always") ->
                MemoryConsentProposal(
                    type = MemoryType.USER_PREFERENCE,
                    content = "User prefers detailed explanations.",
                    preferenceKey = "response_style",
                    promptMessage = "Maine note kiya ki tum detailed explanations prefer karte ho. Kya ise memory me save karun?"
                )

            (lower.contains("purple") || lower.contains("violet")) && (lower.contains("ui") || lower.contains("theme") || lower.contains("pasand") || lower.contains("prefer")) ->
                MemoryConsentProposal(
                    type = MemoryType.PERSONALIZATION,
                    content = "User prefers purple/violet UI.",
                    preferenceKey = "ui_theme",
                    promptMessage = "Maine note kiya ki tumhe purple/violet UI pasand hai. Kya ise memory me save karun?"
                )

            lower.contains("working on mikasa") || lower.contains("mikasa ai par kaam") ->
                MemoryConsentProposal(
                    type = MemoryType.CODING_CONTEXT,
                    content = "User is working on Mikasa AI.",
                    preferenceKey = "active_project",
                    promptMessage = "Maine note kiya ki tum Mikasa AI project par kaam kar rahe ho. Kya ise memory me save karun?"
                )

            (lower.contains("mera exam") || lower.contains("my exam") || lower.contains("weak in")) && trimmed.length in 10..180 ->
                MemoryConsentProposal(
                    type = MemoryType.STUDY_CONTEXT,
                    content = trimmed,
                    preferenceKey = null,
                    promptMessage = "Kya main ye study context yaad rakhun taaki revision aur tips me help kar sakun?"
                )

            else -> null
        }
    }

    private fun cleanExplicitMemoryPhrase(input: String): String {
        return input
            .replace(Regex("""(?i)^(isse yaad rakhna|ise yaad rakhna|yaad rakhna|remember that|remember this|save to memory)[:,\s-]*"""), "")
            .replace(Regex("""(?i)[,.\s]*(isse yaad rakhna|ise yaad rakhna|yaad rakhna|remember that|remember this)\.?$"""), "")
            .trim()
            .ifBlank { input.trim() }
    }
}
