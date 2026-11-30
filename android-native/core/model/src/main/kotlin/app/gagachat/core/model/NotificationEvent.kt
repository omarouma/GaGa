package app.gagachat.core.model

/**
 * The four top-level buckets the Notification Centre groups events into.
 *
 * This is deliberately separate from [NotificationCategory] (the inbox filter
 * chips) because they answer different questions: [NotificationCategory] is
 * "what is the user looking for in the inbox", while [NotificationGroup] is
 * "which channel/priority family does this event belong to".
 */
enum class NotificationGroup(val label: String) {
    MESSAGES("Messages"),
    CALLS("Calls"),
    GROUPS("Groups & communities"),
    SYSTEM("System & security"),
}

/**
 * Every distinct notification the app can raise.
 *
 * Each event declares the [group] it belongs to, its default [priority] and
 * whether it is [interactive] (offers quick reply / inline actions) and
 * [sensitive] (must be hidden on the lock screen by default). Keeping this as
 * data rather than scattered `when` branches means the Notification Centre can
 * list, filter and configure every event without the push handler knowing about
 * any of them individually.
 */
enum class NotificationEvent(
    val group: NotificationGroup,
    val priority: NotificationPriority,
    val interactive: Boolean = false,
    val sensitive: Boolean = false,
) {
    // ---- Messages -----------------------------------------------------------
    MESSAGE(NotificationGroup.MESSAGES, NotificationPriority.HIGH, interactive = true, sensitive = true),
    DOCUMENT(NotificationGroup.MESSAGES, NotificationPriority.NORMAL, sensitive = true),
    CONTACT_CARD(NotificationGroup.MESSAGES, NotificationPriority.NORMAL, sensitive = true),
    LOCATION(NotificationGroup.MESSAGES, NotificationPriority.NORMAL, sensitive = true),
    LINK(NotificationGroup.MESSAGES, NotificationPriority.NORMAL, sensitive = true),
    GIF(NotificationGroup.MESSAGES, NotificationPriority.NORMAL, sensitive = true),
    STICKER(NotificationGroup.MESSAGES, NotificationPriority.LOW, sensitive = true),
    REPLY_TO_ME(NotificationGroup.MESSAGES, NotificationPriority.HIGH, interactive = true, sensitive = true),
    REACTION(NotificationGroup.MESSAGES, NotificationPriority.LOW, sensitive = true),
    EDITED(NotificationGroup.MESSAGES, NotificationPriority.LOW, sensitive = true),
    DELETED(NotificationGroup.MESSAGES, NotificationPriority.LOW),
    PINNED(NotificationGroup.MESSAGES, NotificationPriority.NORMAL),
    FORWARDED(NotificationGroup.MESSAGES, NotificationPriority.NORMAL, sensitive = true),
    DISAPPEARING(NotificationGroup.MESSAGES, NotificationPriority.HIGH, sensitive = true),
    SCHEDULED_DELIVERED(NotificationGroup.MESSAGES, NotificationPriority.LOW),
    FAILED_DELIVERY(NotificationGroup.MESSAGES, NotificationPriority.HIGH, interactive = true),

    // ---- Calls --------------------------------------------------------------
    INCOMING_CALL(NotificationGroup.CALLS, NotificationPriority.CRITICAL, interactive = true),
    CALL_WAITING(NotificationGroup.CALLS, NotificationPriority.CRITICAL, interactive = true),
    GROUP_CALL_INVITE(NotificationGroup.CALLS, NotificationPriority.CRITICAL, interactive = true),
    PARTICIPANT_JOINED(NotificationGroup.CALLS, NotificationPriority.NORMAL),
    PARTICIPANT_LEFT(NotificationGroup.CALLS, NotificationPriority.LOW),
    MISSED_CALL(NotificationGroup.CALLS, NotificationPriority.HIGH, interactive = true),
    MISSED_GROUP_CALL(NotificationGroup.CALLS, NotificationPriority.HIGH, interactive = true),
    CALL_ENDED(NotificationGroup.CALLS, NotificationPriority.LOW),
    CALL_REJECTED(NotificationGroup.CALLS, NotificationPriority.NORMAL),
    CALL_CANCELLED(NotificationGroup.CALLS, NotificationPriority.LOW),
    CALL_FAILED(NotificationGroup.CALLS, NotificationPriority.HIGH),
    CALL_RECONNECTING(NotificationGroup.CALLS, NotificationPriority.NORMAL),
    POOR_NETWORK(NotificationGroup.CALLS, NotificationPriority.NORMAL),
    MIC_PERMISSION_MISSING(NotificationGroup.CALLS, NotificationPriority.HIGH),
    CAMERA_PERMISSION_MISSING(NotificationGroup.CALLS, NotificationPriority.HIGH),
    BLUETOOTH_CONNECTED(NotificationGroup.CALLS, NotificationPriority.LOW),
    BLUETOOTH_DISCONNECTED(NotificationGroup.CALLS, NotificationPriority.NORMAL),

    // ---- Groups & communities ----------------------------------------------
    GROUP_INVITE(NotificationGroup.GROUPS, NotificationPriority.HIGH, interactive = true),
    MENTION(NotificationGroup.GROUPS, NotificationPriority.HIGH, sensitive = true),
    ADMIN_NOTICE(NotificationGroup.GROUPS, NotificationPriority.HIGH),
    MEMBER_JOINED(NotificationGroup.GROUPS, NotificationPriority.LOW),
    MEMBER_REMOVED(NotificationGroup.GROUPS, NotificationPriority.LOW),
    ROLE_CHANGED(NotificationGroup.GROUPS, NotificationPriority.NORMAL),
    SHARED_FILE(NotificationGroup.GROUPS, NotificationPriority.NORMAL),
    SHARED_TASK(NotificationGroup.GROUPS, NotificationPriority.NORMAL),
    TASK_DEADLINE(NotificationGroup.GROUPS, NotificationPriority.HIGH),
    SHARED_NOTES(NotificationGroup.GROUPS, NotificationPriority.NORMAL),
    COMMUNITY_UPDATE(NotificationGroup.GROUPS, NotificationPriority.NORMAL),

    // ---- System & security --------------------------------------------------
    SECURITY(NotificationGroup.SYSTEM, NotificationPriority.CRITICAL),
    APP_UPDATE(NotificationGroup.SYSTEM, NotificationPriority.NORMAL),
    FRIEND_REQUEST(NotificationGroup.SYSTEM, NotificationPriority.HIGH),
    FRIEND_ACCEPTED(NotificationGroup.SYSTEM, NotificationPriority.NORMAL),
    WALLET(NotificationGroup.SYSTEM, NotificationPriority.HIGH),
    SYSTEM(NotificationGroup.SYSTEM, NotificationPriority.NORMAL),
    ;

    companion object {
        /**
         * Maps an FCM `type` string onto an event. Unknown types fall back to
         * [MESSAGE] because a data-only push that reaches this point is almost
         * always a chat message; the caller still validates the conversation id.
         */
        fun fromPushType(type: String?): NotificationEvent = when (type?.lowercase()) {
            null, "", "message", "chat", "new_message" -> MESSAGE
            "document", "file", "shared_file" -> DOCUMENT
            "contact", "contact_card" -> CONTACT_CARD
            "location" -> LOCATION
            "link" -> LINK
            "gif" -> GIF
            "sticker" -> STICKER
            "reply" -> REPLY_TO_ME
            "reaction" -> REACTION
            "edited", "message_edited" -> EDITED
            "deleted", "message_deleted" -> DELETED
            "pinned" -> PINNED
            "forwarded" -> FORWARDED
            "disappearing" -> DISAPPEARING
            "scheduled_delivered" -> SCHEDULED_DELIVERED
            "failed_delivery", "send_failed" -> FAILED_DELIVERY

            "call", "incoming_call" -> INCOMING_CALL
            "call_waiting", "second_call" -> CALL_WAITING
            "group_call", "group_call_invite" -> GROUP_CALL_INVITE
            "participant_joined" -> PARTICIPANT_JOINED
            "participant_left" -> PARTICIPANT_LEFT
            "missed_call" -> MISSED_CALL
            "missed_group_call" -> MISSED_GROUP_CALL
            "call_ended" -> CALL_ENDED
            "call_rejected" -> CALL_REJECTED
            "call_cancel" -> CALL_CANCELLED
            "call_failed" -> CALL_FAILED
            "call_reconnecting" -> CALL_RECONNECTING
            "poor_network" -> POOR_NETWORK
            "mic_permission" -> MIC_PERMISSION_MISSING
            "camera_permission" -> CAMERA_PERMISSION_MISSING
            "bluetooth_connected" -> BLUETOOTH_CONNECTED
            "bluetooth_disconnected" -> BLUETOOTH_DISCONNECTED

            "group", "group_message", "group_invite" -> GROUP_INVITE
            "mention", "chat_mention", "circle_mention" -> MENTION
            "admin_notice", "announcement" -> ADMIN_NOTICE
            "member_joined" -> MEMBER_JOINED
            "member_removed" -> MEMBER_REMOVED
            "role_changed" -> ROLE_CHANGED
            "shared_task" -> SHARED_TASK
            "task_deadline" -> TASK_DEADLINE
            "shared_notes" -> SHARED_NOTES
            "community_update" -> COMMUNITY_UPDATE

            "security" -> SECURITY
            "app_update" -> APP_UPDATE
            "friend_request" -> FRIEND_REQUEST
            "friend_accepted", "friend" -> FRIEND_ACCEPTED
            "wallet" -> WALLET
            "system" -> SYSTEM
            else -> MESSAGE
        }
    }
}
