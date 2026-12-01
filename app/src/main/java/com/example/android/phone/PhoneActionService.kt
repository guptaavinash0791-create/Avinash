package com.example.android.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

sealed interface PhoneActionOutcome {
    data class Opened(val summary: String) : PhoneActionOutcome
    data class NeedsContactsPermission(val contactName: String) : PhoneActionOutcome
    data class Failed(val reason: String) : PhoneActionOutcome
}

/**
 * Handles Phone Dialer & Messaging Compose handoffs using official Android Intents.
 * Uses ACTION_DIAL (never silent CALL_PHONE) and optional ContactsContract lookup
 * strictly when READ_CONTACTS permission is already granted by the user.
 */
class PhoneActionService(
    private val context: Context
) {
    fun openDialer(phoneNumber: String? = null): PhoneActionOutcome {
        val cleanNumber = phoneNumber?.trim().orEmpty()
        val uri = if (cleanNumber.isNotEmpty()) {
            Uri.parse("tel:${Uri.encode(cleanNumber)}")
        } else {
            Uri.parse("tel:")
        }
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            if (cleanNumber.isNotEmpty()) {
                PhoneActionOutcome.Opened("$cleanNumber dialer me ready kar diya hai.")
            } else {
                PhoneActionOutcome.Opened("Phone dialer open kar diya hai.")
            }
        }.getOrElse {
            PhoneActionOutcome.Failed("Phone dialer open nahi ho paya.")
        }
    }

    fun prepareCallToTarget(target: String?): PhoneActionOutcome {
        val cleanTarget = target?.trim().orEmpty()
        if (cleanTarget.isEmpty()) {
            return openDialer(null)
        }

        val digitsOnly = cleanTarget.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 3 && cleanTarget.all { it.isDigit() || it == '+' || it == '-' || it == ' ' }) {
            return openDialer(digitsOnly)
        }

        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasContactsPerm) {
            return PhoneActionOutcome.NeedsContactsPermission(cleanTarget)
        }

        val resolvedNumber = lookupPhoneNumberByName(cleanTarget)
        return if (!resolvedNumber.isNullOrBlank()) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(resolvedNumber)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(intent)
                PhoneActionOutcome.Opened("$cleanTarget ($resolvedNumber) ke liye dialer open kar diya hai.")
            }.getOrElse {
                PhoneActionOutcome.Failed("Dialer open nahi ho paya.")
            }
        } else {
            PhoneActionOutcome.Failed("$cleanTarget ka number contacts me nahi mila.")
        }
    }

    fun openMessagingApp(recipient: String? = null, messageText: String? = null): PhoneActionOutcome {
        if (!recipient.isNullOrBlank() || !messageText.isNullOrBlank()) {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
                if (!messageText.isNullOrBlank()) {
                    putExtra("sms_body", messageText.trim())
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val sent = runCatching {
                context.startActivity(smsIntent)
                true
            }.getOrDefault(false)
            if (sent) {
                return PhoneActionOutcome.Opened("Messages compose screen open kar diya hai.")
            }
        }

        val appIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MESSAGING)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(appIntent)
            PhoneActionOutcome.Opened("Messages app open kar diya hai.")
        }.getOrElse {
            PhoneActionOutcome.Failed("Messages app is device par open nahi ho paya.")
        }
    }

    private fun lookupPhoneNumberByName(nameQuery: String): String? {
        return runCatching {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$nameQuery%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (numberIdx >= 0) cursor.getString(numberIdx)?.trim() else null
                } else null
            }
        }.getOrNull()
    }
}
