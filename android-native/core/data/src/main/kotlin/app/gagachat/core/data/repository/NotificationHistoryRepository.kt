package app.gagachat.core.data.repository

import app.gagachat.core.database.dao.NotificationRecordDao
import app.gagachat.core.database.entity.NotificationRecordEntity
import app.gagachat.core.model.NotificationEvent
import app.gagachat.core.model.NotificationPriority
import app.gagachat.core.model.NotificationReason
import app.gagachat.core.network.session.SessionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A notification history row, decoupled from the Room entity for UI use. */
data class NotificationHistoryItem(
    val id: String,
    val event: NotificationEvent,
    val priority: NotificationPriority,
    val reason: NotificationReason,
    val conversationId: String?,
    val title: String,
    val body: String,
    val read: Boolean,
    val createdAt: Long,
    val posted: Boolean,
)

/**
 * Local Notification Centre history.
 *
 * Records every push the app decided about — posted, silenced or suppressed —
 * so nothing is silently lost and the user can review what they missed. It is
 * owner-scoped and device-local; the backend inbox
 * ([NotificationRepository]) remains the cross-device source of truth.
 *
 * Deduplication: [record] computes a stable dedup key from the event, the
 * conversation and the source message id. The DAO's unique index on
 * (ownerId, dedupKey) collapses a repeated delivery of the same push into the
 * single existing row instead of showing it twice.
 */
@Singleton
class NotificationHistoryRepository @Inject constructor(
    private val dao: NotificationRecordDao,
    private val sessionStore: SessionStore,
) {

    fun observeRecent(limit: Int = 200): Flow<List<NotificationHistoryItem>> =
        dao.observeRecent(sessionStore.userId().orEmpty(), limit).map { rows -> rows.map { it.toItem() } }

    fun observeByGroup(groupName: String, limit: Int = 200): Flow<List<NotificationHistoryItem>> =
        dao.observeByGroup(sessionStore.userId().orEmpty(), groupName, limit).map { rows -> rows.map { it.toItem() } }

    fun observeUnreadCount(): Flow<Int> =
        dao.observeUnreadCount(sessionStore.userId().orEmpty())

    suspend fun unreadCount(): Int = dao.unreadCount(sessionStore.userId().orEmpty())

    /**
     * Records one notification decision. Returns true when a new row was
     * written, false when the push was a duplicate that was collapsed.
     */
    suspend fun record(
        event: NotificationEvent,
        priority: NotificationPriority,
        reason: NotificationReason,
        conversationId: String?,
        title: String,
        body: String,
        sourceId: String? = null,
        posted: Boolean = true,
        createdAt: Long = System.currentTimeMillis(),
    ): Boolean {
        val owner = sessionStore.userId() ?: return false
        val key = dedupKey(owner, event, conversationId, sourceId, title, body)
        val row = NotificationRecordEntity(
            id = UUID.randomUUID().toString(),
            ownerId = owner,
            event = event.name,
            groupName = event.group.name,
            priority = priority.name,
            reason = reason.name,
            conversationId = conversationId,
            title = title,
            body = body,
            dedupKey = key,
            read = false,
            createdAt = createdAt,
            posted = posted,
        )
        val inserted = dao.insert(row)
        if (inserted != -1L) dao.trim(owner)
        return inserted != -1L
    }

    suspend fun markRead(id: String) {
        sessionStore.userId()?.let { dao.markRead(it, id) }
    }

    suspend fun markUnread(id: String) {
        sessionStore.userId()?.let { dao.markUnread(it, id) }
    }

    suspend fun markAllRead() {
        sessionStore.userId()?.let { dao.markAllRead(it) }
    }

    suspend fun dismiss(id: String) {
        sessionStore.userId()?.let { dao.delete(it, id) }
    }

    suspend fun clear() {
        sessionStore.userId()?.let { dao.clear(it) }
    }

    private fun NotificationRecordEntity.toItem() = NotificationHistoryItem(
        id = id,
        event = NotificationEvent.entries.firstOrNull { it.name == event } ?: NotificationEvent.SYSTEM,
        priority = NotificationPriority.entries.firstOrNull { it.name == priority } ?: NotificationPriority.NORMAL,
        reason = NotificationReason.entries.firstOrNull { it.name == reason } ?: NotificationReason.POSTED,
        conversationId = conversationId,
        title = title,
        body = body,
        read = read,
        createdAt = createdAt,
        posted = posted,
    )

    companion object {
        /**
         * Stable dedup key. Includes the source message id when present so two
         * genuinely different messages never collapse, but a repeated delivery
         * of the same message does.
         */
        fun dedupKey(
            ownerId: String,
            event: NotificationEvent,
            conversationId: String?,
            sourceId: String?,
            title: String,
            body: String,
        ): String {
            val basis = buildString {
                append(ownerId).append('|')
                append(event.name).append('|')
                append(conversationId.orEmpty()).append('|')
                if (sourceId.isNullOrBlank()) {
                    // No stable id: fall back to a coarse content fingerprint so
                    // the same visible notification is not repeated.
                    append(title).append('|').append(body)
                } else {
                    append(sourceId)
                }
            }
            val digest = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
