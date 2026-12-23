package dev.quickbar.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelBoundsTest {
    @Test fun centerWhenKeyboardIsHidden() {
        val panel = fitPanel(1080, 1170 - 89, 2298 - 89, 16, 398, 42)
        assertEquals(1170.0, 89 + panel.y + 42 * panel.width / 390.0, 1.0)
    }

    @Test fun fitEntirePanelAboveKeyboard() {
        // Empty, single answer, five compact, standard and large rows, long result.
        for (height in listOf(84, 150, 368, 398, 458, 540)) {
            for (available in listOf(1246, 970, 720)) {
                val panel = fitPanel(1080, 1081, available, 16, height, 42)
                assertTrue(panel.y >= 0 && panel.y + panel.height <= available - 16)
                assertTrue(panel.height >= height * panel.width / 390.0)
                assertTrue(panel.width in 1..994)
            }
        }
    }
}
