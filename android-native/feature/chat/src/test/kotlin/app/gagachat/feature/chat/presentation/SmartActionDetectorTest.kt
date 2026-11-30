package app.gagachat.feature.chat.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import app.gagachat.core.model.SplitBillMath
import org.junit.Test

class SmartActionDetectorTest {
    @Test
    fun moneySuggestsSplitAndExtractsCurrency() {
        val result = SmartActionDetector.detect("Rahim paid ৳2,400 for dinner.", isGroup = true)
        assertTrue(result.any { it.kind == SmartActionKind.SPLIT_BILL })
        assertEquals("2400", SmartActionDetector.money("Rahim paid ৳2,400")?.amountText)
        assertEquals("BDT", SmartActionDetector.money("Rahim paid ৳2,400")?.currency)
        assertEquals(listOf(60000L, 60000L, 60000L, 60000L), SplitBillMath.equalShares(240000L, 4))
    }

    @Test
    fun mapLinkSuggestsLocationAction() {
        val result = SmartActionDetector.detect("Meet here https://maps.app.goo.gl/abc123", isGroup = true)
        assertTrue(result.any { it.kind == SmartActionKind.LOCATION })
    }

    @Test
    fun coordinatePairSuggestsLocationAction() {
        val result = SmartActionDetector.detect("We are at 23.8103, 90.4125 right now", isGroup = false)
        assertTrue(result.any { it.kind == SmartActionKind.LOCATION })
    }

    @Test
    fun groupQuestionSuggestsPoll() {
        val result = SmartActionDetector.detect("Which day should we meet?", isGroup = true)
        assertTrue(result.any { it.kind == SmartActionKind.POLL })
    }

    @Test
    fun directQuestionDoesNotSuggestPoll() {
        val result = SmartActionDetector.detect("Which day should we meet?", isGroup = false)
        assertTrue(result.none { it.kind == SmartActionKind.POLL })
    }

    @Test
    fun friendlyConversationProducesNoSuggestions() {
        val message = "What a beautiful day, I loved our conversations yesterday."
        assertTrue(SmartActionDetector.detect(message, isGroup = false).isEmpty())
    }

    @Test
    fun longNonActionParagraphHasNoSuggestions() {
        val text = "This is a description of our favorite restaurant and how peaceful it feels there."
        assertTrue(SmartActionDetector.detect(text, isGroup = false).isEmpty())
    }

    @Test
    fun blankTextHasNoSuggestions() {
        assertTrue(SmartActionDetector.detect("   ", isGroup = true).isEmpty())
    }
}
