package com.ekhtiari.smsorganizer.sms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.ekhtiari.smsorganizer.R
import com.ekhtiari.smsorganizer.SmsOrganizerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_DELETE = "com.ekhtiari.smsorganizer.NOTIF_DELETE"
        const val ACTION_ARCHIVE = "com.ekhtiari.smsorganizer.NOTIF_ARCHIVE"
        const val ACTION_REPLY = "com.ekhtiari.smsorganizer.NOTIF_REPLY"
        const val ACTION_COPY_OTP = "com.ekhtiari.smsorganizer.NOTIF_COPY_OTP"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_MESSAGE_ID = "message_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_OTP = "otp"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, 0L)
        val messageId = intent.getLongExtra(EXTRA_MESSAGE_ID, 0L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        if (action == ACTION_COPY_OTP) {
            val otp = intent.getStringExtra(EXTRA_OTP).orEmpty()
            if (otp.isNotEmpty()) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                Toast.makeText(context, R.string.otp_copied, Toast.LENGTH_SHORT).show()
            }
            if (notificationId >= 0) {
                NotificationManagerCompat.from(context).cancel(notificationId)
            }
            return
        }

        val replyText = if (action == ACTION_REPLY) {
            RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(NotificationHelper.KEY_QUICK_REPLY)
                ?.toString()
                ?.trim()
                .orEmpty()
        } else {
            ""
        }

        val app = context.applicationContext as? SmsOrganizerApp ?: return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_REPLY -> {
                        if (replyText.isNotEmpty() && address.isNotBlank()) {
                            val resolvedThread = when {
                                threadId > 0L -> threadId
                                else -> app.smsRepository.resolveThreadId(address)
                            }
                            app.smsSender.sendText(
                                address = address,
                                body = replyText,
                                subscriptionId = null,
                                threadId = resolvedThread.takeIf { it > 0L },
                            )
                        }
                    }
                    ACTION_DELETE -> {
                        if (messageId > 0L) {
                            app.smsRepository.deleteMessageNow(messageId)
                        } else if (threadId > 0L) {
                            app.smsRepository.deleteThreadNow(threadId)
                        }
                    }
                    ACTION_ARCHIVE -> {
                        val resolved = when {
                            threadId > 0L -> threadId
                            else -> app.smsRepository.resolveThreadId(address, messageId.takeIf { it > 0L })
                        }
                        if (resolved > 0L) app.smsRepository.archiveThread(resolved)
                    }
                }
            } finally {
                if (notificationId >= 0) {
                    NotificationManagerCompat.from(context).cancel(notificationId)
                } else if (address.isNotBlank()) {
                    app.notificationHelper.dismiss(address)
                }
                pending.finish()
            }
        }
    }
}
