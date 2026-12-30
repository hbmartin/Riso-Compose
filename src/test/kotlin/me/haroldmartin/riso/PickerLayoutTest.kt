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
    fun titleStartsTheFirstLineWithoutABackButton() {
        val header = pickerHeader(back = null, titleHeight = 28, inset = 16, gap = 8)
        assertEquals(PickerLayout.Header(back = null, title = Position(16, 16), height = 28), header)
    }

    @Test
    fun backButtonComesFirstAndTheShorterOfTheTwoIsCentered() {
        val back = Button(48, 48)
        assertEquals(
            PickerLayout.Header(back = Position(16, 16), title = Position(72, 26), height = 48),
            pickerHeader(back = back, titleHeight = 28, inset = 16, gap = 8),
        )
        // A title on two lines is the taller one.
        assertEquals(
            PickerLayout.Header(back = Position(16, 20), title = Position(72, 16), height = 56),
            pickerHeader(back = back, titleHeight = 56, inset = 16, gap = 8),
        )
    }

    @Test
    fun aNarrowHeaderStacksTheTitleBelowBack() {
        val header = pickerHeader(back = Button(48, 48), titleHeight = 56, inset = 16, gap = 8, width = 56)
        assertEquals(PickerLayout.Header(back = Position(16, 16), title = Position(16, 72), height = 112), header)
    }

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
    fun threeActionsShareALineOrAllStack() {
        val clear = Button(30, 40)
        val dismiss = Button(40, 56)
        val confirm = Button(50, 48)
        val line = layout(clear, dismiss, confirm, width = 136, height = 300)
        assertEquals(PickerLayout(60, 152, listOf(Position(16, 228), Position(54, 228), Position(102, 228)), 300), line)
        val stack = layout(clear, dismiss, confirm, width = 135, height = 300)
        assertEquals(PickerLayout(60, 48, listOf(Position(121, 124), Position(111, 172), Position(101, 236)), 300), stack)
    }

    @Test
    fun viewportCanBeShorterThanATouchTarget() {
        assertEquals(PickerLayout(60, 48, emptyList(), 124), layout(height = 24))
    }

    @Test
    fun unboundedWidthNeverStacksHugeActionPair() {
        val hugeButtons = listOf(Button(width = 150_000, height = 48), Button(width = 150_000, height = 56))
        val infiniteButtons = listOf(
            Button(width = Int.MAX_VALUE, height = 48),
            Button(width = Int.MAX_VALUE, height = 56),
        )
        // Side-by-side: 16 (top) + 28 (title) + 16 (gap) + 48 (pane) + 16 (footer gap) + 56 (max button) + 16 (bottom).
        val expected = 196L
        assertEquals(
            expected,
            pickerMinimumHeight(
                contentWidth = Int.MAX_VALUE,
                titleHeight = 28,
                buttons = hugeButtons,
                inset = 16,
                actionGap = 8,
                minimumPaneHeight = 48,
            ),
        )
        assertEquals(
            expected,
            pickerMinimumHeight(
                contentWidth = Int.MAX_VALUE,
                titleHeight = 28,
                buttons = infiniteButtons,
                inset = 16,
                actionGap = 8,
                minimumPaneHeight = 48,
            ),
        )
    }

    @Test
    fun pickerMinimumHeightAccumulatesOverflowingHeightsInLong() {
        val total = pickerMinimumHeight(
            contentWidth = 200,
            titleHeight = Int.MAX_VALUE,
            buttons = listOf(Button(width = 150, height = Int.MAX_VALUE), Button(width = 150, height = Int.MAX_VALUE)),
            inset = 16,
            actionGap = 8,
            minimumPaneHeight = 48,
        )
        val expected = 16L * 4 + 48L + Int.MAX_VALUE.toLong() * 3 + 8L
        assertEquals(expected, total)
    }

    @Test
    fun hugeButtonWidthsStackAgainstFiniteContentWidthWithoutIntOverflow() {
        val result = layout(Button(Int.MAX_VALUE, 48), Button(Int.MAX_VALUE, 56), width = 500, height = 300)
        assertEquals(2, result.actions.size)
        assertEquals(result.actions[0].top + 48 + 8, result.actions[1].top)
    }

    @Test
    fun unboundedWidthLayoutNeverStacksHugeActionPair() {
        val hugeButtons = listOf(Button(width = 150_000, height = 48), Button(width = 150_000, height = 56))
        val lineWidth = 150_000 + 8 + 150_000
        val result = pickerLayout(
            contentWidth = lineWidth,
            viewportHeight = 0,
            titleHeight = 28,
            buttons = hugeButtons,
            inset = 16,
            actionGap = 8,
            minimumPaneHeight = 48,
            isWidthBounded = false,
        )
        assertEquals(196, result.height)
        assertEquals(2, result.actions.size)
        assertEquals(result.actions[0].top, result.actions[1].top)
        assertEquals(16, result.actions[0].start)
        assertEquals(16 + 150_000 + 8, result.actions[1].start)
    }

    @Test
    fun layoutHeightClampsAtComposeLayoutLimit() {
        val result = pickerLayout(
            contentWidth = 200,
            viewportHeight = 300,
            titleHeight = MAX_LAYOUT_DIMENSION,
            buttons = emptyList(),
            inset = 16,
            actionGap = 8,
            minimumPaneHeight = 48,
        )
        assertEquals(MAX_LAYOUT_DIMENSION, result.height)
    }
}
