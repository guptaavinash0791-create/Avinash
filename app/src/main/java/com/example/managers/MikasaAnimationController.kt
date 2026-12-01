package com.example.managers

import com.example.types.AssistantStatus
import com.example.types.WakeMicState

enum class MikasaAvatarAnimState {
    CALM_IDLE,
    PASSIVE_WAKE_LISTENING,
    AWAKE_TRIGGERED,
    COMMAND_LISTENING,
    THINKING,
    SPEAKING,
    CAMERA_ACTIVE,
    SUCCESS,
    ERROR
}

data class MikasaAvatarVisualSpec(
    val animState: MikasaAvatarAnimState,
    val shouldAnimatePulse: Boolean,
    val shouldAnimateHaloRotation: Boolean,
    val shouldFloatHero: Boolean,
    val showEyeSparkle: Boolean,
    val showWakeAura: Boolean,
    val targetScale: Float
)

/**
 * Pure-Kotlin animation state controller ensuring Mikasa rests calm on the Home screen
 * when idle and animates responsively on wake trigger, listening, thinking, speaking,
 * camera vision, success, and error states.
 */
class MikasaAnimationController {
    fun deriveAvatarAnimState(
        status: AssistantStatus,
        wakeMicState: WakeMicState = WakeMicState.IDLE,
        isCameraActive: Boolean = false,
        isSuccess: Boolean = false,
        hasError: Boolean = false
    ): MikasaAvatarAnimState {
        return when {
            hasError -> MikasaAvatarAnimState.ERROR
            wakeMicState == WakeMicState.WAKE_WORD_DETECTED -> MikasaAvatarAnimState.AWAKE_TRIGGERED
            status == AssistantStatus.LISTENING || wakeMicState == WakeMicState.COMMAND_LISTENING ->
                MikasaAvatarAnimState.COMMAND_LISTENING
            status == AssistantStatus.THINKING || wakeMicState == WakeMicState.PROCESSING ->
                MikasaAvatarAnimState.THINKING
            status == AssistantStatus.SPEAKING || wakeMicState == WakeMicState.SPEAKING ->
                MikasaAvatarAnimState.SPEAKING
            isSuccess -> MikasaAvatarAnimState.SUCCESS
            isCameraActive -> MikasaAvatarAnimState.CAMERA_ACTIVE
            wakeMicState == WakeMicState.WAKE_WORD_LISTENING ->
                MikasaAvatarAnimState.PASSIVE_WAKE_LISTENING
            else -> MikasaAvatarAnimState.CALM_IDLE
        }
    }

    fun computeVisualSpec(
        status: AssistantStatus,
        wakeMicState: WakeMicState = WakeMicState.IDLE,
        animationsEnabled: Boolean = true,
        isCameraActive: Boolean = false,
        isSuccess: Boolean = false,
        hasError: Boolean = false
    ): MikasaAvatarVisualSpec {
        val state = deriveAvatarAnimState(
            status = status,
            wakeMicState = wakeMicState,
            isCameraActive = isCameraActive,
            isSuccess = isSuccess,
            hasError = hasError
        )
        if (!animationsEnabled) {
            return MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = false,
                shouldAnimateHaloRotation = false,
                shouldFloatHero = false,
                showEyeSparkle = state == MikasaAvatarAnimState.AWAKE_TRIGGERED || state == MikasaAvatarAnimState.SUCCESS,
                showWakeAura = state != MikasaAvatarAnimState.CALM_IDLE,
                targetScale = 1f
            )
        }
        return when (state) {
            MikasaAvatarAnimState.CALM_IDLE -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = false,
                shouldAnimateHaloRotation = false,
                shouldFloatHero = false,
                showEyeSparkle = false,
                showWakeAura = false,
                targetScale = 1f
            )
            MikasaAvatarAnimState.PASSIVE_WAKE_LISTENING -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = false,
                shouldAnimateHaloRotation = false,
                shouldFloatHero = false,
                showEyeSparkle = false,
                showWakeAura = true,
                targetScale = 1f
            )
            MikasaAvatarAnimState.AWAKE_TRIGGERED -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = true,
                shouldAnimateHaloRotation = true,
                shouldFloatHero = false,
                showEyeSparkle = true,
                showWakeAura = true,
                targetScale = 1.08f
            )
            MikasaAvatarAnimState.COMMAND_LISTENING -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = true,
                shouldAnimateHaloRotation = true,
                shouldFloatHero = false,
                showEyeSparkle = true,
                showWakeAura = true,
                targetScale = 1.06f
            )
            MikasaAvatarAnimState.THINKING -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = true,
                shouldAnimateHaloRotation = true,
                shouldFloatHero = false,
                showEyeSparkle = false,
                showWakeAura = true,
                targetScale = 1.03f
            )
            MikasaAvatarAnimState.SPEAKING -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = true,
                shouldAnimateHaloRotation = true,
                shouldFloatHero = false,
                showEyeSparkle = false,
                showWakeAura = true,
                targetScale = 1.05f
            )
            MikasaAvatarAnimState.CAMERA_ACTIVE -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = true,
                shouldAnimateHaloRotation = true,
                shouldFloatHero = false,
                showEyeSparkle = true,
                showWakeAura = true,
                targetScale = 1.04f
            )
            MikasaAvatarAnimState.SUCCESS -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = true,
                shouldAnimateHaloRotation = false,
                shouldFloatHero = false,
                showEyeSparkle = true,
                showWakeAura = true,
                targetScale = 1.06f
            )
            MikasaAvatarAnimState.ERROR -> MikasaAvatarVisualSpec(
                animState = state,
                shouldAnimatePulse = false,
                shouldAnimateHaloRotation = false,
                shouldFloatHero = false,
                showEyeSparkle = false,
                showWakeAura = true,
                targetScale = 1f
            )
        }
    }
}
