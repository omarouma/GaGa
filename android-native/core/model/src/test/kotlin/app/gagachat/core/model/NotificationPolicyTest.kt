package app.gagachat.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPolicyTest {

    @Test
    fun disabledNotificationsSuppressEverything() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            notificationsEnabled = false,
        )
        assertFalse(d.post)
        assertEquals(NotificationReason.SUPPRESSED_DISABLED, d.reason)
    }

    @Test
    fun normalMessagePostsWhenEnabled() {
        val d = NotificationPolicy.decide(event = NotificationEvent.MESSAGE, nowMs = 1000L)
        assertTrue(d.post)
        assertEquals(NotificationPriority.HIGH, d.priority)
        assertEquals(NotificationReason.POSTED, d.reason)
    }

    @Test
    fun mutedConversationSuppressesMessages() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(muteUntilEpochMs = 10_000L),
            nowMs = 5_000L,
        )
        assertFalse(d.post)
        assertEquals(NotificationReason.SUPPRESSED_MUTED, d.reason)
    }

    @Test
    fun muteExpiresAfterDeadline() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(muteUntilEpochMs = 10_000L),
            nowMs = 20_000L,
        )
        assertTrue(d.post)
    }

    @Test
    fun foreverMuteNeverExpires() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(muteUntilEpochMs = Long.MAX_VALUE),
            nowMs = Long.MAX_VALUE - 1,
        )
        assertFalse(d.post)
    }

    @Test
    fun mutedConversationStillRingsForIncomingCall() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.INCOMING_CALL,
            conversation = ConversationAlertSettings(muteUntilEpochMs = Long.MAX_VALUE),
            nowMs = 1L,
        )
        assertTrue(d.post)
        assertEquals(NotificationPriority.CRITICAL, d.priority)
    }

    @Test
    fun mentionsOnlySuppressesOrdinaryMessage() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(mentionsOnly = true),
        )
        assertFalse(d.post)
        assertEquals(NotificationReason.SUPPRESSED_MENTIONS_ONLY, d.reason)
    }

    @Test
    fun mentionsOnlyAllowsMention() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MENTION,
            conversation = ConversationAlertSettings(mentionsOnly = true),
            isMention = true,
        )
        assertTrue(d.post)
    }

    @Test
    fun mentionsOnlyAllowsReplyToMe() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.REPLY_TO_ME,
            conversation = ConversationAlertSettings(mentionsOnly = true),
        )
        assertTrue(d.post)
    }

    @Test
    fun adminOnlySuppressesMemberJoined() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MEMBER_JOINED,
            conversation = ConversationAlertSettings(adminOnly = true),
        )
        assertFalse(d.post)
        assertEquals(NotificationReason.SUPPRESSED_ADMIN_ONLY, d.reason)
    }

    @Test
    fun adminOnlyAllowsAdminNotice() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.ADMIN_NOTICE,
            conversation = ConversationAlertSettings(adminOnly = true),
            isAdminNotice = true,
        )
        assertTrue(d.post)
    }

    @Test
    fun focusWindowSilencesNormalMessage() {
        val focus = FocusSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            focus = focus,
            minuteOfDay = 23 * 60,
            dayOfWeek = 3,
        )
        assertFalse(d.post)
        assertEquals(NotificationReason.SILENCED_FOCUS, d.reason)
    }

    @Test
    fun focusWindowAllowsCallsByDefault() {
        val focus = FocusSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        val d = NotificationPolicy.decide(
            event = NotificationEvent.INCOMING_CALL,
            focus = focus,
            minuteOfDay = 23 * 60,
            dayOfWeek = 3,
        )
        assertTrue(d.post)
        assertEquals(NotificationReason.POSTED_BYPASS_FOCUS, d.reason)
    }

    @Test
    fun focusWindowNeverSilentlyLosesACall() {
        val focus = FocusSchedule(
            enabled = true,
            startMinute = 22 * 60,
            endMinute = 7 * 60,
            allowCalls = false,
        )
        val d = NotificationPolicy.decide(
            event = NotificationEvent.INCOMING_CALL,
            focus = focus,
            minuteOfDay = 23 * 60,
            dayOfWeek = 3,
        )
        // CRITICAL priority still bypasses, because a call is never silently lost.
        assertTrue(d.post)
    }

    @Test
    fun focusWindowAllowsSecurityAlert() {
        val focus = FocusSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        val d = NotificationPolicy.decide(
            event = NotificationEvent.SECURITY,
            focus = focus,
            minuteOfDay = 23 * 60,
            dayOfWeek = 3,
        )
        assertTrue(d.post)
    }

    @Test
    fun focusWindowAllowsPriorityConversation() {
        val focus = FocusSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(allowDuringDnd = true),
            focus = focus,
            minuteOfDay = 23 * 60,
            dayOfWeek = 3,
        )
        assertTrue(d.post)
        assertTrue(d.bypassDnd)
    }

    @Test
    fun focusRespectsDayMask() {
        val focus = FocusSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60, daysMask = 0b000_0001)
        // Monday (1) is in the mask, Tuesday (2) is not.
        assertTrue(focus.isActive(23 * 60, 1))
        assertFalse(focus.isActive(23 * 60, 2))
    }

    @Test
    fun focusWindowWrapsPastMidnight() {
        val focus = FocusSchedule(enabled = true, startMinute = 22 * 60, endMinute = 7 * 60)
        assertTrue(focus.isActive(23 * 60, 1))
        assertTrue(focus.isActive(2 * 60, 1))
        assertFalse(focus.isActive(12 * 60, 1))
    }

    @Test
    fun sensitiveMessageIsPrivateOnLockScreen() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            globalPreview = ContentPreview.FULL,
        )
        assertEquals(ContentPreview.SENDER_ONLY, d.preview)
        assertEquals(NotificationVisibility.PRIVATE, d.visibility)
    }

    @Test
    fun appLockedHidesAllContent() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            globalPreview = ContentPreview.FULL,
            appLocked = true,
        )
        assertEquals(ContentPreview.NONE, d.preview)
        assertEquals(NotificationVisibility.SECRET, d.visibility)
    }

    @Test
    fun conversationPreviewOverrideWins() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(preview = ContentPreview.FULL),
            globalPreview = ContentPreview.NONE,
        )
        assertEquals(ContentPreview.FULL, d.preview)
    }

    @Test
    fun messageSoundsOffSilencesButStillPosts() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            messageSoundsEnabled = false,
        )
        assertTrue(d.post)
        assertTrue(d.silent)
        assertEquals(NotificationReason.SILENCED_SOUND_OFF, d.reason)
    }

    @Test
    fun callSoundsOffSilencesCalls() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.INCOMING_CALL,
            callSoundsEnabled = false,
        )
        assertTrue(d.post)
        assertTrue(d.silent)
    }

    @Test
    fun priorityOverrideApplies() {
        val d = NotificationPolicy.decide(
            event = NotificationEvent.MESSAGE,
            conversation = ConversationAlertSettings(priority = NotificationPriority.LOW),
        )
        assertEquals(NotificationPriority.LOW, d.priority)
    }

    @Test
    fun eventGroupMappingIsCorrect() {
        assertEquals(NotificationGroup.MESSAGES, NotificationEvent.MESSAGE.group)
        assertEquals(NotificationGroup.CALLS, NotificationEvent.INCOMING_CALL.group)
        assertEquals(NotificationGroup.GROUPS, NotificationEvent.MENTION.group)
        assertEquals(NotificationGroup.SYSTEM, NotificationEvent.SECURITY.group)
    }

    @Test
    fun pushTypeMappingCoversSpec() {
        assertEquals(NotificationEvent.INCOMING_CALL, NotificationEvent.fromPushType("incoming_call"))
        assertEquals(NotificationEvent.CALL_WAITING, NotificationEvent.fromPushType("call_waiting"))
        assertEquals(NotificationEvent.GROUP_CALL_INVITE, NotificationEvent.fromPushType("group_call_invite"))
        assertEquals(NotificationEvent.REACTION, NotificationEvent.fromPushType("reaction"))
        assertEquals(NotificationEvent.DISAPPEARING, NotificationEvent.fromPushType("disappearing"))
        assertEquals(NotificationEvent.FAILED_DELIVERY, NotificationEvent.fromPushType("failed_delivery"))
        assertEquals(NotificationEvent.MENTION, NotificationEvent.fromPushType("mention"))
        assertEquals(NotificationEvent.BLUETOOTH_DISCONNECTED, NotificationEvent.fromPushType("bluetooth_disconnected"))
        assertEquals(NotificationEvent.MESSAGE, NotificationEvent.fromPushType("something_unknown"))
    }

    @Test
    fun priorityOrdering() {
        assertTrue(NotificationPriority.CRITICAL.atLeast(NotificationPriority.HIGH))
        assertTrue(NotificationPriority.HIGH.atLeast(NotificationPriority.NORMAL))
        assertFalse(NotificationPriority.LOW.atLeast(NotificationPriority.HIGH))
    }
}
