package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.android.apps.AppLauncherService
import com.example.android.apps.YouTubeService
import com.example.android.location.LocationService
import com.example.android.media.MediaControlService
import com.example.android.notifications.NotificationAccessManager
import com.example.android.permissions.AndroidPermissionManager
import com.example.domain.commands.ActionConfirmationService
import com.example.domain.commands.CommandExecutor
import com.example.services.CodingModeService
import com.example.services.CommandRouter
import com.example.services.CustomCommandService
import com.example.services.MemoryExtractor
import com.example.services.MemoryManager
import com.example.services.MemoryStore
import com.example.services.ReminderService
import com.example.services.RoutineRunOutcome
import com.example.services.RoutineService
import com.example.services.SessionMemoryService
import com.example.services.SmartSuggestionEngine
import com.example.services.StudyModeService
import com.example.types.CodingActionType
import com.example.types.CodingLanguage
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.MemorySaveResult
import com.example.types.MemoryType
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.ProactiveActionType
import com.example.types.RoutineActionType
import com.example.types.RoutineTriggerType
import com.example.types.StudyDifficulty
import com.example.types.StudyToolType
import com.example.utils.VoiceTextCleaner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4FeaturesTest {

    private lateinit var context: Context
    private lateinit var memoryService: SessionMemoryService
    private lateinit var reminderService: ReminderService
    private lateinit var routineService: RoutineService
    private lateinit var customCommandService: CustomCommandService
    private lateinit var studyModeService: StudyModeService
    private lateinit var codingModeService: CodingModeService
    private lateinit var commandRouter: CommandRouter

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        memoryService = SessionMemoryService(context, MemoryStore(context, "test_phase4_memory.json"))
        memoryService.clearMemories()
        reminderService = ReminderService(context)
        reminderService.reminders.value.forEach { reminderService.deleteReminder(it.id) }
        routineService = RoutineService(context)
        routineService.routines.value.forEach { routineService.deleteRoutine(it.id) }
        customCommandService = CustomCommandService(context)
        studyModeService = StudyModeService()
        codingModeService = CodingModeService()

        val permManager = AndroidPermissionManager(context)
        val appLauncher = AppLauncherService(context)
        val executor = CommandExecutor(
            permissionManager = permManager,
            appLauncherService = appLauncher,
            youTubeService = YouTubeService(context, appLauncher),
            mediaControlService = MediaControlService(context),
            locationService = LocationService(context, permManager),
            notificationAccessManager = NotificationAccessManager(permManager),
            confirmationService = ActionConfirmationService(),
            memoryService = memoryService,
            reminderService = reminderService,
            routineService = routineService,
            customCommandService = customCommandService,
            studyModeService = studyModeService
        )
        commandRouter = CommandRouter(
            commandExecutor = executor,
            customCommandService = customCommandService
        )
    }

    @Test
    fun `smart memory supports all 7 categories, search, edit, delete, and export`() = runBlocking {
        assertEquals(7, MemoryType.entries.size)
        assertEquals(MemoryType.IMPORTANT_CONTEXT, MemoryType.fromStoredName("IMPORTANT_INFO"))

        memoryService.addMemory(MemoryType.USER_PREFERENCE, "User prefers Hinglish.")
        memoryService.addMemory(MemoryType.CODING_CONTEXT, "User is working on Mikasa AI.")
        memoryService.addMemory(MemoryType.STUDY_CONTEXT, "Preparing for DSA algorithms exam.")

        val codingResults = memoryService.searchMemories("Mikasa", MemoryType.CODING_CONTEXT)
        assertEquals(1, codingResults.size)

        val item = codingResults.first()
        assertTrue(memoryService.updateMemory(item.id, MemoryType.CODING_CONTEXT, "User is building Mikasa AI Phase 4."))
        assertTrue(memoryService.memories.value.any { it.content.contains("Phase 4") })

        val exported = memoryService.exportMemories()
        assertTrue(exported.contains("Mikasa AI Exported Memories"))
        assertTrue(exported.contains("Phase 4"))

        memoryService.removeMemory(item.id)
        assertFalse(memoryService.memories.value.any { it.id == item.id })
    }

    @Test
    fun `contradictory preference updates replace old preference cleanly`() = runBlocking {
        val r1 = memoryService.addMemoryDetailed(
            type = MemoryType.USER_PREFERENCE,
            content = "User prefers Hinglish responses."
        ) as MemorySaveResult.Saved
        assertFalse(r1.replacedPrevious)

        val r2 = memoryService.addMemoryDetailed(
            type = MemoryType.USER_PREFERENCE,
            content = "User prefers English responses."
        ) as MemorySaveResult.Saved
        assertTrue(r2.replacedPrevious)
        assertEquals(1, memoryService.memories.value.count { it.preferenceKey == "language_pref" })
        assertTrue(memoryService.memories.value.first().content.contains("English"))
    }

    @Test
    fun `sensitive data is never auto-saved and paused memory preserves existing items`() = runBlocking {
        memoryService.addMemory(MemoryType.PERSONALIZATION, "User prefers purple/violet UI.")

        val blockedOtp = memoryService.addMemoryDetailed(
            type = MemoryType.IMPORTANT_CONTEXT,
            content = "My OTP is 491827"
        )
        assertEquals(MemorySaveResult.SensitiveBlocked, blockedOtp)

        val blockedKey = memoryService.addMemoryDetailed(
            type = MemoryType.IMPORTANT_CONTEXT,
            content = "API key AIzaSyTestKeyValue1234567890"
        )
        assertEquals(MemorySaveResult.SensitiveBlocked, blockedKey)

        val pausedRes = memoryService.addMemoryDetailed(
            type = MemoryType.STUDY_CONTEXT,
            content = "Exam next Monday",
            respectPausedState = true,
            memoryEnabled = false
        )
        assertEquals(MemorySaveResult.Paused, pausedRes)
        assertEquals(1, memoryService.memories.value.size)
    }

    @Test
    fun `memory extractor proposes optional consent and directly saves explicit yaad rakhna`() = runBlocking {
        val proposal = memoryService.analyzeTurnForMemory(
            userMessage = "Main Hinglish responses prefer karta hoon",
            memoryEnabled = true
        )
        assertNotNull(proposal)
        assertTrue(proposal!!.promptMessage.contains("Hinglish"))

        val direct = memoryService.analyzeTurnForMemory(
            userMessage = "Isse yaad rakhna: mera target Kotlin developer banna hai",
            memoryEnabled = true
        )
        assertNull(direct) // saved directly without asking consent
        assertTrue(memoryService.memories.value.any { it.content.contains("Kotlin developer") })
    }

    @Test
    fun `relevant memory manager prioritizes intent-matched memories over unrelated facts`() {
        val manager = MemoryManager()
        val all = listOf(
            com.example.types.MemoryItem(type = MemoryType.STUDY_CONTEXT, content = "Thermodynamics chapter 3 revision"),
            com.example.types.MemoryItem(type = MemoryType.CODING_CONTEXT, content = "Working on Kotlin Jetpack Compose app"),
            com.example.types.MemoryItem(type = MemoryType.USER_PREFERENCE, content = "User prefers concise Hinglish")
        )
        val codingRelevant = manager.retrieveRelevantMemories(all, "Kotlin coroutine bug fix", CommandIntent.CODING_HELP, limit = 2)
        assertTrue(codingRelevant.any { it.type == MemoryType.CODING_CONTEXT })
        assertFalse(codingRelevant.any { it.content.contains("Thermodynamics") })
    }

    @Test
    fun `smart suggestion engine adapts chips and enforces anti-spam cooldown`() {
        val engine = SmartSuggestionEngine()
        val codingChips = engine.generateContextualChips(
            listOf(Message(role = MessageRole.ASSISTANT, content = "```kotlin\nfun main() {}\n```"))
        )
        assertTrue(codingChips.any { it.label == "Explain code" })
        assertTrue(codingChips.any { it.label == "Debug this" })

        val studyChips = engine.generateContextualChips(
            listOf(Message(role = MessageRole.USER, content = "Kal mera physics exam hai revision kaise karu"))
        )
        assertTrue(studyChips.any { it.label == "Quiz me" })
        assertTrue(studyChips.any { it.label == "Make notes" })

        val nudge1 = engine.evaluateProactiveSuggestion("Kal mera exam hai", turnCount = 1)
        assertNotNull(nudge1)
        assertEquals(ProactiveActionType.CREATE_STUDY_ROUTINE, nudge1?.actionType)

        // Cooldown prevents spamming on immediate next turn
        val nudge2 = engine.evaluateProactiveSuggestion("Mujhe roz shaam ko padhna hota hai", turnCount = 2)
        assertNull(nudge2)
    }

    @Test
    fun `natural reminder command creates persistent reminder and custom commands execute cleanly`() = runBlocking {
        val remResult = commandRouter.routeAndExecute("Kal 7 baje mujhe maths padhne yaad dilana")
        assertTrue(remResult is CommandExecutionResult.ExecutedNatively)
        assertTrue(reminderService.reminders.value.any { it.title.contains("Maths", ignoreCase = true) })

        val studyCmd = commandRouter.routeAndExecute("Study time")
        assertTrue(studyCmd is CommandExecutionResult.ExecutedNatively)
        val studyExec = studyCmd as CommandExecutionResult.ExecutedNatively
        assertEquals("study_mode", studyExec.navigationRoute)
        assertNotNull(studyModeService.activeSession.value)
        assertTrue(studyModeService.activeSession.value!!.focusModeEnabled)
        assertEquals(60, studyModeService.activeSession.value!!.targetMinutes)

        routineService.createRoutine(
            name = "Morning Revision",
            triggerType = RoutineTriggerType.DAILY,
            timeLabel = "07:00 AM",
            repeatDays = "Daily",
            actionType = RoutineActionType.START_STUDY_MODE,
            actionPayload = "DSA"
        )
        val gnCmd = commandRouter.routeAndExecute("Good night Mikasa") as CommandExecutionResult.ExecutedNatively
        assertTrue(gnCmd.message.contains("Morning Revision"))
        assertTrue(gnCmd.message.contains("Maths", ignoreCase = true))
    }

    @Test
    fun `routine service executes in-app actions and stays honest for android-only background actions`() = runBlocking {
        val studyRoutine = routineService.createRoutine(
            name = "Evening Study",
            actionType = RoutineActionType.START_STUDY_MODE,
            actionPayload = "Physics"
        )
        assertTrue(routineService.executeRoutine(studyRoutine) is RoutineRunOutcome.OpenStudyMode)

        val bgRoutine = routineService.createRoutine(
            name = "Auto Spotify",
            actionType = RoutineActionType.PLAY_MEDIA,
            actionPayload = "Lo-fi"
        )
        val outcome = routineService.executeRoutine(bgRoutine)
        assertTrue(outcome is RoutineRunOutcome.AndroidAppVersionOnly)
        assertTrue((outcome as RoutineRunOutcome.AndroidAppVersionOnly).message.contains("Android app version"))
    }

    @Test
    fun `study mode and coding mode build tailored prompts and summaries cleanly`() {
        val session = studyModeService.startSession("Mathematics", "Integration", durationMinutes = 45, focusMode = true)
        studyModeService.toggleGoal(session.goals.first())
        studyModeService.updateSessionNotes("Practiced substitution rule")
        val summary = studyModeService.endSession()
        assertNotNull(summary)
        assertEquals("Mathematics", summary?.subject)
        assertTrue(summary!!.learnedSummary.contains("1/3 goals completed"))
        assertEquals(2, summary.pendingTopics.size)

        val beginnerPrompt = studyModeService.buildStudyPrompt(
            StudyToolType.EXPLAIN,
            "CS",
            "Recursion",
            StudyDifficulty.BEGINNER
        )
        assertTrue(beginnerPrompt.contains("Beginner"))

        val codingPrompt = codingModeService.buildCodingPrompt(
            codeOrQuestion = "fun add(a: Int, b: Int) = a - b",
            language = CodingLanguage.KOTLIN,
            action = CodingActionType.DEBUG
        )
        assertTrue(codingPrompt.contains("Kotlin"))
        assertTrue(codingPrompt.contains("Debug"))

        // Clean speech verification for Phase 4 replies
        val clean = VoiceTextCleaner.cleanForSpeech("**Kal ka Plan** ✅\n• Maths (07:00 AM)")
        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("✅"))
    }
}
