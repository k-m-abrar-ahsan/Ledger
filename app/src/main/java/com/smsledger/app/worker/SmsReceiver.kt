package com.smsledger.app.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.smsledger.app.data.db.AppDatabase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Catches new SMS. If one comes from a tracked bank, it schedules an inbox check a few seconds later
 * (giving the SMS app time to store the message). The message itself is never handed on or stored here,
 * so the live path and the inbox import always see identical data and can't double count.
 * Messages from other senders are ignored.
 */
@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {
    @Inject lateinit var db: AppDatabase
    @Inject lateinit var scheduler: ImportScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val senders = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            ?.mapNotNull { it?.originatingAddress?.trim() }
            ?.toSet()
            .orEmpty()
        if (senders.isEmpty()) return

        val pending = goAsync()
        scope.launch {
            try {
                val tracked = senders.any { db.bankDao().getBySender(it)?.isTracked == true }
                if (tracked) scheduler.enqueueSync(delaySeconds = INBOX_WRITE_DELAY_SECONDS)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        const val INBOX_WRITE_DELAY_SECONDS = 8L
    }
}
