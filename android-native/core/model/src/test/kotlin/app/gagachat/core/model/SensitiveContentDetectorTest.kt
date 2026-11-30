package app.gagachat.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveContentDetectorTest {

    @Test
    fun detectsOtpWithContext() {
        assertTrue(SensitiveContentDetector.looksLikeOtp("Your OTP is 482913"))
        assertTrue(SensitiveContentDetector.looksLikeOtp("Verification code: 9021"))
        assertTrue(SensitiveContentDetector.looksLikeOtp("Login code 123456"))
        assertTrue(SensitiveContentDetector.looksLikeOtp("Security code: 7788"))
    }

    @Test
    fun detectsCodeThenContext() {
        assertTrue(SensitiveContentDetector.looksLikeOtp("482913 is your OTP"))
        assertTrue(SensitiveContentDetector.looksLikeOtp("9021 is your verification code"))
    }

    @Test
    fun ignoresOrdinaryMessages() {
        assertFalse(SensitiveContentDetector.looksLikeOtp("See you at 4829 tonight"))
        assertFalse(SensitiveContentDetector.looksLikeOtp("I paid 1234 taka"))
        assertFalse(SensitiveContentDetector.looksLikeOtp("Call me when you're free"))
        assertFalse(SensitiveContentDetector.looksLikeOtp("", null))
    }

    @Test
    fun scansEveryPart() {
        assertTrue(SensitiveContentDetector.looksLikeOtp("GaGa", "Your one-time password is 55123"))
    }
}
