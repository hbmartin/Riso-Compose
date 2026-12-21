package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINIMUM_TEXT_CONTRAST = 4.5f

class RisoThemeTest {
    @Test
    fun `default content and disabled colors contrast with the surface`() {
        val colors = RisoThemeDefaults.colors

        listOf(colors.content, colors.disabled).forEach { foreground ->
            assertTrue(contrastRatio(foreground, colors.surface) >= MINIMUM_TEXT_CONTRAST)
        }
    }

    @Test
    fun `dark content, disabled, and selection colors contrast with background and surface`() {
        val colors = RisoThemeDefaults.darkColors
        assertNotEquals(colors.background, colors.surface)

        listOf(colors.background, colors.surface).forEach { background ->
            listOf(colors.content, colors.disabled, colors.outline).forEach { foreground ->
                assertTrue(contrastRatio(foreground, background) >= MINIMUM_TEXT_CONTRAST)
            }
            val selectionHighlight = colors.content.copy(alpha = 0.4f).compositeOver(background)
            assertTrue(contrastRatio(colors.content, selectionHighlight) >= MINIMUM_TEXT_CONTRAST)
        }
    }

    @Test
    fun `relativeLuminance handles sRGB and non-RGB colors`() {
        assertEquals(0f, Color.Black.relativeLuminance(), 0.001f)
        assertEquals(1f, Color.White.relativeLuminance(), 0.001f)
        assertEquals(1f, Color.White.convert(ColorSpaces.CieLab).relativeLuminance(), 0.01f)
    }

    @Test
    fun `default palette is the nine fixed colors in order`() {
        assertEquals(
            listOf(
                Color(0xFFEF5350),
                Color(0xFFBA68C8),
                Color(0xFF673AB7),
                Color(0xFF00ACC1),
                Color(0xFF4CAF50),
                Color(0xFFFFEB3B),
                Color(0xFF546E7A),
                Color(0xFF212121),
                Color(0xFFFFFFFF),
            ),
            RisoPaletteColor.entries.map(RisoPaletteColor::color),
        )
    }

    @Test
    fun `selected check contrasts with every palette color`() {
        RisoPaletteColor.entries.forEach { paletteColor ->
            val contrast = contrastRatio(checkColorFor(paletteColor.color), paletteColor.color)
            assertTrue("$paletteColor check contrast is $contrast", contrast >= MINIMUM_TEXT_CONTRAST)
        }
    }

    @Test
    fun `contrast accepts colors outside RGB color spaces`() {
        assertEquals(21f, contrastRatio(Color.Black.convert(ColorSpaces.CieLab), Color.White), 0.1f)
    }
}
