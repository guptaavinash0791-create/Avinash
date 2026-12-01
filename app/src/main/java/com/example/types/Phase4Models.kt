package com.example.types

import java.util.UUID

enum class RoutineTriggerType(val label: String) {
    TIME_BASED("Time-Based"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    CUSTOM("Custom Trigger")
}

enum class RoutineActionType(val label: String, val androidOnlyInBackground: Boolean = false) {
    START_STUDY_MODE("Start Study Mode", false),
    OPEN_CODING_MODE("Open Coding Mode", false),
    SHOW_REMINDER("Show In-App Reminder", false),
    SPEAK_MESSAGE("Speak Message", false),
    CREATE_TASK("Checklist / Task Prompt", false),
    OPEN_APP("Open App (Device)", true),
    PLAY_MEDIA("Play Media (Device)", true)
}

data class RoutineItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val triggerType: RoutineTriggerType = RoutineTriggerType.DAILY,
    val timeLabel: String = "07:00 PM",
    val repeatDays: String = "Daily",
    val actionType: RoutineActionType = RoutineActionType.START_STUDY_MODE,
    val actionPayload: String = "",
    val isEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class ReminderItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val scheduledTimeLabel: String = "Tomorrow • 07:00 AM",
    val scheduledAtMillis: Long = System.currentTimeMillis() + 3600_000L,
    val repeatLabel: String = "Once",
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class CustomCommandActionType(val label: String) {
    OPEN_STUDY_MODE("Open Study Mode + Focus"),
    OPEN_CODING_MODE("Open Coding Mode"),
    SHOW_TOMORROW_PLAN("Show Tomorrow Plan & Reminders"),
    RUN_ROUTINE("Run Routine"),
    SEND_PROMPT("Run Custom AI Prompt")
}

data class CustomCommandItem(
    val id: String = UUID.randomUUID().toString(),
    val triggerPhrase: String,
    val description: String,
    val actionType: CustomCommandActionType,
    val actionPayload: String = "",
    val studyDurationMinutes: Int = 60,
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class StudyDifficulty(val label: String, val instruction: String) {
    BEGINNER("Beginner", "Explain very simply with intuitive analogies, small steps, and zero jargon."),
    NORMAL("Normal", "Explain clearly with structured points and practical examples."),
    DETAILED("Detailed", "Give an in-depth academic/exam-ready breakdown with key terms, formulas, and examples.")
}

enum class StudyToolType(val label: String) {
    EXPLAIN("Explain Concept"),
    SUMMARIZE("Make Notes"),
    PRACTICE_QUESTIONS("Practice Qs"),
    QUIZ("Quiz Mode"),
    FLASHCARDS("Flashcards"),
    TIMETABLE("Study Timetable"),
    REVISION_PLAN("Revision Plan"),
    DOUBT_SOLVING("Solve Doubt")
}

data class FlashcardItem(
    val id: String = UUID.randomUUID().toString(),
    val front: String,
    val back: String
)

data class QuizQuestion(
    val id: String = UUID.randomUUID().toString(),
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class StudySession(
    val id: String = UUID.randomUUID().toString(),
    val subject: String,
    val topic: String,
    val targetMinutes: Int = 45,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val elapsedMinutes: Int = 0,
    val goals: List<String> = emptyList(),
    val completedGoals: List<String> = emptyList(),
    val notes: String = "",
    val focusModeEnabled: Boolean = false,
    val isActive: Boolean = true
)

data class StudySessionSummary(
    val subject: String,
    val topic: String,
    val durationMinutes: Int,
    val learnedSummary: String,
    val pendingTopics: List<String>,
    val suggestedRevision: String,
    val nextSessionSuggestion: String
)

enum class CodingLanguage(val label: String) {
    KOTLIN("Kotlin"),
    PYTHON("Python"),
    JAVASCRIPT("JavaScript"),
    TYPESCRIPT("TypeScript"),
    JAVA("Java"),
    HTML("HTML"),
    CSS("CSS"),
    SQL("SQL"),
    OTHER("General")
}

enum class CodingActionType(val label: String, val promptPrefix: String) {
    EXPLAIN("Explain Code", "Explain this code step-by-step clearly with key flow and edge cases:"),
    DEBUG("Debug", "Debug this code, identify root cause, and provide the corrected version:"),
    FIND_ERRORS("Find Errors", "Inspect this code for syntax, runtime, and logical bugs:"),
    REFACTOR("Refactor", "Refactor this code for clean structure, readability, and maintainability:"),
    OPTIMIZE("Optimize", "Optimize this code for better time/space complexity without breaking behavior:"),
    EXAMPLES("Examples", "Write clean, well-commented examples with edge-case tests for:"),
    EXPLAIN_ERRORS("Explain Error", "Explain what this error message means and how to fix it:"),
    CONVERT_LANGUAGE("Convert Language", "Convert this code cleanly while preserving behavior:")
}

enum class ProactiveActionType {
    OPEN_ROUTINE_BUILDER,
    OPEN_STUDY_MODE,
    CREATE_STUDY_ROUTINE,
    CREATE_REMINDER
}

data class ProactiveSuggestion(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val actionLabel: String,
    val actionType: ProactiveActionType,
    val payload: String = ""
)
