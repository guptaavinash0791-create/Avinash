package com.example.services

import com.example.types.Message
import com.example.types.ProactiveActionType
import com.example.types.ProactiveSuggestion
import com.example.utils.Constants
import com.example.utils.SmartSuggestion

/**
 * Generates contextual suggestion chips and sparse, anti-spam proactive suggestions.
 */
class SmartSuggestionEngine {

    private var lastProactiveTurnIndex = -10
    private val dismissedCategories = mutableSetOf<String>()

    fun generateContextualChips(
        history: List<Message>,
        isCameraActive: Boolean = false,
        isYouTubeActive: Boolean = false
    ): List<SmartSuggestion> {
        if (isCameraActive) {
            return listOf(
                SmartSuggestion("cam_see", "What do you see?", "Is camera frame me kya dikh raha hai?"),
                SmartSuggestion("cam_read", "Read text", "Camera ke samne jo text likha hai use clear padh ke batao."),
                SmartSuggestion("cam_explain", "Explain object", "Camera me jo object ya screen dikh rahi hai usko simple Hinglish me explain karo."),
                SmartSuggestion("cam_notes", "Quick notes", "Is image/board se short bullet study notes banao.")
            )
        }

        val recentText = history.takeLast(2).joinToString(" ") { it.content }.lowercase()
        if (isYouTubeActive && !recentText.contains("```")) {
            return listOf(
                SmartSuggestion("yt_pause", "Pause playback", "Pause music"),
                SmartSuggestion("yt_next", "Next video", "Next track"),
                SmartSuggestion("yt_notes", "Topic notes", "Jo topic main dekh raha hoon uske short Hinglish notes banao: "),
                SmartSuggestion("yt_explain", "Explain concept", "Is video topic ko simple words me samjhao: ")
            )
        }

        if (recentText.isBlank()) return Constants.BASE_SMART_SUGGESTIONS

        return when {
            recentText.contains("```") ||
                recentText.contains("kotlin") ||
                recentText.contains("python") ||
                recentText.contains("javascript") ||
                recentText.contains("typescript") ||
                recentText.contains("debug") ||
                recentText.contains("error") ||
                recentText.contains("function") ||
                recentText.contains("code") -> {
                listOf(
                    SmartSuggestion("explain_code", "Explain code", "Is code ko line-by-line simple Hinglish me samjhao:\n"),
                    SmartSuggestion("debug_code", "Debug this", "Is code me bugs find karke fix karo:\n"),
                    SmartSuggestion("optimize_code", "Optimize it", "Is code ko optimize aur refactor karo:\n"),
                    SmartSuggestion("write_tests", "Test examples", "Is code ke edge cases aur test examples likho:\n"),
                    SmartSuggestion("summarize", "Summarize", "Iska short summary banao:\n")
                )
            }

            recentText.contains("study") ||
                recentText.contains("exam") ||
                recentText.contains("padhai") ||
                recentText.contains("revision") ||
                recentText.contains("chapter") ||
                recentText.contains("notes") ||
                recentText.contains("quiz") -> {
                listOf(
                    SmartSuggestion("make_notes", "Make notes", "Is topic ke crisp revision notes bullet points me banao:\n"),
                    SmartSuggestion("quiz_me", "Quiz me", "Is topic par 5 short MCQ practice questions puchho."),
                    SmartSuggestion("explain_simply", "Explain simply", "Isko beginner-friendly easy Hinglish me samjhao:\n"),
                    SmartSuggestion("study_plan", "Study plan", "Is topic ke liye 2-day revision timetable banao."),
                    SmartSuggestion("flashcards", "Flashcards", "Is topic ke 5 quick flashcards (Q -> A) banao.")
                )
            }

            else -> {
                val longReply = (history.lastOrNull()?.content?.length ?: 0) > 320
                if (longReply) {
                    listOf(
                        SmartSuggestion("summarize_last", "Summarize", "Upar wale answer ko 3-4 short bullet points me summarize karo."),
                        SmartSuggestion("translate_hi", "Translate", "Isko natural Hindi / Hinglish me translate karo.")
                    ) + Constants.BASE_SMART_SUGGESTIONS.filterNot { it.id == "summarize" || it.id == "translate" }
                } else {
                    Constants.BASE_SMART_SUGGESTIONS
                }
            }
        }.distinctBy { it.id }
    }

    fun evaluateProactiveSuggestion(
        userMessage: String,
        turnCount: Int
    ): ProactiveSuggestion? {
        // Anti-spam cooldown: wait at least 3 turns between proactive nudges
        if (turnCount - lastProactiveTurnIndex < 3) return null

        val lower = userMessage.lowercase().trim()
        val candidate = when {
            (lower.contains("exam") || lower.contains("test hai") || lower.contains("pariksha")) &&
                !dismissedCategories.contains("exam_routine") -> {
                ProactiveSuggestion(
                    id = "exam_routine",
                    title = "Exam Prep Routine?",
                    message = "Chaaho to main kal ke liye study routine bana sakti hoon.",
                    actionLabel = "Create Study Plan",
                    actionType = ProactiveActionType.CREATE_STUDY_ROUTINE,
                    payload = userMessage
                )
            }

            (lower.contains("roz shaam") || lower.contains("daily study") || lower.contains("har roz padh")) &&
                !dismissedCategories.contains("evening_routine") -> {
                ProactiveSuggestion(
                    id = "evening_routine",
                    title = "Evening Study Routine",
                    message = "Main ek evening study routine setup kar sakti hoon.",
                    actionLabel = "Setup Routine",
                    actionType = ProactiveActionType.CREATE_STUDY_ROUTINE,
                    payload = "Evening Study Routine|06:00 PM|Daily"
                )
            }

            (lower.contains("focus nahi") || lower.contains("distract") || lower.contains("syllabus pending")) &&
                !dismissedCategories.contains("study_mode_nudge") -> {
                ProactiveSuggestion(
                    id = "study_mode_nudge",
                    title = "Try Study Mode",
                    message = "Chaaho to Study Mode me 45-min focus session aur topic goals start kar sakte hain.",
                    actionLabel = "Open Study Mode",
                    actionType = ProactiveActionType.OPEN_STUDY_MODE
                )
            }

            else -> null
        }

        if (candidate != null) {
            lastProactiveTurnIndex = turnCount
        }
        return candidate
    }

    fun dismissSuggestion(suggestionId: String) {
        dismissedCategories.add(suggestionId)
    }

    fun resetCooldownForTest() {
        lastProactiveTurnIndex = -10
        dismissedCategories.clear()
    }
}
