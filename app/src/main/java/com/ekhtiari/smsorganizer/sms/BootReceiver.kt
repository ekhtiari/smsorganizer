package com.ekhtiari.smsorganizer.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ekhtiari.smsorganizer.SmsOrganizerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Re-schedules pending scheduled SMS after reboot or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val app = context.applicationContext as? SmsOrganizerApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.smsRepository.getPendingScheduledMessages().forEach { message ->
                    ScheduledAlarmScheduler.schedule(context, message.id, message.sendAt)
                }
                app.smsRepository.getPendingReminders().forEach { reminder ->
                    ReminderAlarmScheduler.schedule(context, reminder.id, reminder.remindAt)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
