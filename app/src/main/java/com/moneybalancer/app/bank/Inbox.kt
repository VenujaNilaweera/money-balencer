package com.moneybalancer.app.bank

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.model.BankMessage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val MESSAGE_PERMISSIONS = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)

private fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

/** The phone's stored text messages, of which only those from the bank are looked at. */
class Inbox(private val context: Context) {
    val isAllowed get() = MESSAGE_PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    suspend fun paymentsSince(millis: Long): List<BankMessage> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} > ? AND ${Telephony.Sms.ADDRESS} LIKE '%hnb%'", arrayOf("$millis"),
                "${Telephony.Sms.DATE} ASC",
            )?.use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        if (isFromBank(rows.getString(0))) readBankMessage(rows.getString(1).orEmpty(), dayOf(rows.getLong(2)))?.let(::add)
                    }
                }
            }.orEmpty()
        } catch (e: Exception) {
            Log.w("Inbox", "The messages couldn't be read", e)
            emptyList()
        }
    }
}

/** Hears a new message as it arrives, so the question comes right after paying. */
class MessageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MoneyApp
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION || !app.settings.messagesOn) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        if (parts.isEmpty() || !isFromBank(parts[0].originatingAddress)) return
        // A long message arrives in parts.
        val message = readBankMessage(parts.joinToString("") { it.messageBody.orEmpty() }, dayOf(parts[0].timestampMillis)) ?: return
        val pending = goAsync()
        app.writeScope.launch {
            try {
                app.bookkeeper.take(listOf(message))
            } finally {
                pending.finish()
            }
        }
    }
}
