package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINIMUM_TEXT_CONTRAST = 4.5f

private const val MINIMUM_FOCUS_CONTRAST = 3f

class RisoThemeTest {
    @Test
    fun `default content and disabled colors contrast with the surface`() {
        val colors = RisoThemeDefaults.colors

        listOf(colors.content, colors.disabled).forEach { foreground ->
            assertTrue(contrastRatio(foreground, colors.surface) >= MINIMUM_TEXT_CONTRAST)
        }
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

    // Converting to sRGB clips this pair to 3.01:1. Their true contrast is 2.59:1, so the ring must not keep the accent.
    @Test
    fun `contrast of wide-gamut colors isn't clipped to sRGB`() {
        val accent = Color(red = 0.06f, green = 0.965f, blue = 0.915f, colorSpace = ColorSpaces.DisplayP3)
        val fill = Color(red = 0.965f, green = 0.22f, blue = 0.205f, colorSpace = ColorSpaces.DisplayP3)
        assertEquals(2.59f, contrastRatio(accent, fill), 0.01f)
        assertEquals(Color.Black, focusRingColorOn(accent = accent, fill = fill))
    }

    @Test
    fun `a fill painted over a backdrop shows what is seen behind a ring`() {
        val translucent = Color.Black.copy(alpha = 0.5f)
        assertEquals("no fill", Color.Red, Color.Unspecified.paintedOver(Color.Red))
        assertEquals("opaque fill", Color.Blue, Color.Blue.paintedOver(Color.Red))
        assertEquals("translucent fill", translucent.compositeOver(Color.White), translucent.paintedOver(Color.White))
        assertEquals("translucent fill, unknown backdrop", Color.Unspecified, translucent.paintedOver(Color.Unspecified))
    }

    @Test
    fun `focus ring keeps the accent when the fill is unknown`() {
        assertEquals(Color.Black, focusRingColorOn(accent = Color.Black, fill = Color.Unspecified))
    }

    @Test
    fun `focus ring stands out on every palette color, whatever the accent`() {
        val accents = listOf(RisoThemeDefaults.colors.accent) + RisoPaletteColor.entries.map(RisoPaletteColor::color)
        accents.forEach { accent ->
            RisoPaletteColor.entries.forEach { paletteColor ->
                val ring = focusRingColorOn(accent = accent, fill = paletteColor.color)
                val contrast = contrastRatio(ring, paletteColor.color)
                assertTrue("$accent ring on $paletteColor has contrast $contrast", contrast >= MINIMUM_FOCUS_CONTRAST)
            }
        }
    }
}
