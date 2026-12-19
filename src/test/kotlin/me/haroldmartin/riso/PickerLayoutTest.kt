package me.haroldmartin.riso

import me.haroldmartin.riso.PickerLayout.Button
import me.haroldmartin.riso.PickerLayout.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class PickerLayoutTest {
    private fun layout(vararg buttons: Button, width: Int = 168, height: Int = 160): PickerLayout = pickerLayout(
        contentWidth = width,
        viewportHeight = height,
        titleHeight = 28,
        buttons = buttons.toList(),
        inset = 16,
        actionGap = 8,
        minimumPaneHeight = 48,
    )

    @Test
    fun compactStackKeepsATouchTargetAndScrollsBy84Pixels() {
        val result = layout(Button(90, 48), Button(100, 48))
        assertEquals(PickerLayout(60, 48, listOf(Position(94, 124), Position(84, 180)), 244), result)
        assertEquals(84, result.height - 160)
    }

    @Test
    fun noButtonsOmitTheFooterGap() {
        assertEquals(PickerLayout(60, 84, emptyList(), 160), layout())
    }

    @Test
    fun singleButtonAlignsToTheEnd() {
        assertEquals(PickerLayout(60, 160, listOf(Position(104, 236)), 300), layout(Button(80, 48), height = 300))
    }

    @Test
    fun exactFitTakesTheTallerHeightAndOnePixelLessStacks() {
        val first = Button(70, 56)
        val last = Button(90, 48)
        val line = layout(first, last, height = 300)
        assertEquals(PickerLayout(60, 152, listOf(Position(16, 228), Position(94, 228)), 300), line)
        val stack = layout(first, last, width = 167, height = 300)
        assertEquals(PickerLayout(60, 96, listOf(Position(113, 172), Position(93, 236)), 300), stack)
    }

    @Test
    fun viewportCanBeShorterThanATouchTarget() {
        assertEquals(PickerLayout(60, 48, emptyList(), 124), layout(height = 24))
    }
}
