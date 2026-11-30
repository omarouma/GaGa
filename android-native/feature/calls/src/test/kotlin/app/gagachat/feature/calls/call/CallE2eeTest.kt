package app.gagachat.feature.calls.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for [CallE2ee]. These deliberately avoid constructing a real
 * [io.livekit.android.e2ee.E2EEOptions] where possible, because the LiveKit
 * E2EE provider loads native code that is not available on the plain JVM. The
 * pure key-handling logic — validation and derivation — is what we pin here.
 */
class CallE2eeTest {

    private val validKey = "0123456789abcdef".repeat(4) // 64 hex chars

    @Test
    fun normaliseServerKey_acceptsValidLowercaseHex() {
        assertEquals(validKey, CallE2ee.normaliseServerKey(validKey))
    }

    @Test
    fun normaliseServerKey_uppercasesToLowercase() {
        assertEquals(validKey, CallE2ee.normaliseServerKey(validKey.uppercase()))
    }

    @Test
    fun normaliseServerKey_trimsSurroundingWhitespace() {
        assertEquals(validKey, CallE2ee.normaliseServerKey("  $validKey\n"))
    }

    @Test
    fun normaliseServerKey_rejectsNullAndBlank() {
        assertNull(CallE2ee.normaliseServerKey(null))
        assertNull(CallE2ee.normaliseServerKey(""))
        assertNull(CallE2ee.normaliseServerKey("   "))
    }

    @Test
    fun normaliseServerKey_rejectsWrongLength() {
        assertNull(CallE2ee.normaliseServerKey(validKey.dropLast(1)))
        assertNull(CallE2ee.normaliseServerKey(validKey + "a"))
        assertNull(CallE2ee.normaliseServerKey("deadbeef"))
    }

    @Test
    fun normaliseServerKey_rejectsNonHexCharacters() {
        val bad = validKey.dropLast(2) + "zz"
        assertNull(CallE2ee.normaliseServerKey(bad))
        assertNull(CallE2ee.normaliseServerKey("g" + validKey.drop(1)))
    }

    @Test
    fun deriveKey_isStableAnd256BitHex() {
        val a = CallE2ee.deriveKey("call-123")
        val b = CallE2ee.deriveKey("call-123")
        assertEquals(a, b)
        assertEquals(64, a.length)
        assertEquals(a.lowercase(), a)
        assert(a.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun deriveKey_differsPerCallId() {
        assertNotEquals(CallE2ee.deriveKey("call-a"), CallE2ee.deriveKey("call-b"))
    }

    @Test
    fun setupFor_blankCallIdAndNoServerKeyIsNone() {
        val setup = CallE2ee.setupFor("", null)
        assertEquals(CallE2ee.KeySource.NONE, setup.source)
        assertNull(setup.options)
    }
}
