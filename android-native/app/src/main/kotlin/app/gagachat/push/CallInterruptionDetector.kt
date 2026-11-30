package app.gagachat.push

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

/**
 * Tells the Notification Centre whether the device is already busy with a call.
 *
 * This is the platform "Telecom" integration the notification spec asks for:
 * when the user is already on a call, a second incoming GaGa call must not take
 * over the screen with a full-screen intent — it has to be delivered as a call
 * waiting alert instead. The same signal lets the app avoid ringing over an
 * active cellular call.
 *
 * Two sources are combined, cheapest and least privileged first:
 *
 *  * [AudioManager.getMode] — always readable, reports `MODE_IN_CALL` /
 *    `MODE_IN_COMMUNICATION` while any call (cellular or VoIP) holds audio.
 *  * [TelecomManager.isInCall] — the authoritative platform answer, but it is
 *    only consulted when the app actually holds `READ_PHONE_STATE`; without the
 *    permission the call throws and we fall back to the audio mode.
 *
 * Nothing here registers a `ConnectionService`: GaGa keeps its own call stack
 * (LiveKit) and only *observes* Telecom, which needs no extra Play policy
 * review and cannot break the existing call flow.
 */
object CallInterruptionDetector {

    /** True when another call is already using the device's audio path. */
    fun isInAnotherCall(context: Context): Boolean {
        if (audioModeSuggestsCall(context)) return true
        return telecomReportsCall(context)
    }

    private fun audioModeSuggestsCall(context: Context): Boolean = runCatching {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
    }.getOrDefault(false)

    private fun telecomReportsCall(context: Context): Boolean = runCatching {
        val granted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            telecom.isInCall
        } else {
            @Suppress("DEPRECATION")
            telecom.isInCall
        }
    }.getOrDefault(false)
}
