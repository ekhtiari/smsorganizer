package com.ekhtiari.smsorganizer.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import com.ekhtiari.smsorganizer.data.local.AppDatabase
import com.ekhtiari.smsorganizer.data.local.MessageMetaEntity
import com.ekhtiari.smsorganizer.data.local.ReminderEntity
import com.ekhtiari.smsorganizer.data.local.ScheduledMessageEntity
import com.ekhtiari.smsorganizer.data.local.ThreadMetaEntity
import com.ekhtiari.smsorganizer.domain.Conversation
import com.ekhtiari.smsorganizer.domain.MessageCategory
import com.ekhtiari.smsorganizer.domain.MessageClassifier
import com.ekhtiari.smsorganizer.domain.SmsMessage
import com.ekhtiari.smsorganizer.sms.ReminderAlarmScheduler
import com.ekhtiari.smsorganizer.sms.ScheduledAlarmScheduler
import com.ekhtiari.smsorganizer.util.ContactHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SmsRepository(private val context: Context) {

    private val db = AppDatabase.get(context)
    private val metaDao = db.messageMetaDao()
    private val threadMetaDao = db.threadMetaDao()
    private val scheduledDao = db.scheduledMessageDao()
    private val reminderDao = db.reminderDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Active inbox conversations (not archived, not blocked). */
    fun observeConversations(category: MessageCategory?): Flow<List<Conversation>> =
        observeThreadsFiltered(category) { meta -> meta == null || (!meta.archived && !meta.blocked) }

    fun observeArchivedConversations(): Flow<List<Conversation>> =
        observeThreadsFiltered(null) { meta -> meta != null && meta.archived && !meta.blocked }

    fun observeSpamConversations(): Flow<List<Conversation>> =
        observeThreadsFiltered(null) { meta -> meta != null && meta.blocked }

    private fun observeThreadsFiltered(
        category: MessageCategory?,
        predicate: (ThreadMetaEntity?) -> Boolean,
    ): Flow<List<Conversation>> {
        val smsFlow = observeSmsChanges()
        val metaFlow = metaDao.observeAll()
        val threadFlow = threadMetaDao.observeAll()
        return combine(smsFlow, metaFlow, threadFlow) { _, metas, threads ->
            val metaMap = metas.associateBy { it.messageId }
            val threadMap = threads.associateBy { it.threadId }
            loadConversations(category, metaMap, threadMap, predicate)
        }.flowOn(Dispatchers.IO)
    }

    fun observeThread(threadId: Long): Flow<List<SmsMessage>> {
        val smsFlow = observeSmsChanges()
        val metaFlow = metaDao.observeAll()
        return combine(smsFlow, metaFlow) { _, metas ->
            val metaMap = metas.associateBy { it.messageId }
            loadThreadMessages(threadId, metaMap)
        }.flowOn(Dispatchers.IO)
    }

    /**
     * Full-text search over every message body and address plus contact names.
     * Returns active conversations with at least one matching message.
     */
    fun search(query: String): Flow<List<Conversation>> {
        val smsFlow = observeSmsChanges()
        val metaFlow = metaDao.observeAll()
        val threadFlow = threadMetaDao.observeAll()
        return combine(smsFlow, metaFlow, threadFlow) { _, metas, threads ->
            val q = query.trim()
            if (q.isEmpty()) return@combine emptyList()
            val matchingThreadIds = findThreadIdsMatching(q)
            val metaMap = metas.associateBy { it.messageId }
            val threadMap = threads.associateBy { it.threadId }
            val lower = q.lowercase()
            loadConversations(
                categoryFilter = null,
                metaMap = metaMap,
                threadMap = threadMap,
                predicate = { meta -> meta == null || (!meta.archived && !meta.blocked) },
            ).filter { conversation ->
                conversation.threadId in matchingThreadIds ||
                    conversation.displayName.lowercase().contains(lower) ||
                    conversation.address.lowercase().contains(lower) ||
                    conversation.snippet.lowercase().contains(lower)
            }
        }.flowOn(Dispatchers.IO)
    }

    private fun findThreadIdsMatching(query: String): Set<Long> {
        val ids = hashSetOf<Long>()
        val like = "%$query%"
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.BODY} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?",
                arrayOf(like, like),
                null,
            )?.use { cursor ->
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                while (cursor.moveToNext()) ids += cursor.getLong(threadIdx)
            }
        } catch (_: Exception) {
        }
        return ids
    }

    suspend fun saveClassification(
        messageId: Long,
        category: MessageCategory,
        otpCode: String?,
    ) {
        metaDao.upsert(
            MessageMetaEntity(
                messageId = messageId,
                category = category.name,
                otpCode = otpCode,
            ),
        )
    }

    suspend fun classifyMissingMessages(limit: Int = 500) = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
        )
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC LIMIT $limit",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val batch = mutableListOf<MessageMetaEntity>()
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                if (metaDao.get(id) != null) continue
                val address = cursor.getString(addrIdx).orEmpty()
                val body = cursor.getString(bodyIdx).orEmpty()
                val result = MessageClassifier.classify(body, address)
                batch += MessageMetaEntity(
                    messageId = id,
                    category = result.category.name,
                    otpCode = result.otpCode,
                )
            }
            if (batch.isNotEmpty()) metaDao.upsertAll(batch)
        }
    }

    fun markThreadRead(threadId: Long) = setThreadRead(threadId, true)

    fun setThreadRead(threadId: Long, read: Boolean) {
        if (threadId <= 0L) return
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, if (read) 1 else 0)
            put(Telephony.Sms.SEEN, if (read) 1 else 0)
        }
        try {
            if (read) {
                context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0",
                    arrayOf(threadId.toString()),
                )
            } else {
                // Only incoming messages should become unread.
                context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}=?",
                    arrayOf(threadId.toString(), Telephony.Sms.MESSAGE_TYPE_INBOX.toString()),
                )
            }
        } catch (_: Exception) {
        }
    }

    fun markAllRead() {
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        try {
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms.READ}=0",
                null,
            )
        } catch (_: Exception) {
        }
    }

    fun deleteMessage(messageId: Long) {
        scope.launch { deleteMessageNow(messageId) }
    }

    suspend fun deleteMessageNow(messageId: Long) = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms._ID}=?",
                arrayOf(messageId.toString()),
            )
            metaDao.delete(messageId)
        } catch (_: Exception) {
        }
    }

    fun deleteThread(threadId: Long) {
        scope.launch { deleteThreadNow(threadId) }
    }

    suspend fun deleteThreadNow(threadId: Long) = withContext(Dispatchers.IO) {
        try {
            val ids = mutableListOf<Long>()
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "${Telephony.Sms.THREAD_ID}=?",
                arrayOf(threadId.toString()),
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                while (cursor.moveToNext()) ids += cursor.getLong(idIdx)
            }
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.THREAD_ID}=?",
                arrayOf(threadId.toString()),
            )
            if (ids.isNotEmpty()) metaDao.deleteAll(ids)
            threadMetaDao.delete(threadId)
        } catch (_: Exception) {
        }
    }

    suspend fun archiveThread(threadId: Long) = withContext(Dispatchers.IO) {
        if (threadId <= 0L) return@withContext
        val existing = threadMetaDao.get(threadId)
        threadMetaDao.upsert(
            (existing ?: ThreadMetaEntity(threadId = threadId)).copy(archived = true),
        )
    }

    suspend fun unarchiveThread(threadId: Long) = withContext(Dispatchers.IO) {
        if (threadId <= 0L) return@withContext
        val existing = threadMetaDao.get(threadId) ?: return@withContext
        threadMetaDao.upsert(existing.copy(archived = false))
    }

    suspend fun setThreadBlocked(threadId: Long, blocked: Boolean) = withContext(Dispatchers.IO) {
        if (threadId <= 0L) return@withContext
        val existing = threadMetaDao.get(threadId) ?: ThreadMetaEntity(threadId = threadId)
        threadMetaDao.upsert(
            existing.copy(
                blocked = blocked,
                archived = if (blocked) false else existing.archived,
            ),
        )
        if (blocked) markThreadRead(threadId)
    }

    suspend fun isThreadBlocked(threadId: Long): Boolean = withContext(Dispatchers.IO) {
        if (threadId <= 0L) return@withContext false
        threadMetaDao.get(threadId)?.blocked == true
    }

    suspend fun isSenderBlocked(threadId: Long, address: String): Boolean =
        withContext(Dispatchers.IO) {
            if (threadId > 0L && threadMetaDao.get(threadId)?.blocked == true) return@withContext true
            if (address.isBlank()) return@withContext false
            val resolved = resolveThreadId(address)
            resolved > 0L && threadMetaDao.get(resolved)?.blocked == true
        }

    /**
     * Deletes OTP-classified messages older than [maxAgeMillis].
     * Returns the number of removed messages.
     */
    suspend fun deleteOldOtps(maxAgeMillis: Long = DEFAULT_OTP_MAX_AGE_MS): Int =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - maxAgeMillis
            val otpIds = metaDao.getByCategory(MessageCategory.OTP.name)
                .map { it.messageId }
                .toHashSet()
            if (otpIds.isEmpty()) return@withContext 0

            val idsToDelete = mutableListOf<Long>()
            try {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE),
                    "${Telephony.Sms.DATE} < ?",
                    arrayOf(cutoff.toString()),
                    null,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                    val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        if (id in otpIds && cursor.getLong(dateIdx) < cutoff) {
                            idsToDelete += id
                        }
                    }
                }
            } catch (_: Exception) {
                return@withContext 0
            }

            idsToDelete.chunked(500).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                try {
                    context.contentResolver.delete(
                        Telephony.Sms.CONTENT_URI,
                        "${Telephony.Sms._ID} IN ($placeholders)",
                        chunk.map { it.toString() }.toTypedArray(),
                    )
                } catch (_: Exception) {
                }
                metaDao.deleteAll(chunk)
            }
            idsToDelete.size
        }

    fun observeScheduledMessages(): Flow<List<ScheduledMessageEntity>> =
        scheduledDao.observeAll()

    suspend fun scheduleMessage(
        address: String,
        body: String,
        sendAt: Long,
        subscriptionId: Int?,
        threadId: Long?,
    ): Long = withContext(Dispatchers.IO) {
        val id = scheduledDao.insert(
            ScheduledMessageEntity(
                address = address.trim(),
                body = body.trim(),
                sendAt = sendAt,
                subscriptionId = subscriptionId,
                threadId = threadId,
            ),
        )
        ScheduledAlarmScheduler.schedule(context, id, sendAt)
        id
    }

    suspend fun cancelScheduledMessage(id: Long) = withContext(Dispatchers.IO) {
        scheduledDao.delete(id)
        ScheduledAlarmScheduler.cancel(context, id)
    }

    suspend fun getScheduledMessage(id: Long): ScheduledMessageEntity? =
        withContext(Dispatchers.IO) { scheduledDao.get(id) }

    suspend fun deleteScheduledMessage(id: Long) = withContext(Dispatchers.IO) {
        scheduledDao.delete(id)
    }

    suspend fun getPendingScheduledMessages(): List<ScheduledMessageEntity> =
        withContext(Dispatchers.IO) { scheduledDao.getAll() }

    fun observeReminders(): Flow<List<ReminderEntity>> = reminderDao.observeAll()

    suspend fun addReminder(
        threadId: Long?,
        address: String,
        text: String,
        remindAt: Long,
    ): Long = withContext(Dispatchers.IO) {
        val id = reminderDao.insert(
            ReminderEntity(
                threadId = threadId,
                address = address,
                text = text.take(500),
                remindAt = remindAt,
            ),
        )
        ReminderAlarmScheduler.schedule(context, id, remindAt)
        id
    }

    suspend fun cancelReminder(id: Long) = withContext(Dispatchers.IO) {
        reminderDao.delete(id)
        ReminderAlarmScheduler.cancel(context, id)
    }

    suspend fun getReminder(id: Long): ReminderEntity? =
        withContext(Dispatchers.IO) { reminderDao.get(id) }

    suspend fun deleteReminder(id: Long) = withContext(Dispatchers.IO) {
        reminderDao.delete(id)
    }

    suspend fun getPendingReminders(): List<ReminderEntity> =
        withContext(Dispatchers.IO) { reminderDao.getAll() }

    fun resolveThreadId(address: String, messageId: Long? = null): Long {
        if (messageId != null && messageId > 0L) {
            try {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms.THREAD_ID),
                    "${Telephony.Sms._ID}=?",
                    arrayOf(messageId.toString()),
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        return cursor.getLong(cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID))
                    }
                }
            } catch (_: Exception) {
            }
        }
        return try {
            Telephony.Threads.getOrCreateThreadId(context, address)
        } catch (_: Exception) {
            0L
        }
    }

    private fun observeSmsChanges(): Flow<Unit> = callbackFlow {
        trySend(Unit)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                observer,
            )
        } catch (_: SecurityException) {
        }
        awaitClose {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
    }

    private fun loadConversations(
        categoryFilter: MessageCategory?,
        metaMap: Map<Long, MessageMetaEntity>,
        threadMap: Map<Long, ThreadMetaEntity>,
        predicate: (ThreadMetaEntity?) -> Boolean,
    ): List<Conversation> {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID,
        )

        val latestByThread = linkedMapOf<Long, ConversationBuilder>()

        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val readIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
                val subIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.SUBSCRIPTION_ID)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val threadId = cursor.getLong(threadIdx)
                    val address = cursor.getString(addrIdx).orEmpty()
                    val body = cursor.getString(bodyIdx).orEmpty()
                    val date = cursor.getLong(dateIdx)
                    val read = cursor.getInt(readIdx) == 1
                    val subId = if (subIdx >= 0 && !cursor.isNull(subIdx)) cursor.getInt(subIdx) else -1

                    val meta = metaMap[id]
                    val classification = if (meta != null) {
                        MessageClassifier.Classification(
                            MessageCategory.fromName(meta.category),
                            meta.otpCode,
                        )
                    } else {
                        MessageClassifier.classify(body, address).also { result ->
                            scope.launch {
                                metaDao.upsert(
                                    MessageMetaEntity(id, result.category.name, result.otpCode),
                                )
                            }
                        }
                    }

                    val existing = latestByThread[threadId]
                    if (existing == null) {
                        latestByThread[threadId] = ConversationBuilder(
                            threadId = threadId,
                            address = address,
                            snippet = body,
                            date = date,
                            unreadCount = if (!read) 1 else 0,
                            subscriptionId = subId,
                            category = classification.category,
                            otpCode = classification.otpCode,
                        )
                    } else {
                        if (!read) existing.unreadCount++
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }

        return latestByThread.values
            .filter { builder -> predicate(threadMap[builder.threadId]) }
            .map { builder ->
                Conversation(
                    threadId = builder.threadId,
                    address = builder.address,
                    contactName = ContactHelper.resolveDisplayName(context, builder.address),
                    snippet = builder.snippet,
                    date = builder.date,
                    unreadCount = builder.unreadCount,
                    subscriptionId = builder.subscriptionId,
                    category = builder.category,
                    otpCode = builder.otpCode,
                )
            }
            .filter { categoryFilter == null || it.category == categoryFilter }
    }

    private fun loadThreadMessages(
        threadId: Long,
        metaMap: Map<Long, MessageMetaEntity>,
    ): List<SmsMessage> {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID,
        )
        val result = mutableListOf<SmsMessage>()
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                "${Telephony.Sms.THREAD_ID}=?",
                arrayOf(threadId.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val readIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val subIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.SUBSCRIPTION_ID)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val address = cursor.getString(addrIdx).orEmpty()
                    val body = cursor.getString(bodyIdx).orEmpty()
                    val meta = metaMap[id]
                    val classification = if (meta != null) {
                        MessageClassifier.Classification(
                            MessageCategory.fromName(meta.category),
                            meta.otpCode,
                        )
                    } else {
                        MessageClassifier.classify(body, address)
                    }
                    result += SmsMessage(
                        id = id,
                        threadId = cursor.getLong(threadIdx),
                        address = address,
                        body = body,
                        date = cursor.getLong(dateIdx),
                        type = cursor.getInt(typeIdx),
                        read = cursor.getInt(readIdx) == 1,
                        subscriptionId = if (subIdx >= 0 && !cursor.isNull(subIdx)) cursor.getInt(subIdx) else -1,
                        category = classification.category,
                        otpCode = classification.otpCode,
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }
        return result
    }

    private data class ConversationBuilder(
        val threadId: Long,
        val address: String,
        val snippet: String,
        val date: Long,
        var unreadCount: Int,
        val subscriptionId: Int,
        val category: MessageCategory,
        val otpCode: String?,
    )

    companion object {
        const val DEFAULT_OTP_MAX_AGE_MS = 24 * 60 * 60 * 1000L
    }
}
