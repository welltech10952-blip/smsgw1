package com.voipit.smsgateway

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.SmsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the relay alive in the background: polls the server's outbox for
 * messages queued for this phone's DID and sends each one over its own SIM,
 * then acks it back. Also handles the immediate forward of an inbound SMS
 * the receiver just picked up, with an extra poll right after (the common
 * case: an inbound message usually produces new outbox items right away).
 */
class RelayService : Service() {

    companion object {
        const val ACTION_FORWARD = "com.voipit.smsgateway.FORWARD"
        const val EXTRA_FROM = "from"
        const val EXTRA_BODY = "body"
        private const val CHANNEL_ID = "relay_status"
        private const val NOTIFICATION_ID = 1
        private const val POLL_INTERVAL_MS = 8_000L

        // Gap between consecutive SMS sends from this phone's own SIM. Firing
        // several messages back-to-back (e.g. relaying to a whole group) looks
        // like spam/bulk behavior to carriers and Android's own SMS heuristics,
        // so this paces them out instead of sending as fast as the loop allows.
        private const val SEND_SPACING_MS = 1_500L
    }

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var pollLoopStarted = false

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Config.isConfigured(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_FORWARD) {
            val from = intent.getStringExtra(EXTRA_FROM)
            val body = intent.getStringExtra(EXTRA_BODY)
            if (from != null && body != null) {
                scope.launch {
                    api().sendInbound(from, body)
                    pollOnce()
                }
            }
        }

        if (!pollLoopStarted) {
            pollLoopStarted = true
            scope.launch {
                while (true) {
                    pollOnce()
                    delay(POLL_INTERVAL_MS)
                }
            }
        }

        return START_STICKY
    }

    private fun api(): RelayApi = RelayApi(Config.getServerUrl(this), Config.getToken(this))

    private suspend fun pollOnce() {
        val relay = api()
        val pending = relay.fetchOutbox()
        pending.forEachIndexed { index, item ->
            if (index > 0) delay(SEND_SPACING_MS)
            val (success, error) = sendSms(item.to, item.body)
            relay.ack(item.id, success, error)
        }
    }

    private fun sendSms(to: String, body: String): Pair<Boolean, String?> {
        return try {
            val smsManager = SmsManager.getDefault()
            val parts = smsManager.divideMessage(body)
            smsManager.sendMultipartTextMessage(to, null, parts, null, null)
            true to null
        } catch (e: Exception) {
            false to (e.message ?: "send failed")
        }
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "SMS Relay status", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SMS Relay active")
            .setContentText("Forwarding group messages")
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
