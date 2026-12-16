package com.ekhtiari.smsorganizer.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ekhtiari.smsorganizer.SmsOrganizerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SHOW_REMINDER = "com.ekhtiari.smsorganizer.SHOW_REMINDER"
        const val EXTRA_REMINDER_ID = "reminder_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SHOW_REMINDER) return
        val id = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (id <= 0L) return
        val app = context.applicationContext as? SmsOrganizerApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminder = app.smsRepository.getReminder(id) ?: return@launch
                app.notificationHelper.notifyReminder(
                    reminderId = reminder.id,
                    threadId = reminder.threadId,
                    address = reminder.address,
                    text = reminder.text,
                )
                app.smsRepository.deleteReminder(id)
            } finally {
                pending.finish()
            }
        }
    }
}
