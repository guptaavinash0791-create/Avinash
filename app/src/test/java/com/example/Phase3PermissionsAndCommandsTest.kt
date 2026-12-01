package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.android.apps.AppLauncherService
import com.example.android.apps.YouTubeService
import com.example.android.location.LocationService
import com.example.android.media.MediaControlService
import com.example.android.notifications.NotificationAccessManager
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.AndroidPermissionState
import com.example.android.permissions.PermissionDomain
import com.example.domain.commands.ActionConfirmationService
import com.example.domain.commands.CommandExecutor
import com.example.services.CommandRouter
import com.example.types.CommandActionStatus
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class Phase3PermissionsAndCommandsTest {

    private lateinit var context: Context
    private lateinit var permissionManager: AndroidPermissionManager
    private lateinit var confirmationService: ActionConfirmationService
    private lateinit var commandRouter: CommandRouter

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        permissionManager = AndroidPermissionManager(context)
        val appLauncher = AppLauncherService(context)
        val youtube = YouTubeService(context, appLauncher)
        val media = MediaControlService(context)
        val location = LocationService(context, permissionManager)
        val notif = NotificationAccessManager(permissionManager)
        confirmationService = ActionConfirmationService()
        val executor = CommandExecutor(
            permissionManager = permissionManager,
            appLauncherService = appLauncher,
            youTubeService = youtube,
            mediaControlService = media,
            locationService = location,
            notificationAccessManager = notif,
            confirmationService = confirmationService
        )
        commandRouter = CommandRouter(commandExecutor = executor)
    }

    @Test
    fun `permission overview includes all required domains with authentic default states`() {
        val overview = permissionManager.getAllPermissionsOverview()
        assertEquals(11, overview.size)

        val byDomain = overview.associateBy { it.domain }
        assertEquals(AndroidPermissionState.DENIED, byDomain[PermissionDomain.MICROPHONE]?.state)
        assertNotNull(byDomain[PermissionDomain.CAMERA])
        assertEquals(AndroidPermissionState.SETUP_REQUIRED, byDomain[PermissionDomain.ACCESSIBILITY]?.state)
        assertEquals(AndroidPermissionState.SETUP_REQUIRED, byDomain[PermissionDomain.NOTIFICATIONS]?.state)
        assertEquals(AndroidPermissionState.DENIED, byDomain[PermissionDomain.LOCATION]?.state)
        assertEquals(AndroidPermissionState.GRANTED, byDomain[PermissionDomain.MEDIA]?.state)
        assertEquals(AndroidPermissionState.DENIED, byDomain[PermissionDomain.CONTACTS]?.state)
        assertEquals(AndroidPermissionState.DENIED, byDomain[PermissionDomain.CALENDAR]?.state)
        assertEquals(AndroidPermissionState.RESTRICTED, byDomain[PermissionDomain.PHONE]?.state)
        assertNotNull(byDomain[PermissionDomain.CAMERA_FLASHLIGHT])
        assertNotNull(byDomain[PermissionDomain.WRITE_SETTINGS])

        val writeDeniedManager = AndroidPermissionManager(context, canWriteSettingsProvider = { false })
        assertEquals(
            AndroidPermissionState.SETUP_REQUIRED,
            writeDeniedManager.getPermissionStatus(PermissionDomain.WRITE_SETTINGS)
        )
    }

    @Test
    fun `sensitive whatsapp command triggers confirmation before execution`() = runBlocking {
        val result = commandRouter.routeAndExecute("WhatsApp par Rahul ko message bhejo")
        assertTrue(result is CommandExecutionResult.ConfirmationRequired)
        val confirm = result as CommandExecutionResult.ConfirmationRequired
        assertEquals(CommandActionStatus.NEEDS_CONFIRMATION, confirm.actionStatus)
        assertEquals(CommandIntent.SEND_WHATSAPP_MESSAGE, confirm.parsedCommand.intent)
        assertNotNull(confirmationService.pendingConfirmation.value)

        confirmationService.cancelPending()
        assertNull(confirmationService.pendingConfirmation.value)
    }

    @Test
    fun `location notification and accessibility commands require permission when not granted`() = runBlocking {
        val locResult = commandRouter.routeAndExecute("Meri location batao")
        assertTrue(locResult is CommandExecutionResult.PermissionRequired)
        assertEquals(PermissionDomain.LOCATION.name, (locResult as CommandExecutionResult.PermissionRequired).permissionDomainName)

        val notifResult = commandRouter.routeAndExecute("Read notifications")
        assertTrue(notifResult is CommandExecutionResult.PermissionRequired)
        assertEquals(PermissionDomain.NOTIFICATIONS.name, (notifResult as CommandExecutionResult.PermissionRequired).permissionDomainName)

        val backResult = commandRouter.routeAndExecute("Go back")
        assertTrue(backResult is CommandExecutionResult.PermissionRequired)
        assertEquals(PermissionDomain.ACCESSIBILITY.name, (backResult as CommandExecutionResult.PermissionRequired).permissionDomainName)
    }

    @Test
    fun `media controls execute natively without fake state`() = runBlocking {
        val play = commandRouter.routeAndExecute("Play music")
        assertTrue(play is CommandExecutionResult.ExecutedNatively)
        assertEquals(CommandIntent.MEDIA_PLAY, (play as CommandExecutionResult.ExecutedNatively).intent)

        val next = commandRouter.routeAndExecute("Next song")
        assertTrue(next is CommandExecutionResult.ExecutedNatively)
        assertEquals(CommandIntent.MEDIA_NEXT, (next as CommandExecutionResult.ExecutedNatively).intent)
    }

    @Test
    fun `unsupported force close command returns honest unavailable fallback`() = runBlocking {
        val close = commandRouter.routeAndExecute("Close YouTube")
        assertTrue(close is CommandExecutionResult.UnsupportedInPhase1)
        assertEquals("Ye command abhi available nahi hai.", (close as CommandExecutionResult.UnsupportedInPhase1).message)
    }
}
