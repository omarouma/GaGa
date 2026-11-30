package app.gagachat.core.model

/**
 * How loudly a notification should announce itself.
 *
 * This is the single source of truth that maps an abstract priority onto both
 * an Android notification-channel importance and an FCM delivery priority. The
 * mapping lives here (a plain JVM module) so it can be unit-tested without an
 * Android device, and so the push transport, the channel factory and the
 * settings UI all agree on what "critical" means.
 *
 * Ordering matters: [CRITICAL] is the most important and [LOW] the least, which
 * lets callers compare priorities with `atLeast` when applying a user's
 * "priority only" focus filter.
 */
enum class NotificationPriority(
    /** Android `NotificationManager.IMPORTANCE_*` value this priority maps to. */
    val channelImportance: Int,
    /** Whether the event may break through the user's Do-Not-Disturb window. */
    val canBypassDnd: Boolean,
    /** Whether the event is allowed to wake the screen (full-screen intent). */
    val canWakeScreen: Boolean,
    /** Whether the event may use the high-priority FCM delivery path. */
    val highPriorityPush: Boolean,
) {
    /** Incoming calls and security alerts. Never silently dropped. */
    CRITICAL(
        channelImportance = 5, // IMPORTANCE_HIGH
        canBypassDnd = true,
        canWakeScreen = true,
        highPriorityPush = true,
    ),

    /** Direct messages, mentions, admin announcements. */
    HIGH(
        channelImportance = 4, // IMPORTANCE_HIGH
        canBypassDnd = false,
        canWakeScreen = false,
        highPriorityPush = true,
    ),

    /** Group chatter, participant events, shared content. */
    NORMAL(
        channelImportance = 3, // IMPORTANCE_DEFAULT
        canBypassDnd = false,
        canWakeScreen = false,
        highPriorityPush = false,
    ),

    /** Reactions, edits, deletions, read receipts, sync noise. */
    LOW(
        channelImportance = 2, // IMPORTANCE_LOW
        canBypassDnd = false,
        canWakeScreen = false,
        highPriorityPush = false,
    ),
    ;

    /** True when this priority is at least as important as [other]. */
    fun atLeast(other: NotificationPriority): Boolean = ordinal <= other.ordinal
}
