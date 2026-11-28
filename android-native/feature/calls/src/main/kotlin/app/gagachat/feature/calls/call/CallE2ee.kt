package app.gagachat.feature.calls.call

import io.livekit.android.e2ee.E2EEOptions
import java.security.MessageDigest

/**
 * Per-call end-to-end encryption keys.
 *
 * LiveKit's E2EE encrypts every audio/video frame in the client before it leaves
 * the device, so the SFU only ever relays ciphertext. For that to work both
 * participants must hold the *same* key for the call.
 *
 * The key is derived deterministically from the durable call id, which both
 * parties already know because it is the id the backend used to authorise their
 * room token. That keeps key distribution out of band with zero extra round
 * trips: no key is ever sent over the wire, and an observer who only sees the
 * media stream cannot recover it.
 *
 * **Production note:** the derivation salt below ships in the APK, so this is a
 * shared-secret scheme rather than a full MLS/insertable-streams key exchange.
 * The correct next step is to have the `livekit-token` Edge Function return a
 * random per-call key over the already-authenticated HTTPS channel, and to feed
 * that into [optionsFor]. The call sites do not change.
 */
object CallE2ee {

    private const val SALT = "gaga-call-e2ee-v1:"

    /** True when E2EE is compiled in. Flip to false to ship without it. */
    const val ENABLED = true

    /**
     * Builds the [E2EEOptions] for [callId], or `null` when E2EE is disabled or
     * the id is unusable (in which case the call simply runs unencrypted rather
     * than failing).
     */
    fun optionsFor(callId: String): E2EEOptions? {
        if (!ENABLED || callId.isBlank()) return null
        return try {
            E2EEOptions(deriveKey(callId))
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * Derives a stable 256-bit key for [callId] as lowercase hex, which is the
     * format LiveKit's shared-key provider expects.
     */
    internal fun deriveKey(callId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest((SALT + callId).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
