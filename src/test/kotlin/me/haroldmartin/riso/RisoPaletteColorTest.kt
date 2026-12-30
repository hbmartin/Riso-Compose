package me.haroldmartin.riso

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertFailsWith

class RisoPaletteColorTest {
    @Test
    fun `content color is black or white and readable on every palette color`() {
        RisoPaletteColor.entries.forEach { paletteColor ->
            val content = paletteColor.contentColor
            assertTrue(paletteColor.name, content == Color.Black || content == Color.White)
            val contrast = contrastRatio(first = content, second = paletteColor.color)
            assertTrue("${paletteColor.name} contrast $contrast", contrast >= READABLE_CONTRAST)
        }
        assertEquals(Color.Black, RisoPaletteColor.Yellow.contentColor)
        assertEquals(Color.White, RisoPaletteColor.Purple.contentColor)
    }

    @Test
    fun `random never returns an excluded color`() {
        val except = RisoPaletteColor.entries.toSet() - RisoPaletteColor.Green - RisoPaletteColor.Cyan

        repeat(REPEATS) {
            val color = RisoPaletteColor.random(except)
            assertTrue(color in setOf(RisoPaletteColor.Green, RisoPaletteColor.Cyan))
        }
    }

    @Test
    fun `random returns the only remaining color`() {
        val except = RisoPaletteColor.entries.toSet() - RisoPaletteColor.Yellow

        assertEquals(RisoPaletteColor.Yellow, RisoPaletteColor.random(except))
    }

    @Test
    fun `random without exclusions can return every color`() {
        val seen = (1..REPEATS).map { RisoPaletteColor.random() }.toSet()

        assertEquals(RisoPaletteColor.entries.toSet(), seen)
    }

    @Test
    fun `random with the same seed picks the same colors`() {
        val firstSource = Random(SEED)
        val secondSource = Random(SEED)
        val first = (1..REPEATS).map { RisoPaletteColor.random(random = firstSource) }
        val second = (1..REPEATS).map { RisoPaletteColor.random(random = secondSource) }

        assertEquals(first, second)
    }

    @Test
    fun `random throws when every color is excluded`() {
        assertFailsWith<IllegalArgumentException> {
            RisoPaletteColor.random(except = RisoPaletteColor.entries.toSet())
        }
    }
}

// Enough draws that missing any of the nine colors by chance is vanishingly unlikely (< 1e-20).
private const val REPEATS = 500

private const val SEED = 42

// The contrast WCAG asks of body text.
private const val READABLE_CONTRAST = 4.5f
