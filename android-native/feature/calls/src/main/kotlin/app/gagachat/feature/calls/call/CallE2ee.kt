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
 * There are two ways to obtain that key, and this object prefers the stronger
 * one:
 *
 *  1. **Server-issued key ([KeySource.SERVER])** — the `livekit-token` Edge
 *     Function returns a random 256-bit key alongside the room token over the
 *     already-authenticated HTTPS channel. This is a true per-call secret: it
 *     never ships in the APK, it differs for every call, and an attacker who
 *     reverse-engineers the app still cannot derive it.
 *  2. **Derived key ([KeySource.DERIVED])** — a SHA-256 over a build-time salt
 *     and the durable call id. Both parties already know the call id, so this
 *     needs no extra round trip, but because the salt ships in the APK it is a
 *     shared-secret scheme, not a real key exchange. It is kept only as a
 *     fallback for servers that predate the `e2eeKey` field.
 *
 * [setupFor] returns both the options and which source produced them, so the UI
 * can honestly tell the user whether the call is strongly or only weakly
 * encrypted instead of always showing a shield.
 */
object CallE2ee {

    private const val SALT = "gaga-call-e2ee-v1:"

    /** LiveKit's shared-key provider expects a 256-bit key as 64 hex chars. */
    private const val HEX_KEY_LENGTH = 64

    /** True when E2EE is compiled in. Flip to false to ship without it. */
    const val ENABLED = true

    /** Where the key for a call came from. */
    enum class KeySource {
        /** Random per-call key issued by the backend. Strongest. */
        SERVER,

        /** Deterministic key derived from the call id. Fallback only. */
        DERIVED,

        /** No key: the call runs without E2EE. */
        NONE,
    }

    /**
     * The outcome of preparing E2EE for a call.
     *
     * @property options the LiveKit options to hand to `RoomOptions`, or `null`
     *   when [source] is [KeySource.NONE].
     * @property source which key strategy actually took effect.
     */
    data class Setup(val options: E2EEOptions?, val source: KeySource)

    /**
     * Builds the E2EE [Setup] for [callId].
     *
     * Prefers [serverKey] when it is a valid 256-bit hex key; otherwise falls
     * back to the derived key. Never throws — an unusable call id or a rejected
     * key yields [KeySource.NONE] so the call still connects.
     */
    fun setupFor(callId: String, serverKey: String? = null): Setup {
        if (!ENABLED) return Setup(null, KeySource.NONE)

        normaliseServerKey(serverKey)?.let { key ->
            runCatching { E2EEOptions(key) }.getOrNull()?.let {
                return Setup(it, KeySource.SERVER)
            }
        }

        if (callId.isBlank()) return Setup(null, KeySource.NONE)

        return runCatching { E2EEOptions(deriveKey(callId)) }
            .map { Setup(it, KeySource.DERIVED) }
            .getOrElse { Setup(null, KeySource.NONE) }
    }

    /**
     * Convenience wrapper for call sites that only need the options.
     *
     * @see setupFor
     */
    fun optionsFor(callId: String, serverKey: String? = null): E2EEOptions? =
        setupFor(callId, serverKey).options

    /**
     * Validates and canonicalises a server-issued key.
     *
     * Accepts only a 256-bit key expressed as 64 hexadecimal characters,
     * case-insensitively. Returns lowercase hex, or `null` when the input is
     * blank, the wrong length, or contains non-hex characters. This guards
     * against a malformed backend response silently weakening the call.
     */
    internal fun normaliseServerKey(key: String?): String? {
        val trimmed = key?.trim()?.lowercase() ?: return null
        if (trimmed.length != HEX_KEY_LENGTH) return null
        if (!trimmed.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return trimmed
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
