package app.gagachat.push

import android.content.Context
import app.gagachat.core.data.preferences.SettingsPreferences
import app.gagachat.core.data.updates.AppUpdateRepository
import app.gagachat.core.data.updates.UpdatePreferences
import app.gagachat.core.model.NotificationEvent
import app.gagachat.core.model.NotificationGroup
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns an inbound FCM `data` payload into the right notification.
 *
 * This class is now a thin *translator*: it validates the push, maps the
 * payload's `type` onto a [NotificationEvent], and hands a [NotificationSpec]
 * to [NotificationCentre]. All of the interesting behaviour — per-conversation
 * mute, mentions-only, admin-only, focus/DND bypass, privacy previews, history,
 * dedup, badge and retry — lives in the centre and its pure policy engine, so
 * every event type gets identical treatment.
 *
 * ## Call pushes and LiveKit
 *
 * LiveKit is a pure media transport and has no concept of "ring this phone", so
 * the incoming-call push is what wakes a backgrounded or killed app. It is sent
 * by `create-call` / `send-fcm-push` as a *data-only* message, which is why the
 * payload (not the notification block) is authoritative here. The tap
 * deep-links into the incoming-call surface, which then asks the server for its
 * own LiveKit access token — no credential ever travels in the push.
 */
@Singleton
class PushHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsPreferences: SettingsPreferences,
    private val sessionStore: app.gagachat.core.network.session.SessionStore,
    private val privacyApi: app.gagachat.core.network.rest.SupabaseRestApi,
    private val updates: AppUpdateRepository,
    private val updatePreferences: UpdatePreferences,
    private val centre: NotificationCentre,
) {

    /**
     * Routes one push. [notificationTitle]/[notificationBody] are the optional
     * `notification` block values, used only as a fallback when the data payload
     * does not carry its own title/body.
     */
    suspend fun handle(
        data: Map<String, String>,
        notificationTitle: String? = null,
        notificationBody: String? = null,
    ) {
        val currentUser = sessionStore.userId() ?: return
        // FCM's current data-only payload addresses recipients with
        // recipient_user_id. Old clients used user_id/callee_id/recipient_id.
        // Reject conflicting fields AND account-switch leftovers.
        if (!app.gagachat.core.model.PushRecipientPolicy.canDisplay(currentUser, data)) return

        val type = data["type"]
        val event = NotificationEvent.fromPushType(type)

        val conversationId = data["conversationId"]
            ?: data["conversation_id"]
            ?: data["chatId"]
            ?: data["chat_id"]
        val callId = data["callId"] ?: data["call_id"]
        val callerName = data["callerName"] ?: data["caller_name"]
        val title = data["title"] ?: callerName ?: notificationTitle ?: "GaGa Chat"
        val body = data["body"] ?: data["message_preview"] ?: notificationBody ?: "New message"
        val isVideo = data["callType"] == "video"
            || data["call_type"] == "video"
            || data["is_video"].equals("true", ignoreCase = true)
        val isGroup = data["isGroup"] == "true" || type == "group" || type == "group_message"
        val isMention = data["isMention"].equals("true", ignoreCase = true) || type == "mention"
        val isAdminNotice = data["isAdmin"].equals("true", ignoreCase = true) ||
            type == "admin_notice" || type == "admin"

        when (type) {
            "app_update" -> {
                // FCM is only a wake-up hint. Trust the first-party registry,
                // not any version or APK URL from the incoming push. Share the
                // same dedup/dismiss preference as periodic background checks.
                if (!updatePreferences.autoCheckEnabled.first()) return
                val available = updates.availableUpdate(force = true) ?: return
                if (!updatePreferences.shouldNotify(available.versionCode)) return
                val notificationsEnabled = settingsPreferences.notificationsEnabled.first()
                val posted = NotificationHelper.showAppUpdate(
                    context = context,
                    versionName = available.versionName,
                    required = available.required,
                    notificationsEnabled = notificationsEnabled,
                )
                if (posted) updatePreferences.markNotified(available.versionCode)
            }

            "call", "incoming_call", "call_waiting", "group_call_invite" -> {
                if (callId == null || !privacyApi.validateIncomingCall(callId, data["caller_id"] ?: data["callerId"])) return
                if (conversationId == null) return
                // Already in the foreground: route straight to the call screen
                // instead of posting a notification over the live UI.
                if (androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) &&
                    event == NotificationEvent.INCOMING_CALL
                ) {
                    PendingDeepLink.set(
                        app.gagachat.feature.calls.navigation.CallRoutes.incomingCall(conversationId, callId, isVideo),
                    )
                    return
                }
                // Telecom: if the device is already on a call, a second call
                // must not steal the screen. It is delivered as call waiting
                // (high priority, no full-screen intent) instead.
                val busy = CallInterruptionDetector.isInAnotherCall(context)
                val effectiveEvent = if (
                    busy && event == NotificationEvent.INCOMING_CALL && !isGroup
                ) {
                    NotificationEvent.CALL_WAITING
                } else {
                    event
                }
                centre.deliver(
                    NotificationSpec(
                        event = effectiveEvent,
                        title = title,
                        body = if (effectiveEvent == NotificationEvent.CALL_WAITING) {
                            "Call waiting"
                        } else {
                            "Incoming call"
                        },
                        conversationId = conversationId,
                        senderName = title,
                        sourceId = callId,
                        isGroup = isGroup,
                        isVideo = isVideo,
                        callId = callId,
                    ),
                )
            }

            "call_cancel", "call_ended", "call_rejected", "call_cancelled" -> {
                conversationId?.let { NotificationHelper.cancelIncomingCall(context, it) }
                if (type == "call_rejected" || type == "call_cancelled") {
                    centre.deliver(
                        NotificationSpec(
                            event = if (type == "call_rejected") {
                                NotificationEvent.CALL_REJECTED
                            } else {
                                NotificationEvent.CALL_CANCELLED
                            },
                            title = title,
                            body = if (isVideo) "Video call ended" else "Voice call ended",
                            conversationId = conversationId,
                            senderName = title,
                            sourceId = callId ?: conversationId,
                            isVideo = isVideo,
                            callId = callId,
                        ),
                    )
                }
            }

            "missed_call", "missed_group_call" -> centre.deliver(
                NotificationSpec(
                    event = if (type == "missed_group_call") {
                        NotificationEvent.MISSED_GROUP_CALL
                    } else {
                        NotificationEvent.MISSED_CALL
                    },
                    title = if (type == "missed_group_call") "Missed group call" else "Missed call",
                    body = title,
                    conversationId = conversationId ?: title,
                    senderName = title,
                    sourceId = data["callId"] ?: data["call_id"] ?: conversationId,
                    isGroup = type == "missed_group_call",
                    isVideo = isVideo,
                    callId = callId,
                ),
            )

            "friend_request", "friend_accepted", "friend" -> centre.deliver(
                NotificationSpec(
                    event = if (type == "friend_accepted") {
                        NotificationEvent.FRIEND_ACCEPTED
                    } else {
                        NotificationEvent.FRIEND_REQUEST
                    },
                    title = title,
                    body = body,
                    sourceId = data["notification_id"] ?: data["request_id"] ?: conversationId ?: title,
                    route = if (type == "friend_accepted") "friends" else "requests",
                ),
            )

            "security" -> centre.deliver(
                NotificationSpec(
                    event = NotificationEvent.SECURITY,
                    title = title,
                    body = body,
                    sourceId = data["id"] ?: title,
                    route = "security",
                ),
            )

            "message_failed", "failed_delivery" -> centre.deliver(
                NotificationSpec(
                    event = NotificationEvent.FAILED_DELIVERY,
                    title = "Message not sent",
                    body = data["reason"] ?: "Tap to retry",
                    conversationId = conversationId,
                    sourceId = data["messageId"] ?: data["message_id"],
                ),
            )

            "call_failed", "call_reconnecting", "poor_network" -> centre.deliver(
                NotificationSpec(
                    event = when (type) {
                        "call_failed" -> NotificationEvent.CALL_FAILED
                        "call_reconnecting" -> NotificationEvent.CALL_RECONNECTING
                        else -> NotificationEvent.POOR_NETWORK
                    },
                    title = title,
                    body = data["body"] ?: "Call quality issue",
                    conversationId = conversationId,
                    sourceId = callId ?: conversationId,
                    isVideo = isVideo,
                    callId = callId,
                ),
            )

            else -> {
                if (conversationId == null) return
                val interactive = event.interactive &&
                    (event.group == NotificationGroup.MESSAGES || event.group == NotificationGroup.GROUPS)
                centre.deliver(
                    NotificationSpec(
                        event = event,
                        title = title,
                        body = body,
                        conversationId = conversationId,
                        senderName = data["senderName"] ?: data["sender_name"] ?: title,
                        senderAvatar = data["senderAvatar"] ?: data["sender_avatar"],
                        sourceId = data["messageId"] ?: data["message_id"],
                        isGroup = isGroup,
                        isMention = isMention,
                        isAdminNotice = isAdminNotice,
                        canReply = interactive,
                        canMarkRead = interactive,
                    ),
                )
            }
        }
    }
}

/**
 * Pure decision helpers for push routing, kept separate from the Android
 * dependencies so they can be unit-tested without a device.
 */
internal object PushNotificationPolicy {
    /** A message notification is posted only when enabled and not muted. */
    fun shouldPostMessage(isMuted: Boolean, notificationsEnabled: Boolean): Boolean =
        notificationsEnabled && !isMuted
}
