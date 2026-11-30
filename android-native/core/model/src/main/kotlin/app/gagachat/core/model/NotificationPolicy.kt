package app.gagachat.core.model

import kotlinx.serialization.Serializable

/** How much of a notification's content may be shown. */
enum class ContentPreview { FULL, SENDER_ONLY, NONE }

/** How visible a notification is on the lock screen. */
enum class NotificationVisibility { PUBLIC, PRIVATE, SECRET }

/**
 * Per-conversation (contact or group) alert overrides.
 *
 * Every field is defaulted so "not set" means "inherit the global setting".
 * This is what powers per-contact ringtones, per-group muting and the
 * "priority contact" / "allow during DND" switches from the spec.
 */
data class ConversationAlertSettings(
    /** Epoch millis until which the conversation is muted; null = not muted. */
    val muteUntilEpochMs: Long? = null,
    /** When true only @mentions and direct replies alert. */
    val mentionsOnly: Boolean = false,
    /** When true only admin announcements alert (groups). */
    val adminOnly: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    /** Overrides the event's default priority. */
    val priority: NotificationPriority? = null,
    /** May break through the focus window even when it is not a call. */
    val allowDuringDnd: Boolean = false,
    /** Overrides the global preview mode for this conversation. */
    val preview: ContentPreview? = null,
    /** Custom sound URI for this conversation (null = channel default). */
    val customSoundUri: String? = null,
    /** Custom vibration pattern in millis (null = channel default). */
    val vibrationPattern: List<Long>? = null,
) {
    /** True when [nowMs] falls inside the mute window. */
    fun isMuted(nowMs: Long): Boolean {
        val until = muteUntilEpochMs ?: return false
        return until == Long.MAX_VALUE || nowMs < until
    }
}

/**
 * GaGa's own focus / Do-Not-Disturb schedule.
 *
 * Independent of the OS DND so it works on every OEM and can be combined with
 * per-conversation "allow during DND" exceptions.
 */
data class FocusSchedule(
    val enabled: Boolean = false,
    /** Minutes from midnight, inclusive start. */
    val startMinute: Int = 22 * 60,
    /** Minutes from midnight, exclusive end. Wraps past midnight when < start. */
    val endMinute: Int = 7 * 60,
    /** Bit 0 = Monday … bit 6 = Sunday. Default every day. */
    val daysMask: Int = 0b111_1111,
    /** Calls still ring during focus. */
    val allowCalls: Boolean = true,
    /** Contacts marked "priority" still alert. */
    val allowPriorityContacts: Boolean = true,
    /** @mentions still alert. */
    val allowMentions: Boolean = true,
) {
    /** True when [minuteOfDay] on [dayOfWeek] (1=Mon … 7=Sun) is inside focus. */
    fun isActive(minuteOfDay: Int, dayOfWeek: Int): Boolean {
        if (!enabled) return false
        val dayBit = 1 shl ((dayOfWeek - 1).coerceIn(0, 6))
        if (daysMask and dayBit == 0) return false
        return if (startMinute <= endMinute) {
            minuteOfDay in startMinute until endMinute
        } else {
            // Window wraps past midnight.
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        }
    }
}

/** Why a notification was posted, silenced or suppressed. Useful for history + debugging. */
enum class NotificationReason {
    POSTED,
    SUPPRESSED_DISABLED,
    SUPPRESSED_MUTED,
    SUPPRESSED_MENTIONS_ONLY,
    SUPPRESSED_ADMIN_ONLY,
    SILENCED_FOCUS,
    SILENCED_SOUND_OFF,
    POSTED_BYPASS_FOCUS,
    POSTED_CRITICAL,
}

/**
 * The resolved outcome for one event: whether to post it, whether to post it
 * silently, whether it may bypass DND, and how much content is visible.
 */
@Serializable
data class NotificationDecision(
    val post: Boolean,
    val silent: Boolean,
    val bypassDnd: Boolean,
    val visibility: NotificationVisibility,
    val preview: ContentPreview,
    val priority: NotificationPriority,
    val reason: NotificationReason,
) {
    companion object {
        fun suppress(reason: NotificationReason) = NotificationDecision(
            post = false,
            silent = true,
            bypassDnd = false,
            visibility = NotificationVisibility.PRIVATE,
            preview = ContentPreview.NONE,
            priority = NotificationPriority.LOW,
            reason = reason,
        )
    }
}

/**
 * Pure decision engine for the Notification Centre.
 *
 * Given an event, the conversation's overrides, the user's global switches and
 * the focus window, it returns exactly one [NotificationDecision]. It has no
 * Android dependencies, so the entire matrix (mute, mentions-only, focus,
 * DND bypass, privacy) is unit-tested without a device.
 */
object NotificationPolicy {

    fun decide(
        event: NotificationEvent,
        conversation: ConversationAlertSettings? = null,
        focus: FocusSchedule = FocusSchedule(),
        nowMs: Long = 0L,
        minuteOfDay: Int = 0,
        dayOfWeek: Int = 1,
        notificationsEnabled: Boolean = true,
        messageSoundsEnabled: Boolean = true,
        callSoundsEnabled: Boolean = true,
        globalPreview: ContentPreview = ContentPreview.SENDER_ONLY,
        appLocked: Boolean = false,
        isMention: Boolean = false,
        isAdminNotice: Boolean = false,
    ): NotificationDecision {
        if (!notificationsEnabled) {
            return NotificationDecision.suppress(NotificationReason.SUPPRESSED_DISABLED)
        }

        val priority = conversation?.priority ?: event.priority
        val isCall = event.group == NotificationGroup.CALLS &&
            event.priority == NotificationPriority.CRITICAL

        // A muted conversation suppresses everything except critical calls.
        if (conversation != null && conversation.isMuted(nowMs) && !isCall) {
            return NotificationDecision.suppress(NotificationReason.SUPPRESSED_MUTED)
        }

        // Mentions-only groups: only mentions, direct replies and admin notices pass.
        if (conversation?.mentionsOnly == true && !isCall) {
            val allowed = isMention || isAdminNotice || event == NotificationEvent.REPLY_TO_ME
            if (!allowed) {
                return NotificationDecision.suppress(NotificationReason.SUPPRESSED_MENTIONS_ONLY)
            }
        }

        // Admin-only groups: only admin announcements and calls pass.
        if (conversation?.adminOnly == true && !isCall && !isAdminNotice) {
            return NotificationDecision.suppress(NotificationReason.SUPPRESSED_ADMIN_ONLY)
        }

        // Privacy: a sensitive event is never shown in full on the lock screen
        // unless the user explicitly chose FULL preview for this conversation.
        val preview = when {
            appLocked -> ContentPreview.NONE
            conversation?.preview != null -> conversation.preview
            // ContentPreview is ordered FULL < SENDER_ONLY < NONE, so the
            // *more restrictive* of the two is the maximum.
            event.sensitive -> maxOf(globalPreview, ContentPreview.SENDER_ONLY)
            else -> globalPreview
        }
        val visibility = when {
            preview == ContentPreview.NONE -> NotificationVisibility.SECRET
            else -> NotificationVisibility.PRIVATE
        }

        // Sound: calls follow the call switch, everything else the message switch.
        val soundAllowed = if (event.group == NotificationGroup.CALLS) callSoundsEnabled else messageSoundsEnabled

        // Focus window.
        val focusActive = focus.isActive(minuteOfDay, dayOfWeek)
        val bypass = when {
            !focusActive -> false
            isCall && focus.allowCalls -> true
            event == NotificationEvent.SECURITY -> true
            isMention && focus.allowMentions -> true
            conversation?.allowDuringDnd == true -> true
            priority == NotificationPriority.CRITICAL -> true
            else -> false
        }

        if (focusActive && !bypass) {
            return NotificationDecision(
                post = false,
                silent = true,
                bypassDnd = false,
                visibility = visibility,
                preview = preview,
                priority = priority,
                reason = NotificationReason.SILENCED_FOCUS,
            )
        }

        val reason = when {
            focusActive && bypass -> NotificationReason.POSTED_BYPASS_FOCUS
            priority == NotificationPriority.CRITICAL -> NotificationReason.POSTED_CRITICAL
            !soundAllowed -> NotificationReason.SILENCED_SOUND_OFF
            else -> NotificationReason.POSTED
        }

        return NotificationDecision(
            post = true,
            silent = !soundAllowed,
            bypassDnd = bypass || (priority == NotificationPriority.CRITICAL && conversation?.allowDuringDnd == true),
            visibility = visibility,
            preview = preview,
            priority = priority,
            reason = reason,
        )
    }
}
