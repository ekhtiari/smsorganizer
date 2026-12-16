package com.ekhtiari.smsorganizer.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ekhtiari.smsorganizer.SmsOrganizerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduledSmsReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SEND_SCHEDULED = "com.ekhtiari.smsorganizer.SEND_SCHEDULED"
        const val EXTRA_SCHEDULED_ID = "scheduled_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND_SCHEDULED) return
        val id = intent.getLongExtra(EXTRA_SCHEDULED_ID, -1L)
        if (id <= 0L) return
        val app = context.applicationContext as? SmsOrganizerApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val message = app.smsRepository.getScheduledMessage(id) ?: return@launch
                val ok = app.smsSender.sendText(
                    address = message.address,
                    body = message.body,
                    subscriptionId = message.subscriptionId,
                    threadId = message.threadId,
                )
                app.smsRepository.deleteScheduledMessage(id)
                if (!ok) {
                    app.notificationHelper.notifyScheduledFailed(message.address, message.body)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
