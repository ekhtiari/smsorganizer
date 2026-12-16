package com.ekhtiari.smsorganizer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageMetaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: MessageMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(metas: List<MessageMetaEntity>)

    @Query("SELECT * FROM message_meta WHERE messageId = :messageId")
    suspend fun get(messageId: Long): MessageMetaEntity?

    @Query("SELECT * FROM message_meta")
    fun observeAll(): Flow<List<MessageMetaEntity>>

    @Query("SELECT * FROM message_meta WHERE category = :category")
    suspend fun getByCategory(category: String): List<MessageMetaEntity>

    @Query("DELETE FROM message_meta WHERE messageId = :messageId")
    suspend fun delete(messageId: Long)

    @Query("DELETE FROM message_meta WHERE messageId IN (:messageIds)")
    suspend fun deleteAll(messageIds: List<Long>)
}

@Dao
interface ThreadMetaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: ThreadMetaEntity)

    @Query("SELECT * FROM thread_meta WHERE threadId = :threadId")
    suspend fun get(threadId: Long): ThreadMetaEntity?

    @Query("SELECT * FROM thread_meta")
    fun observeAll(): Flow<List<ThreadMetaEntity>>

    @Query("SELECT * FROM thread_meta WHERE blocked = 1")
    suspend fun getBlocked(): List<ThreadMetaEntity>

    @Query("SELECT threadId FROM thread_meta WHERE archived = 1")
    fun observeArchivedThreadIds(): Flow<List<Long>>

    @Query("DELETE FROM thread_meta WHERE threadId = :threadId")
    suspend fun delete(threadId: Long)
}

@Dao
interface ScheduledMessageDao {
    @Insert
    suspend fun insert(message: ScheduledMessageEntity): Long

    @Query("SELECT * FROM scheduled_messages ORDER BY sendAt ASC")
    fun observeAll(): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages ORDER BY sendAt ASC")
    suspend fun getAll(): List<ScheduledMessageEntity>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id")
    suspend fun get(id: Long): ScheduledMessageEntity?

    @Query("SELECT * FROM scheduled_messages WHERE sendAt <= :now ORDER BY sendAt ASC")
    suspend fun getDue(now: Long): List<ScheduledMessageEntity>

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ReminderDao {
    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Query("SELECT * FROM reminders ORDER BY remindAt ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY remindAt ASC")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun get(id: Long): ReminderEntity?

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: Long)
}
