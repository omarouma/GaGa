package app.gagachat.push

import android.content.Context
import app.gagachat.core.data.preferences.NotificationCentrePreferences
import app.gagachat.core.data.preferences.NotificationPreview
import app.gagachat.core.data.preferences.SettingsPreferences
import app.gagachat.core.data.repository.NotificationHistoryRepository
import app.gagachat.core.model.ContentPreview
import app.gagachat.core.model.ConversationAlertSettings
import app.gagachat.core.model.FocusSchedule
import app.gagachat.core.model.NotificationPolicy
import app.gagachat.core.model.NotificationVisibility
import app.gagachat.core.model.SensitiveContentDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The Notification Centre delivery pipeline.
 *
 * Every notification — whatever produced it — goes through [deliver], which:
 *
 *  1. resolves the effective settings (global switches + per-conversation
 *     overrides + the in-app focus window),
 *  2. asks the pure [NotificationPolicy] engine for a decision,
 *  3. records the decision in the notification history (deduplicating repeats),
 *  4. renders and posts it through [NotificationHelper],
 *  5. refreshes the launcher badge, and
 *  6. hands anything that failed to post to [NotificationRetryScheduler] so a
 *     transient failure is retried with exponential backoff instead of being
 *     dropped.
 *
 * Keeping this in one place is what makes the individual notification
 * behaviours in the spec consistent: they are all the same pipeline with
 * different [NotificationSpec] inputs.
 */
@Singleton
class NotificationCentre @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsPreferences,
    private val centrePreferences: NotificationCentrePreferences,
    private val history: NotificationHistoryRepository,
    private val conversationDao: app.gagachat.core.database.dao.ConversationDao,
) {

    /**
     * Delivers one notification.
     *
     * @return true when the notification was posted; false when it was
     *   suppressed by policy, collapsed as a duplicate, or queued for retry.
     */
    suspend fun deliver(spec: NotificationSpec): Boolean {
        val notificationsEnabled = settings.notificationsEnabled.first()
        val messageSounds = settings.messageSoundsEnabled.first()
        val callSounds = settings.callSoundsEnabled.first()
        val globalPreview = settings.notificationPreview.first().toContentPreview()
        // "Hide sensitive content on the lock screen until the user unlocks":
        // when the device is actually locked and the user kept that default on,
        // the pipeline behaves as if the app lock were engaged, so nothing
        // sensitive is rendered in the shade.
        val requireUnlock = centrePreferences.requireUnlockForSensitive.first()
        val deviceLocked = isDeviceLocked()
        val appLocked = settings.appLockEnabled.first() || (deviceLocked && requireUnlock)
        val expiryMinutes = centrePreferences.contentExpiryMinutes.first()

        val conversationSettings = resolveConversationSettings(spec.conversationId)
        val focus = centrePreferences.focusSchedule.first()

        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        // Calendar: 1=Sunday..7=Saturday. FocusSchedule: 1=Monday..7=Sunday.
        val calendarDay = calendar.get(Calendar.DAY_OF_WEEK)
        val isoDay = if (calendarDay == Calendar.SUNDAY) 7 else calendarDay - 1

        val decision = NotificationPolicy.decide(
            event = spec.event,
            conversation = conversationSettings,
            focus = focus,
            nowMs = now,
            minuteOfDay = minuteOfDay,
            dayOfWeek = isoDay,
            notificationsEnabled = notificationsEnabled,
            messageSoundsEnabled = messageSounds,
            callSoundsEnabled = callSounds,
            globalPreview = globalPreview,
            appLocked = appLocked,
            isMention = spec.isMention,
            isAdminNotice = spec.isAdminNotice,
        )

        // Record first: this both persists history and collapses duplicates.
        val recorded = history.record(
            event = spec.event,
            priority = decision.priority,
            reason = decision.reason,
            conversationId = spec.conversationId,
            title = spec.title,
            body = spec.body,
            sourceId = spec.sourceId,
            posted = decision.post,
            createdAt = now,
        )
        if (!recorded) return false

        if (!decision.post) {
            refreshBadge()
            return false
        }

        // One-time passcodes are never shown on the lock screen, whatever the
        // user's preview setting says. The full text still goes to history.
        val effectiveDecision = if (SensitiveContentDetector.looksLikeOtp(spec.title, spec.body)) {
            decision.copy(preview = ContentPreview.NONE, visibility = NotificationVisibility.SECRET)
        } else {
            decision
        }

        val badgeCount = runCatching { history.unreadCount() }.getOrDefault(spec.badgeCount)
        val posted = NotificationHelper.showEvent(
            context = context,
            spec = spec.copy(badgeCount = badgeCount),
            decision = effectiveDecision,
            settings = conversationSettings,
            contentExpiryMinutes = expiryMinutes,
        )

        if (posted) {
            refreshBadge()
        } else {
            // Never silently discard: queue for exponential-backoff retry.
            NotificationRetryScheduler.enqueue(context, spec, decision)
        }
        return posted
    }

    /** Refreshes the launcher badge from the authoritative unread count. */
    suspend fun refreshBadge() {
        val count = runCatching { history.unreadCount() }.getOrDefault(0)
        LauncherBadge.apply(context, count)
    }

    /**
     * Merges the per-conversation overrides with the conversation's own mute
     * flag (the switch in the chat screen), so both mute surfaces agree.
     */
    private suspend fun resolveConversationSettings(conversationId: String?): ConversationAlertSettings? {
        if (conversationId.isNullOrBlank()) return null
        val stored = centrePreferences.conversationSettings(conversationId).first()
        val mutedInChat = runCatching { conversationDao.getById(conversationId)?.isMuted == true }
            .getOrDefault(false)
        return if (mutedInChat && stored.muteUntilEpochMs == null) {
            stored.copy(muteUntilEpochMs = Long.MAX_VALUE)
        } else {
            stored
        }
    }

    /** True when the device currently sits behind a secure lock screen. */
    private fun isDeviceLocked(): Boolean = runCatching {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        keyguard != null && keyguard.isKeyguardLocked && keyguard.isKeyguardSecure
    }.getOrDefault(false)

    /** Convenience for local (non-push) events such as "message failed to send". */
    suspend fun notifyLocal(spec: NotificationSpec): Boolean = deliver(spec)

    private fun NotificationPreview.toContentPreview(): ContentPreview = when (this) {
        NotificationPreview.FULL -> ContentPreview.FULL
        NotificationPreview.SENDER_ONLY -> ContentPreview.SENDER_ONLY
        NotificationPreview.NONE -> ContentPreview.NONE
    }

    @Suppress("unused")
    private fun defaultFocus() = FocusSchedule()
}
