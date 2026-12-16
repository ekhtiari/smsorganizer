package com.ekhtiari.smsorganizer.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "message_meta")
data class MessageMetaEntity(
    @PrimaryKey val messageId: Long,
    val category: String,
    val otpCode: String? = null,
    val classifiedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "thread_meta")
data class ThreadMetaEntity(
    @PrimaryKey val threadId: Long,
    val pinnedCategory: String? = null,
    val blocked: Boolean = false,
    val archived: Boolean = false,
)

@Entity(tableName = "scheduled_messages")
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val address: String,
    val body: String,
    val sendAt: Long,
    val subscriptionId: Int? = null,
    val threadId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val threadId: Long? = null,
    val address: String = "",
    val text: String,
    val remindAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
)
