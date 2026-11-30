package app.gagachat.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One entry in the on-device Notification Centre history.
 *
 * The history is local-only and owner-scoped: it exists so the user can review
 * notifications they may have missed, and so the app can de-duplicate repeated
 * pushes for the same event. It is never uploaded, and [ownerId] guarantees one
 * signed-in account never sees another's history on a shared device.
 *
 * [dedupKey] is a stable hash of (owner, event, conversation, message) used to
 * collapse duplicate deliveries of the same push; [reason] records whether the
 * notification was actually posted, suppressed or silenced so nothing is
 * silently lost.
 */
@Entity(
    tableName = "notification_records",
    indices = [
        Index(value = ["ownerId", "createdAt"]),
        Index(value = ["ownerId", "dedupKey"], unique = true),
        Index(value = ["ownerId", "read"]),
    ],
)
data class NotificationRecordEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    /** NotificationEvent.name */
    val event: String,
    /** NotificationGroup.name */
    val groupName: String,
    /** NotificationPriority.name */
    val priority: String,
    /** NotificationReason.name */
    val reason: String,
    val conversationId: String?,
    val title: String,
    val body: String,
    /** Stable key used to collapse duplicate deliveries. */
    val dedupKey: String,
    val read: Boolean = false,
    val createdAt: Long,
    /** True when the notification was actually shown to the user. */
    val posted: Boolean = true,
)
