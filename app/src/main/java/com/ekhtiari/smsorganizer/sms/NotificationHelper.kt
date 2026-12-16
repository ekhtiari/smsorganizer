package com.ekhtiari.smsorganizer.sms

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.ekhtiari.smsorganizer.MainActivity
import com.ekhtiari.smsorganizer.R
import com.ekhtiari.smsorganizer.domain.MessageCategory
import com.ekhtiari.smsorganizer.util.ContactHelper

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_MESSAGES = "messages"
        const val CHANNEL_OTP = "otp"
        const val KEY_QUICK_REPLY = "quick_reply"
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_OTP,
                context.getString(R.string.notification_channel_otp),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "One-time verification codes"
            },
        )
    }

    fun notificationIdFor(address: String): Int = address.hashCode() and 0x7FFFFFFF

    fun dismiss(address: String) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(address))
    }

    fun notifyIncoming(
        address: String,
        body: String,
        category: MessageCategory,
        otpCode: String?,
        threadId: Long,
        messageId: Long = 0L,
    ) {
        ensureChannels()
        val title = ContactHelper.resolveDisplayName(context, address) ?: address
        val channel = if (category == MessageCategory.OTP) CHANNEL_OTP else CHANNEL_MESSAGES
        val content = if (otpCode != null) "Code: $otpCode — $body" else body
        val notifId = notificationIdFor(address)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            putExtra(MainActivity.EXTRA_ADDRESS, address)
        }
        val pending = PendingIntent.getActivity(
            context,
            (address + threadId).hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val me = Person.Builder().setName(context.getString(R.string.app_name)).build()
        val sender = Person.Builder().setName(title).build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(title)
            .addMessage(content, System.currentTimeMillis(), sender)

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(style)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setColor(context.getColor(R.color.notification_color))
            .setPriority(
                if (category == MessageCategory.OTP) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )

        // Direct reply inline (Android 7+; promoted on Android 10+)
        val replyInput = RemoteInput.Builder(KEY_QUICK_REPLY)
            .setLabel(context.getString(R.string.reply))
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_REPLY
            putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
        }
        var replyFlags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            replyFlags = replyFlags or PendingIntent.FLAG_MUTABLE
        }
        val replyPending = PendingIntent.getBroadcast(
            context,
            notifId + 3,
            replyIntent,
            replyFlags,
        )
        val replyAction = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.reply),
            replyPending,
        )
            .addRemoteInput(replyInput)
            .setAllowGeneratedReplies(true)
            .build()
        builder.addAction(replyAction)

        if (otpCode != null) {
            val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_COPY_OTP
                putExtra(NotificationActionReceiver.EXTRA_OTP, otpCode)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
            }
            val copyPending = PendingIntent.getBroadcast(
                context,
                notifId + 4,
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, context.getString(R.string.copy_otp), copyPending)
        }

        builder.addAction(
            0,
            context.getString(R.string.archive),
            actionPending(
                action = NotificationActionReceiver.ACTION_ARCHIVE,
                requestCode = notifId + 1,
                address = address,
                threadId = threadId,
                messageId = messageId,
                notificationId = notifId,
            ),
        )
        builder.addAction(
            0,
            context.getString(R.string.delete),
            actionPending(
                action = NotificationActionReceiver.ACTION_DELETE,
                requestCode = notifId + 2,
                address = address,
                threadId = threadId,
                messageId = messageId,
                notificationId = notifId,
            ),
        )

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    fun notifyReminder(
        reminderId: Long,
        threadId: Long?,
        address: String,
        text: String,
    ) {
        ensureChannels()
        val senderTitle = if (address.isNotBlank()) {
            ContactHelper.resolveDisplayName(context, address) ?: address
        } else {
            context.getString(R.string.app_name)
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (threadId != null && threadId > 0L) {
                putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            }
            if (address.isNotBlank()) {
                putExtra(MainActivity.EXTRA_ADDRESS, address)
            }
        }
        val pending = PendingIntent.getActivity(
            context,
            ("reminder-open-$reminderId").hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_title) + " · " + senderTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setColor(context.getColor(R.color.notification_color))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        val notifId = ("reminder-notify-$reminderId").hashCode() and 0x7FFFFFFF
        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun notifyScheduledFailed(address: String, body: String) {
        ensureChannels()
        val title = ContactHelper.resolveDisplayName(context, address) ?: address
        val notifId = ("scheduled-failed-$address").hashCode() and 0x7FFFFFFF
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.scheduled_failed_title))
            .setContentText("$title: $body")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title: $body"))
            .setAutoCancel(true)
            .setColor(context.getColor(R.color.notification_color))
        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun actionPending(
        action: String,
        requestCode: Int,
        address: String,
        threadId: Long,
        messageId: Long,
        notificationId: Int,
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
