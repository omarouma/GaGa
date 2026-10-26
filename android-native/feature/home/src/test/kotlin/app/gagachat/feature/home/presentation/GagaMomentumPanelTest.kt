package app.gagachat.feature.home.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GagaMomentumPanelTest {
    @Test fun noUnreadPromptsPlanningRatherThanInventingActivity() {
        val label = momentumSummary(0)
        assertTrue(label.contains("caught up"))
        assertTrue(label.contains("Today"))
        assertFalse(label.contains("need replies"))
    }

    @Test fun oneUnreadUsesSingularGrammarAndRealCount() {
        assertEquals(
            "1 conversation needs a reply. Keep your day moving.",
            momentumSummary(1),
        )
    }

    @Test fun multipleUnreadReflectTheActualInboxCount() {
        assertEquals(
            "7 conversations need replies. Keep your day moving.",
            momentumSummary(7),
        )
    }

    @Test fun invalidNegativeCountNeverAppearsToUsers() {
        assertEquals(momentumSummary(0), momentumSummary(-2))
    }
}
