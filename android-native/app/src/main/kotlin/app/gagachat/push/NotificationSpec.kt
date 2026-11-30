package app.gagachat.push

import app.gagachat.core.model.NotificationEvent
import app.gagachat.core.model.NotificationPriority
import kotlinx.serialization.Serializable

/**
 * Everything needed to render one notification, independent of where it came
 * from (FCM push, local event, retry worker).
 *
 * The spec is deliberately serializable so a notification that could not be
 * posted (permission temporarily unavailable, channel not yet created, OEM
 * throttling) can be handed to [NotificationRetryWorker] and replayed later
 * instead of being silently dropped.
 */
@Serializable
data class NotificationSpec(
    val event: NotificationEvent,
    val title: String,
    val body: String,
    val conversationId: String? = null,
    val senderName: String? = null,
    val senderAvatar: String? = null,
    /** Stable server id (message id, call id, request id) used for dedup. */
    val sourceId: String? = null,
    val isGroup: Boolean = false,
    val isVideo: Boolean = false,
    val callId: String? = null,
    /** In-app deep-link path, e.g. `chat/<id>` or `calls`. */
    val route: String? = null,
    val canReply: Boolean = false,
    val canMarkRead: Boolean = false,
    val isMention: Boolean = false,
    val isAdminNotice: Boolean = false,
    val priority: NotificationPriority = NotificationPriority.NORMAL,
    /** Number shown on the launcher badge when this is posted. */
    val badgeCount: Int = 0,
    /** ARGB colour for the LED, when the device supports it. */
    val ledColor: Int? = null,
    /** Overrides the public (lock-screen) text; null uses the privacy default. */
    val publicText: String? = null,
) {
    /** Deterministic notification id so an update replaces the same entry. */
    val notificationId: Int
        get() = (conversationId ?: sourceId ?: title).hashCode() +
            if (event.group == app.gagachat.core.model.NotificationGroup.CALLS) 1 else 0
}
