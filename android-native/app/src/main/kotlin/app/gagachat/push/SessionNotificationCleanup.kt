package app.gagachat.push

import android.content.Context
import androidx.work.WorkManager
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Clears every trace of the previous account from the notification layer.
 *
 * Called when the signed-in session disappears (logout, account deletion or a
 * forced sign-out). Without this the next account on the same device would
 * inherit the previous user's FCM token association and could receive their
 * notifications — the spec is explicit that logout must remove the device
 * token association.
 *
 * The server-side device row is removed by `AuthRepository.signOut()`; this
 * covers the local half: the FCM token itself, posted notifications, the
 * launcher badge and any queued retries.
 */
object SessionNotificationCleanup {

    fun run(context: Context) {
        // Delete the FCM token so this device stops being addressable for the
        // previous account. A fresh token is minted on the next login.
        runCatching {
            FirebaseMessaging.getInstance().deleteToken()
        }

        // Drop anything already on screen and reset the badge.
        runCatching {
            androidx.core.app.NotificationManagerCompat.from(context).cancelAll()
        }
        runCatching { LauncherBadge.apply(context, 0) }

        // Pending retries belong to the old account; never replay them.
        runCatching {
            WorkManager.getInstance(context).cancelAllWorkByTag(RETRY_TAG)
            WorkManager.getInstance(context).cancelUniqueWork("gaga-push-registration")
        }
    }

    private const val RETRY_TAG = "gaga-notification-retry"
}
