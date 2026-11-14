package app.gagachat.feature.calls.call

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.gagachat.feature.calls.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Started only from an accepted/outgoing call with runtime permissions granted.
 *
 * The ongoing foreground notification exposes verified in-call controls: mute
 * (which toggles the same microphone track the in-app Mute button uses) and
 * end. Both actions are handled by this service, so they work while the app is
 * backgrounded without needing the Compose surface to be alive.
 */
@AndroidEntryPoint
class ActiveCallService : Service() {
    @Inject lateinit var calls: LiveKitCallManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_END -> {
                calls.disconnect()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                // Toggle the real microphone track, then refresh the action label
                // so the notification always reflects the actual call state.
                scope.launch {
                    val target = !calls.isMicrophoneEnabled.value
                    calls.setMicrophoneEnabled(target)
                    if (canPostNotifications()) {
                        NotificationManagerCompat.from(this@ActiveCallService)
                            .notify(NOTIFICATION_ID, buildNotification())
                    }
                }
                return START_NOT_STICKY
            }
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Active calls", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            if (intent?.getBooleanExtra(EXTRA_VIDEO, false) == true &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            startForeground(NOTIFICATION_ID, notification, types)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    /** Builds the ongoing notification with the current mute state. */
    private fun buildNotification(): Notification {
        val end = PendingIntent.getService(
            this,
            1,
            Intent(this, ActiveCallService::class.java).setAction(ACTION_END),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val mute = PendingIntent.getService(
            this,
            3,
            Intent(this, ActiveCallService::class.java).setAction(ACTION_TOGGLE_MUTE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        val muted = !calls.isMicrophoneEnabled.value
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_call_status)
            .setContentTitle("GaGa call")
            .setContentText(if (muted) "Call in progress \u00b7 muted" else "Call in progress")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_call_status, if (muted) "Unmute" else "Mute", mute)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End call", end)
            .apply {
                if (launch != null) {
                    setContentIntent(
                        PendingIntent.getActivity(
                            this@ActiveCallService,
                            2,
                            launch,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
            }
            .build()
    }

    /** True when the app may post notifications on this OS version. */
    private fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_VIDEO = "video"
        private const val ACTION_END = "app.gagachat.END_ACTIVE_CALL"
        private const val ACTION_TOGGLE_MUTE = "app.gagachat.TOGGLE_ACTIVE_CALL_MUTE"
        private const val CHANNEL = "gaga_active_call"
        private const val NOTIFICATION_ID = 90032
    }
}
