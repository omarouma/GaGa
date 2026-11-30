package app.gagachat.core.model

/**
 * Detects content that must never be rendered on the lock screen.
 *
 * One-time passcodes are the highest-risk notification content: anyone holding
 * the phone can read a code straight off the lock screen and use it. GaGa
 * therefore always hides OTP previews regardless of the user's preview setting,
 * while still recording the full text in the on-device history.
 */
object SensitiveContentDetector {

    private val otpContext = Regex(
        """(?i)\b(?:otp|one[\s-]?time(?:\s+(?:code|password))?|verification\s+code|security\s+code|passcode|login\s+code|auth(?:entication)?\s+code)\b[^0-9]{0,16}\d{4,8}""",
    )

    private val codeThenContext = Regex(
        """(?i)\b\d{4,8}\b[^a-z0-9]{0,16}(?:is\s+your|your)\s+(?:otp|one[\s-]?time|verification|security|login|auth)""",
    )

    /** True when any of [parts] looks like a one-time passcode message. */
    fun looksLikeOtp(vararg parts: String?): Boolean = parts.any { part ->
        val text = part.orEmpty()
        text.isNotBlank() && (otpContext.containsMatchIn(text) || codeThenContext.containsMatchIn(text))
    }
}
