package com.voipit.smsgateway

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Fires on every incoming SMS. Groups multi-part messages by sender (a long
 * SMS arrives as several PDUs in one broadcast) and hands each complete
 * message off to RelayService, which forwards it to the server.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!Config.isConfigured(context)) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val from = messages[0].originatingAddress ?: return
        val body = messages.joinToString(separator = "") { it.messageBody ?: "" }

        val serviceIntent = Intent(context, RelayService::class.java).apply {
            action = RelayService.ACTION_FORWARD
            putExtra(RelayService.EXTRA_FROM, from)
            putExtra(RelayService.EXTRA_BODY, body)
        }
        context.startForegroundService(serviceIntent)
    }
}
