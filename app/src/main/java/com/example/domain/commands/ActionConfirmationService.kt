package com.example.domain.commands

import com.example.types.CommandIntent
import com.example.types.ParsedCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class PendingActionConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val parsedCommand: ParsedCommand,
    val title: String,
    val promptMessage: String,
    val confirmLabel: String = "Confirm",
    val cancelLabel: String = "Cancel"
)

/**
 * Smart confirmation layer ensuring sensitive actions (calling contacts, sending messages,
 * screen tap/type, and any financial/security-sensitive interactions) always get explicit user confirmation.
 */
class ActionConfirmationService {
    private val _pendingConfirmation = MutableStateFlow<PendingActionConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingActionConfirmation?> = _pendingConfirmation.asStateFlow()

    fun isFinancialOrSecuritySensitive(command: ParsedCommand): Boolean {
        val combined = listOfNotNull(
            command.rawInput,
            command.targetEntity,
            command.messageBody
        ).joinToString(" ").lowercase()

        return sensitiveKeywords.any { combined.contains(it) }
    }

    fun requiresConfirmation(command: ParsedCommand): Boolean {
        return command.intent.requiresConfirmation || isFinancialOrSecuritySensitive(command)
    }

    fun requestConfirmation(command: ParsedCommand): PendingActionConfirmation {
        val recipient = command.targetEntity?.trim().orEmpty()
        val body = command.messageBody?.trim().orEmpty()
        val isHighRisk = isFinancialOrSecuritySensitive(command)

        val (title, prompt) = when {
            isHighRisk -> {
                "Security Confirmation Required" to
                    "This action may involve sensitive, financial, or destructive changes (\"${command.rawInput}\"). Please confirm explicitly before continuing."
            }
            command.intent == CommandIntent.PHONE_CALL -> {
                val target = if (recipient.isNotBlank()) recipient else "number"
                "Call Confirmation" to "$target ko call karne ja rahi hoon. Confirm?"
            }
            command.intent == CommandIntent.SEND_WHATSAPP_MESSAGE || command.intent == CommandIntent.SEND_MESSAGE -> {
                val target = if (recipient.isNotBlank()) recipient else "receiver"
                val preview = if (body.isNotBlank()) "\n\"$body\"" else ""
                "Message Confirmation" to "$target ke liye message ready hai. Send karne se pehle confirm kar do.$preview"
            }
            command.intent == CommandIntent.SCREEN_TAP -> {
                val target = recipient.ifBlank { "element" }
                "Screen Tap Confirmation" to "Screen par \"$target\" tap karu?"
            }
            command.intent == CommandIntent.LONG_PRESS -> {
                val target = recipient.ifBlank { "element" }
                "Long Press Confirmation" to "Screen par \"$target\" ko long press karu?"
            }
            command.intent == CommandIntent.TYPE_TEXT -> {
                "Text Input Confirmation" to "Focused field me \"$body\" type karu?"
            }
            else -> {
                "Action Confirmation" to "Kya aap confirm karte ho ki main \"${command.intent.displayLabel}\" execute karu?"
            }
        }

        val pending = PendingActionConfirmation(
            parsedCommand = command,
            title = title,
            promptMessage = prompt
        )
        _pendingConfirmation.value = pending
        return pending
    }

    fun consumePending(): ParsedCommand? {
        val cmd = _pendingConfirmation.value?.parsedCommand
        _pendingConfirmation.value = null
        return cmd
    }

    fun cancelPending() {
        _pendingConfirmation.value = null
    }

    private companion object {
        val sensitiveKeywords = listOf(
            "pay", "payment", "upi", "bank", "transfer", "send money",
            "purchase", "buy now", "checkout", "place order", "confirm order",
            "uninstall", "factory reset", "delete account", "erase", "password",
            "passcode", "pin", "otp", "security settings", "pin code"
        )
    }
}
