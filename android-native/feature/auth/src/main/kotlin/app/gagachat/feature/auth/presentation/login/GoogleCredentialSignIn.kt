package app.gagachat.feature.auth.presentation.login

import android.content.Context
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Deliberately OFF until Supabase Auth's Google provider, Firebase/Google OAuth
 * registration, and existing-account linking have passed the release checklist.
 * Never expose a login control backed by an unconfigured provider.
 */
internal object GoogleCredentialSignIn {
    /**
     * Release gate. Flip to `true` only after ALL of the following are true:
     *  1. Supabase Auth's Google provider is enabled for the project.
     *  2. The Android OAuth client (SHA-1/SHA-256 of the *release* signing
     *     certificate) is registered in the Google Cloud console.
     *  3. Existing-account linking is verified so a Google sign-in cannot
     *     create a duplicate identity for an email/password account.
     *  4. The staging tests in `GoogleCredentialSignInTest` pass in CI.
     *
     * The default is deliberately `false`: never expose a login control backed
     * by an unconfigured provider.
     */
    const val enabled = false

    /** Human-readable reason the control is hidden, shown in diagnostics. */
    const val disabledReason = "Google sign-in is staged behind a release gate and is not active in this build."

    /** Throws unless the release gate has been deliberately opened. */
    fun requireEnabled() {
        check(enabled) { disabledReason }
    }

    data class Proof(val idToken: String, val rawNonce: String)

    @Suppress("DiscouragedApi")
    suspend fun request(context: Context): Proof {
        requireEnabled()
        val resourceId = context.resources.getIdentifier(
            "default_web_client_id", "string", context.packageName,
        )
        require(resourceId != 0) { "Google login isn't configured for this build." }
        val webClientId = context.getString(resourceId)
        require(webClientId.endsWith(".apps.googleusercontent.com")) {
            "Google OAuth web client is missing."
        }

        // Supabase expects the original nonce; Google's ID token embeds its
        // SHA-256 hash. Do not reuse a nonce, persist it, or log it.
        val random = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val rawNonce = Base64.encodeToString(
            random, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        val hashed = sha256Hex(rawNonce)
        val option = GetSignInWithGoogleOption.Builder(webClientId)
            .setNonce(hashed)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        // This must be called from user interaction, passing an activity
        // context to allow Play Services to show the account selection UI.
        val result = CredentialManager.create(context).getCredential(
            context = context,
            request = request,
        )
        val credential = result.credential as? CustomCredential
            ?: error("Google did not return an ID credential.")
        require(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected sign-in credential type."
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        require(idToken.isNotBlank()) { "Google ID token is missing." }
        return Proof(idToken = idToken, rawNonce = rawNonce)
    }
}

internal fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
