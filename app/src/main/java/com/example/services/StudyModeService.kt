package com.example.services

import com.example.types.FlashcardItem
import com.example.types.QuizQuestion
import com.example.types.StudyDifficulty
import com.example.types.StudySession
import com.example.types.StudySessionSummary
import com.example.types.StudyToolType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages Mikasa AI Study Mode: active study sessions, goals, focus UI,
 * difficulty-adapted prompts, quiz/flashcard helpers, and end-of-session summaries.
 */
class StudyModeService {

    private val _activeSession = MutableStateFlow<StudySession?>(null)
    val activeSession: StateFlow<StudySession?> = _activeSession.asStateFlow()

    private val _lastSummary = MutableStateFlow<StudySessionSummary?>(null)
    val lastSummary: StateFlow<StudySessionSummary?> = _lastSummary.asStateFlow()

    private val _difficulty = MutableStateFlow(StudyDifficulty.NORMAL)
    val difficulty: StateFlow<StudyDifficulty> = _difficulty.asStateFlow()

    fun setDifficulty(level: StudyDifficulty) {
        _difficulty.value = level
    }

    fun startSession(
        subject: String,
        topic: String,
        durationMinutes: Int = 45,
        goals: List<String> = emptyList(),
        focusMode: Boolean = false
    ): StudySession {
        val cleanSubject = subject.trim().ifBlank { "General Study" }
        val cleanTopic = topic.trim().ifBlank { cleanSubject }
        val resolvedGoals = if (goals.isEmpty()) {
            listOf(
                "Understand core concept of $cleanTopic",
                "Review key notes & formulas",
                "Solve 3 practice questions"
            )
        } else {
            goals
        }
        val session = StudySession(
            subject = cleanSubject,
            topic = cleanTopic,
            targetMinutes = durationMinutes.coerceIn(10, 240),
            goals = resolvedGoals,
            focusModeEnabled = focusMode,
            isActive = true
        )
        _activeSession.value = session
        _lastSummary.value = null
        return session
    }

    fun toggleGoal(goal: String) {
        val current = _activeSession.value ?: return
        val updated = if (current.completedGoals.contains(goal)) {
            current.completedGoals - goal
        } else {
            current.completedGoals + goal
        }
        _activeSession.value = current.copy(completedGoals = updated)
    }

    fun toggleFocusMode() {
        val current = _activeSession.value ?: return
        _activeSession.value = current.copy(focusModeEnabled = !current.focusModeEnabled)
    }

    fun updateSessionNotes(notes: String) {
        val current = _activeSession.value ?: return
        _activeSession.value = current.copy(notes = notes)
    }

    fun tickMinute() {
        val current = _activeSession.value ?: return
        if (!current.isActive) return
        _activeSession.value = current.copy(elapsedMinutes = current.elapsedMinutes + 1)
    }

    fun endSession(): StudySessionSummary? {
        val current = _activeSession.value ?: return null
        val elapsed = ((System.currentTimeMillis() - current.startedAtMillis) / 60_000L)
            .toInt()
            .coerceAtLeast(current.elapsedMinutes)
            .coerceAtLeast(1)

        val pending = current.goals.filterNot { current.completedGoals.contains(it) }
        val learnedText = buildString {
            append("Covered ${current.topic} (${current.subject}) • ${current.completedGoals.size}/${current.goals.size} goals completed.")
            if (current.notes.isNotBlank()) {
                append(" Notes: ${current.notes.take(120)}")
            }
        }
        val summary = StudySessionSummary(
            subject = current.subject,
            topic = current.topic,
            durationMinutes = elapsed,
            learnedSummary = learnedText,
            pendingTopics = pending,
            suggestedRevision = if (pending.isEmpty()) {
                "Quick 10-min flashcard revision tomorrow morning."
            } else {
                "Revise pending goal: ${pending.first()} before next session."
            },
            nextSessionSuggestion = "Next: 30-min practice quiz on ${current.topic}."
        )
        _activeSession.value = null
        _lastSummary.value = summary
        return summary
    }

    fun buildStudyPrompt(
        tool: StudyToolType,
        subject: String,
        topic: String,
        difficulty: StudyDifficulty = _difficulty.value
    ): String {
        val subj = subject.trim().ifBlank { "General" }
        val top = topic.trim().ifBlank { subj }
        val levelGuide = difficulty.instruction

        return when (tool) {
            StudyToolType.EXPLAIN ->
                "Study Mode [$subj — $top | Level: ${difficulty.label}]: $levelGuide Explain \"$top\" clearly in friendly Hinglish/English."
            StudyToolType.SUMMARIZE ->
                "Study Mode [$subj — $top | Level: ${difficulty.label}]: Create crisp, exam-ready bullet-point notes and key takeaways for \"$top\". $levelGuide"
            StudyToolType.PRACTICE_QUESTIONS ->
                "Study Mode [$subj — $top | Level: ${difficulty.label}]: Generate 5 practice questions on \"$top\" with short hints and step-by-step answers."
            StudyToolType.QUIZ ->
                "Study Mode [$subj — $top | Level: ${difficulty.label}]: Start a 5-question multiple choice quiz on \"$top\". Show options A/B/C/D and answer key at the end."
            StudyToolType.FLASHCARDS ->
                "Study Mode [$subj — $top]: Create 5 concise revision flashcards in Q -> A format for \"$top\"."
            StudyToolType.TIMETABLE ->
                "Study Mode [$subj — $top]: Build a realistic, balanced study timetable covering \"$top\" with short breaks and revision slots."
            StudyToolType.REVISION_PLAN ->
                "Study Mode [$subj — $top]: Design a 3-day spaced revision plan for \"$top\" focusing on common mistakes and high-yield points."
            StudyToolType.DOUBT_SOLVING ->
                "Study Mode [$subj — $top | Level: ${difficulty.label}]: Solve this doubt step-by-step clearly: $top. $levelGuide"
        }
    }

    fun buildStarterFlashcards(topic: String): List<FlashcardItem> {
        val clean = topic.trim().ifBlank { "Core Concept" }
        return listOf(
            FlashcardItem(front = "What is the core definition of $clean?", back = "Summarize the primary purpose and key principle of $clean in 1-2 lines."),
            FlashcardItem(front = "Where is $clean commonly applied?", back = "Identify 2 practical exam or real-world examples using $clean."),
            FlashcardItem(front = "What is a common mistake in $clean?", back = "Check edge cases, assumptions, or sign/complexity errors.")
        )
    }

    fun buildStarterQuiz(topic: String): List<QuizQuestion> {
        val clean = topic.trim().ifBlank { "This Topic" }
        return listOf(
            QuizQuestion(
                question = "When revising $clean, which approach improves retention most?",
                options = listOf(
                    "Active recall with practice questions",
                    "Passive re-reading without notes",
                    "Skipping examples completely",
                    "Cramming without breaks"
                ),
                correctIndex = 0,
                explanation = "Active recall + short spaced practice locks concepts into memory."
            )
        )
    }
}
