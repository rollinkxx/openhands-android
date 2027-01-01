package dev.rollinkxx.openhands.ui

import dev.rollinkxx.openhands.ui.theme.AppType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the type scale the owner approved: message text 16 sp SemiBold.
 *
 * Two failures this prevents, both of which happened: the theme declared a scale that nothing read, and
 * the message renderers kept their own hardcoded sizes so the theme change was invisible.
 */
class AppTypeTest {
    private val sourceDir = File("src/main/java/dev/rollinkxx/openhands/ui")

    @Test
    fun messageTextIsSixteenSpSemiBold() {
        assertEquals(16f, AppType.message.fontSize.value, 0.01f)
        assertEquals(24f, AppType.message.lineHeight.value, 0.01f)
        assertEquals(androidx.compose.ui.text.font.FontWeight.SemiBold, AppType.message.fontWeight)
    }

    @Test
    fun everyTokenKeepsAReadableLineRatio() {
        listOf(AppType.message, AppType.meta, AppType.mono, AppType.chip).forEach { style ->
            val ratio = style.lineHeight.value / style.fontSize.value
            assertTrue("rasio baris ${style.fontSize.value}sp = $ratio", ratio >= 1.3f)
        }
    }

    @Test
    fun noHardcodedFontSizeInTheMessagePaths() {
        // A literal `fontSize = 14.sp` in a message renderer is exactly how the approved size gets
        // silently undone. The token file itself is allowed to declare numbers.
        val offenders = ArrayList<String>()
        val allowed = setOf("theme/Theme.kt")
        val regex = Regex("""fontSize\s*=\s*[0-9]+(?:\.[0-9]+)?\.sp""")
        sourceDir.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.forEach { file ->
            val relative = file.relativeTo(sourceDir).path.replace('\\', '/')
            if (relative in allowed) return@forEach
            file.readLines().forEachIndexed { index, line ->
                if (regex.containsMatchIn(line)) offenders += "$relative:${index + 1} ${line.trim()}"
            }
        }
        assertEquals("ukuran font hardcoded di luar token: $offenders", emptyList<String>(), offenders)
    }
}
