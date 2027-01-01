package dev.rollinkxx.openhands.ui

import dev.rollinkxx.openhands.ui.theme.MetaInk
import dev.rollinkxx.openhands.ui.theme.Muted
import dev.rollinkxx.openhands.ui.theme.Paper
import dev.rollinkxx.openhands.ui.theme.Tangerine
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Contrast of the metadata colour, computed with the WCAG 2.2 formula.
 *
 * This exists because the timestamp label is small text: it has to clear 4.5:1. `Muted` on the user
 * bubble only reaches 2.75:1, which is why the label is drawn outside the bubble, on the list
 * background. If someone moves it back inside, this test is the reminder that the colour no longer
 * qualifies there.
 */
class ContrastTest {
    private fun luminance(c: androidx.compose.ui.graphics.Color): Double {
        fun channel(v: Float): Double {
            val s = v.toDouble()
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun metadataClearsTheNormalTextThresholdOnTheListBackground() {
        val onPaper = ratio(MetaInk, Paper)
        assertTrue("MetaInk di Paper = $onPaper:1", onPaper >= 4.5)
    }

    @Test
    fun theOldMutedColourWouldFailInsideTheUserBubble() {
        // Documents why the label lives outside the bubble: the previous metadata colour does not
        // reach 4.5:1 on the user bubble, and MetaInk only just clears it (4.78:1), which leaves no
        // room for a future shade change.
        val muted = ratio(Muted, Tangerine)
        assertTrue("Muted di Tangerine = $muted:1", muted < 4.5)
        val meta = ratio(MetaInk, Tangerine)
        assertTrue("MetaInk di Tangerine = $meta:1", meta >= 4.5)
        // Outside the bubble there is real margin, which is where the label is drawn.
        assertTrue("MetaInk di Paper = ${ratio(MetaInk, Paper)}:1", ratio(MetaInk, Paper) > 5.0)
    }
}
