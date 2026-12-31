package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTrackpadInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val LIST_END = 600

// More frames than an accessibility scroll of 20 pixels takes.
private const val ACCESSIBILITY_SCROLL_FRAMES = 120

// A standard Compose list and a sideways row inside a container that turns its page when a swipe ends.
@RunWith(AndroidJUnit4::class)
class RisoNestedSwipeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val outer = ScrollState(initial = 0)
    private val row = ScrollState(initial = 0)
    private lateinit var list: ScrollState
    private lateinit var input: InputModeManager

    private val step: Int
        get() = pageStep(viewport = outer.viewportSize, overlap = 0)

    // Compose animates one accessibility scroll over many frames.
    @Test
    fun anAccessibilityScrollStopsAtTheListsEndAndTurnsOnePageFromThere() {
        show(listAt = LIST_END - 50)

        repeat(2) { index ->
            composeRule.onNodeWithTag("list")
                .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 200f) }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals(step * index, outer.value)
        }
    }

    @Test
    fun aWheelNotchStopsAtTheListsEndAndTurnsOnePageFromThere() {
        show(listAt = LIST_END - 10)

        repeat(2) { index ->
            composeRule.onNodeWithTag("list").performMouseInput {
                moveTo(center)
                scroll(delta = 1f)
            }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals(step * index, outer.value)
        }
    }

    // Compose's own Page Down keeps the key even when the list can't scroll any further.
    @Test
    fun pageDownInAListAtItsEndTurnsOnePage() {
        show(listAt = LIST_END - 50)
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("item").requestFocus()
        composeRule.waitForIdle()
        composeRule.runOnIdle { list.dispatchRawDelta(LIST_END - 50f - list.value) }

        repeat(3) { index ->
            composeRule.onNodeWithTag("item").performKeyInput { pressKey(Key.PageDown) }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals(step * index, outer.value)
        }
    }

    @Test
    fun pageUpRightAfterPageDownInAListIsNotSwallowed() {
        show(listAt = LIST_END)
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("item").requestFocus()
        composeRule.waitForIdle()
        composeRule.runOnIdle { list.dispatchRawDelta(LIST_END.toFloat() - list.value) }

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("item").performKeyInput { pressKey(Key.PageDown) }
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals(step, outer.value)
            // Pressing Page Up before the 2-frame settle window expires must still move the list back.
            composeRule.onNodeWithTag("item").performKeyInput { pressKey(Key.PageUp) }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertTrue("list must scroll back on immediate Page Up: ${list.value}", list.value < LIST_END)
    }

    // A screen reports a finger's last move together with its lift, and Compose handles that move after the lift.
    @Test
    fun aSwipeThatLiftsWhileMovingTurnsOnePage() {
        show()

        swipeList {
            repeat(6) { moveBy(Offset(0f, -25f)) }
            up()
        }

        assertEquals(step, outer.value)
    }

    @Test
    fun aCancelledSwipeTurnsNoPage() {
        show()

        swipeList {
            repeat(6) { moveBy(Offset(0f, -25f)) }
            cancel()
        }

        assertEquals(0, outer.value)
    }

    @Test
    fun aFastSwipeTurnsThePageRightAwayAndLeavesTheListAtRest() {
        show()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("list").performTouchInput {
                down(Offset(centerX, 180f))
                repeat(6) { moveBy(Offset(0f, -25f), delayMillis = 10) }
                up()
            }
            repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
            assertEquals(step, outer.value)
            assertTrue("the list must not glide on unseen", !list.isScrollInProgress)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // The list keeps the first touch slop of the drag, so little of a short flick is left over.
    @Test
    fun aShortFlickAtTheListsEndTurnsThePageAndASlowNudgeDoesNot() {
        show()

        swipeList {
            repeat(3) { moveBy(Offset(0f, -10f), delayMillis = 200) }
            advanceEventTime(500)
            up()
        }
        assertEquals(0, outer.value)

        swipeList {
            repeat(3) { moveBy(Offset(0f, -10f), delayMillis = 8) }
            // Lets the list handle the last move before the lift.
            advanceEventTime(16)
            up()
        }
        assertEquals(step, outer.value)
    }

    @Test
    fun aRowThatStillGlidesDoesNotDropTheSwipe() {
        show()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("row").performTouchInput { flickSideways() }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the row must glide", row.isScrollInProgress)
            composeRule.onNodeWithTag("list").performTouchInput {
                down(Offset(centerX, 180f))
                repeat(6) { moveBy(Offset(0f, -25f)) }
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the row must still glide", row.isScrollInProgress)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertTrue("the row must have stopped", !row.isScrollInProgress)
        assertEquals(0, outer.value)

        composeRule.onNodeWithTag("list").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // Lets the row go once with speed and once without.
    @Test
    fun aSecondFingerOnTheRowDoesNotReleaseTheSwipe() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
        }
        listOf(0L, 500L).forEach { pause ->
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 2, position = Offset(280f, 30f))
                repeat(4) {
                    updatePointerBy(pointerId = 2, delta = Offset(-50f, 0f))
                    move(delayMillis = 10)
                }
                advanceEventTime(pause)
                up(pointerId = 2)
            }
            composeRule.waitForIdle()
            assertEquals("the first finger still holds the page", 0, outer.value)
        }
        assertTrue("the row must have scrolled", row.value > 0)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    @Test
    fun aRestingFingerDoesNotHoldTheSwipeBack() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 2, position = Offset(20f, 290f))
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    @Test
    fun aTrackpadPanStopsAtTheListsEndAndTurnsOnePageFromThere() {
        show(listAt = LIST_END - 40)

        repeat(2) { index ->
            composeRule.onNodeWithTag("list").performTrackpadInput {
                moveTo(center)
                panStart()
                repeat(6) { panMoveBy(Offset(0f, -60f)) }
                panEnd()
            }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals(step * index, outer.value)
        }
    }

    @Test
    fun aTrackpadPanWithAMidPanPauseStillStopsAtTheListsEnd() {
        show(listAt = LIST_END - 40)

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("list").performTrackpadInput {
                moveTo(center)
                panStart()
                panMoveBy(Offset(0f, -60f))
            }
            repeat(10) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.onNodeWithTag("list").performTrackpadInput {
                panMoveBy(Offset(0f, -60f))
                panEnd()
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertEquals(LIST_END, list.value)
        assertEquals("a pause inside one pan must not turn the page", 0, outer.value)
    }

    @Test
    fun aTrackpadPanThatPausesInACustomScrollableIsStillOnePan() {
        var room = 40f
        val custom = ScrollableState { delta -> maxOf(delta, -room).also { room += it } }
        showCustom(custom)

        // The first pan reaches the edge, and the second one starts there.
        composeRule.mainClock.autoAdvance = false
        try {
            repeat(2) { index ->
                composeRule.onNodeWithTag("outer").performTrackpadInput {
                    moveTo(center)
                    panStart()
                    panMoveBy(Offset(0f, -60f))
                }
                repeat(2) {
                    repeat(10) { composeRule.mainClock.advanceTimeByFrame() }
                    composeRule.onNodeWithTag("outer").performTrackpadInput { panMoveBy(Offset(0f, -60f)) }
                }
                composeRule.onNodeWithTag("outer").performTrackpadInput { panEnd() }
                repeat(10) { composeRule.mainClock.advanceTimeByFrame() }
                assertEquals(step * index, outer.value)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    // The pan scrolls the page around the container away from under the cursor, so Compose never tells the container
    // that the pan has ended.
    @Test
    fun aTrackpadPanThatLeavesTheContainerDoesNotKeepPageDownFromTurning() {
        val page = ScrollState(initial = 500)
        show { content ->
            Column(modifier = Modifier.testTag("page").size(300.dp).verticalScroll(page)) {
                Spacer(modifier = Modifier.height(500.dp))
                content()
                Spacer(modifier = Modifier.height(500.dp))
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("item").requestFocus()
        composeRule.waitForIdle()
        composeRule.runOnIdle { list.dispatchRawDelta(LIST_END.toFloat() - list.value) }

        composeRule.onNodeWithTag("page").performTrackpadInput {
            moveTo(Offset(centerX, 20f))
            panStart()
            repeat(3) { panMoveBy(Offset(0f, 60f)) }
            panEnd()
        }
        composeRule.waitForIdle()
        assertTrue("the container must have left the cursor: ${page.value}", page.value < 480)

        repeat(3) { index ->
            composeRule.onNodeWithTag("item").performKeyInput { pressKey(Key.PageDown) }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals(step * (index + 1), outer.value)
        }
    }

    // Pressing Page Down right after a pan leaves the container (before two idle frames elapse) must still turn pages
    // and allow an immediate reversal without keeping pan state alive across the key animation.
    @Test
    fun pageDownRightAfterATrackpadPanLeavesTheContainerTurnsAndAllowsReversal() {
        val page = ScrollState(initial = 500)
        show(listAt = 20) { content ->
            Column(modifier = Modifier.testTag("page").size(300.dp).verticalScroll(page)) {
                Spacer(modifier = Modifier.height(500.dp))
                content()
                Spacer(modifier = Modifier.height(500.dp))
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("item").requestFocus()
        composeRule.waitForIdle()
        composeRule.runOnIdle { list.dispatchRawDelta(20f - list.value) }

        composeRule.mainClock.autoAdvance = false
        try {
            // Pan upward on the list in one move so it hits its top edge (recording Moved) and scrolls the outer page
            // enough for the container to leave the cursor on the next layout pass before PanEnd arrives.
            composeRule.onNodeWithTag("page").performTrackpadInput {
                moveTo(Offset(centerX, 80f))
                panStart()
                panMoveBy(Offset(0f, 120f))
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNodeWithTag("page").performTrackpadInput { panEnd() }
            assertTrue("the container must have left the cursor: ${page.value}", page.value < 420)
            assertEquals(0, list.value)

            // Jump the list to its end and immediately press Page Down before two idle frames elapse.
            composeRule.runOnUiThread { list.dispatchRawDelta(LIST_END.toFloat() - list.value) }
            composeRule.onNodeWithTag("item").performKeyInput { pressKey(Key.PageDown) }
            repeat(5) { composeRule.mainClock.advanceTimeByFrame() }
            assertEquals(step, outer.value)

            // Immediate Page Up must still reverse out of Page Down rather than staying suppressed by pan state.
            composeRule.onNodeWithTag("item").performKeyInput { pressKey(Key.PageUp) }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertTrue("list must scroll back on immediate Page Up: ${list.value}", list.value < LIST_END)
    }

    // The pan moves below the list while something else still scrolls it. The list starts at its end, where one scroll
    // turns one page, and then short of it, where the scroll stops at the end.
    @Test
    fun aTrackpadPanThatMovesMeanwhileDoesNotSplitAnAccessibilityScroll() {
        show()

        listOf(0 to step, 50 to 0).forEach { (distance, turned) ->
            composeRule.runOnIdle {
                outer.dispatchRawDelta(-outer.value.toFloat())
                list.dispatchRawDelta(LIST_END - distance.toFloat() - list.value)
            }
            composeRule.mainClock.autoAdvance = false
            try {
                composeRule.onNodeWithTag("outer").performTrackpadInput {
                    moveTo(Offset(centerX, 280f))
                    panStart()
                    panMoveBy(Offset(-10f, 0f))
                }
                repeat(10) { composeRule.mainClock.advanceTimeByFrame() }
                composeRule.onNodeWithTag("list")
                    .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 200f) }
                repeat(5) {
                    repeat(4) { composeRule.mainClock.advanceTimeByFrame() }
                    composeRule.onNodeWithTag("outer").performTrackpadInput { panMoveBy(Offset(-1f, 0f)) }
                }
                composeRule.onNodeWithTag("outer").performTrackpadInput { panEnd() }
            } finally {
                composeRule.mainClock.autoAdvance = true
            }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals("the list was $distance px from its end", turned, outer.value)
        }
    }

    // Starting a trackpad pan mid-animation must not wipe the running accessibility scroll and split it.
    @Test
    fun aTrackpadPanStartingDuringAnAccessibilityScrollDoesNotSplitIt() {
        show()

        listOf(Offset(-1f, 0f), Offset(0f, -1f)).forEach { panDelta ->
            listOf(0 to step, 50 to 0).forEach { (distance, turned) ->
                composeRule.runOnIdle {
                    outer.dispatchRawDelta(-outer.value.toFloat())
                    list.dispatchRawDelta(LIST_END - distance.toFloat() - list.value)
                }
                composeRule.mainClock.autoAdvance = false
                try {
                    composeRule.onNodeWithTag("list")
                        .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 200f) }
                    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
                    composeRule.onNodeWithTag("outer").performTrackpadInput {
                        moveTo(Offset(centerX, 280f))
                        panStart()
                        panMoveBy(panDelta)
                    }
                    repeat(6) { composeRule.mainClock.advanceTimeByFrame() }
                    composeRule.onNodeWithTag("outer").performTrackpadInput { panEnd() }
                } finally {
                    composeRule.mainClock.autoAdvance = true
                }
                composeRule.waitForIdle()
                assertEquals(LIST_END, list.value)
                assertEquals("panDelta=$panDelta, list was $distance px from its end", turned, outer.value)
            }
        }
    }

    // An accessibility scroll whose first frame runs while a horizontal trackpad pan is actively moving must not split
    // once the pan pauses.
    @Test
    fun aTrackpadPanMovingWhenAnAccessibilityScrollStartsDoesNotSplitIt() {
        show()

        listOf(0 to step, 50 to 0).forEach { (distance, turned) ->
            composeRule.runOnIdle {
                outer.dispatchRawDelta(-outer.value.toFloat())
                list.dispatchRawDelta(LIST_END - distance.toFloat() - list.value)
            }
            composeRule.mainClock.autoAdvance = false
            try {
                composeRule.onNodeWithTag("outer").performTrackpadInput {
                    moveTo(Offset(centerX, 280f))
                    panStart()
                }
                composeRule.onNodeWithTag("list")
                    .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 200f) }
                // Move the pan after ScrollBy registers its frame callback so the first scroll frame runs while pan is
                // Moving, before panJob transitions it to Resting on the same frame.
                composeRule.onNodeWithTag("outer").performTrackpadInput { panMoveBy(Offset(-10f, 0f)) }
                repeat(20) { composeRule.mainClock.advanceTimeByFrame() }
                composeRule.onNodeWithTag("outer").performTrackpadInput { panEnd() }
            } finally {
                composeRule.mainClock.autoAdvance = true
            }
            composeRule.waitForIdle()
            assertEquals(LIST_END, list.value)
            assertEquals("the list was $distance px from its end", turned, outer.value)
        }
    }

    // A trackpad pan that moved during an accessibility scroll has not scrolled vertically itself, so moving it
    // vertically after the accessibility scroll settles still turns a page.
    @Test
    fun aTrackpadPanThatMovedDuringAnAccessibilityScrollStillTurnsAfterItSettles() {
        show()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("list").performTrackpadInput {
                moveTo(center)
                panStart()
                panMoveBy(Offset(-10f, 0f))
            }
            repeat(10) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.onNodeWithTag("list")
                .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 200f) }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            composeRule.onNodeWithTag("outer").performTrackpadInput {
                moveTo(Offset(centerX, 280f))
                panMoveBy(Offset(0f, -1f))
            }
            repeat(40) { composeRule.mainClock.advanceTimeByFrame() }
            assertEquals(step, outer.value)

            composeRule.onNodeWithTag("list").performTrackpadInput {
                moveTo(center)
                panMoveBy(Offset(0f, -60f))
                panEnd()
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertEquals(step * 2, outer.value)
    }

    // Two back-to-back vertical pans on a custom scrollable (without waiting for the settle window between them)
    // must each turn one page.
    @Test
    fun immediateBackToBackTrackpadPansEachTurnOnePage() {
        val custom = ScrollableState { 0f }
        showCustom(custom)

        composeRule.mainClock.autoAdvance = false
        try {
            repeat(2) { index ->
                composeRule.onNodeWithTag("outer").performTrackpadInput {
                    moveTo(center)
                    panStart()
                    panMoveBy(Offset(0f, -60f))
                    panEnd()
                }
                composeRule.mainClock.advanceTimeByFrame()
                assertEquals(step * (index + 1), outer.value)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    // The pan moves on every frame, so the scroll before it never gets a pause to settle in.
    @Test
    fun aTrackpadPanRightAfterAnAccessibilityScrollTurnsItsOwnPage() {
        showCustom(ScrollableState { 0f })

        listOf(1, 2, 5).forEach { frames ->
            listOf(-60f to step * 3, 60f to step).forEach { (panY, expected) ->
                composeRule.runOnIdle { outer.dispatchRawDelta(step - outer.value.toFloat()) }
                composeRule.mainClock.autoAdvance = false
                try {
                    composeRule.onNodeWithTag("custom")
                        .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, -200f) }
                    repeat(frames + 1) { composeRule.mainClock.advanceTimeByFrame() }
                    assertEquals("the accessibility scroll's page", step * 2, outer.value)
                    composeRule.onNodeWithTag("outer").performTrackpadInput {
                        moveTo(center, delayMillis = 0)
                        panStart()
                        repeat(20) { panMoveBy(Offset(0f, panY), delayMillis = 16) }
                        panEnd()
                    }
                } finally {
                    composeRule.mainClock.autoAdvance = true
                }
                composeRule.waitForIdle()
                assertEquals("a pan by $panY, $frames frames later", expected, outer.value)
            }
        }
    }

    // Both scroll the same way, but the pan is still a scroll of its own, also once it pauses.
    @Test
    fun aTrackpadPanThatPausesRightAfterAnAccessibilityScrollIsStillOnePan() {
        var room = 40f
        showCustom(ScrollableState { delta -> maxOf(delta, -room).also { room += it } })

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("custom")
                .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, -20f) }
            // The scroll takes a few frames. One that never arrives fails the test, where it would hang it.
            repeat(ACCESSIBILITY_SCROLL_FRAMES) { if (room > 20.5f) composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the accessibility scroll arrived, with $room left", room <= 20.5f)
            repeat(2) {
                composeRule.onNodeWithTag("outer").performTrackpadInput {
                    if (it == 0) {
                        moveTo(center, delayMillis = 0)
                        panStart()
                    }
                    panMoveBy(Offset(0f, -60f), delayMillis = 0)
                }
                repeat(10) { composeRule.mainClock.advanceTimeByFrame() }
                assertEquals("the pan scrolled to the edge first", 0f, room)
                assertEquals("after ${it + 1} moves", 0, outer.value)
            }
            composeRule.onNodeWithTag("outer").performTrackpadInput { panEnd() }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(0, outer.value)
    }

    @Test
    fun aSecondFingersTinyVerticalTapDoesNotReleaseTheSwipe() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
            // A tiny 2px vertical wobble tap by a second finger must not mark the swipe as released.
            down(pointerId = 2, position = Offset(20f, 290f))
            updatePointerBy(pointerId = 2, delta = Offset(0f, 2f))
            move()
            up(pointerId = 2)
            // Releasing the horizontal row after a pause produces a zero-velocity onPreFling.
            down(pointerId = 3, position = Offset(280f, 30f))
            repeat(4) {
                updatePointerBy(pointerId = 3, delta = Offset(-50f, 0f))
                move(delayMillis = 10)
            }
            advanceEventTime(500)
            up(pointerId = 3)
        }
        composeRule.waitForIdle()
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // A resting finger is never quite still, and its noise mustn't add up to a swipe.
    @Test
    fun aSecondFingerThatTremblesDoesNotReleaseTheSwipe() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
            down(pointerId = 2, position = Offset(20f, 290f))
            repeat(40) { index ->
                updatePointerBy(pointerId = 2, delta = Offset(0f, if (index % 2 == 0) 1f else -1f))
                move()
            }
            up(pointerId = 2)
            down(pointerId = 3, position = Offset(280f, 30f))
            repeat(4) {
                updatePointerBy(pointerId = 3, delta = Offset(-50f, 0f))
                move(delayMillis = 10)
            }
            advanceEventTime(500)
            up(pointerId = 3)
        }
        composeRule.waitForIdle()
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // Once the horizontal row has the second finger, reversing it with vertical drift must not release the first.
    @Test
    fun aSecondFingerOnTheRowThatReversesWithVerticalDriftDoesNotReleaseTheSwipe() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
            down(pointerId = 2, position = Offset(280f, 30f))
            repeat(2) {
                updatePointerBy(pointerId = 2, delta = Offset(-30f, 0f))
                move(delayMillis = 10)
            }
            repeat(2) {
                updatePointerBy(pointerId = 2, delta = Offset(30f, 40f))
                move(delayMillis = 10)
            }
            advanceEventTime(500)
            up(pointerId = 2)
        }
        composeRule.waitForIdle()
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // A horizontal row ignores vertical movement before locking, so starting vertically on the row or sliding on empty
    // space must not release the first finger's swipe.
    @Test
    fun aSecondFingerStartingVerticallyOnTheRowOrEmptySpaceDoesNotReleaseTheSwipe() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
            // Starts vertically on empty space, unconsumed by any scrollable.
            down(pointerId = 2, position = Offset(20f, 290f))
            updatePointerBy(pointerId = 2, delta = Offset(0f, -25f))
            move()
            up(pointerId = 2)
            // Starts vertically on the horizontal row, then drags sideways and pauses before lifting.
            down(pointerId = 3, position = Offset(280f, 30f))
            updatePointerBy(pointerId = 3, delta = Offset(0f, 20f))
            move(delayMillis = 10)
            repeat(2) {
                updatePointerBy(pointerId = 3, delta = Offset(-50f, 0f))
                move(delayMillis = 10)
            }
            advanceEventTime(500)
            up(pointerId = 3)
        }
        composeRule.waitForIdle()
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // Catching an already-flinging row consumes the move below touch slop, and must still count as the row's finger.
    @Test
    fun aSecondFingerCatchingAFlingingRowWithVerticalDriftDoesNotReleaseTheSwipe() {
        show()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 1, position = Offset(150f, 240f))
                repeat(6) {
                    updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                    move()
                }
                down(pointerId = 2, position = Offset(280f, 30f))
                repeat(4) {
                    updatePointerBy(pointerId = 2, delta = Offset(-60f, 0f))
                    move(delayMillis = 10)
                }
                up(pointerId = 2)
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 3, position = Offset(280f, 30f))
                updatePointerBy(pointerId = 3, delta = Offset(-5f, 0f))
                move(delayMillis = 10)
                repeat(2) {
                    updatePointerBy(pointerId = 3, delta = Offset(0f, 30f))
                    move(delayMillis = 10)
                }
                advanceEventTime(500)
                up(pointerId = 3)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // A row that a finger catches takes every move of it, also one straight down that doesn't scroll the row.
    @Test
    fun aSecondFingerThatOnlyWobblesOnAGlidingRowDoesNotReleaseTheSwipe() {
        show()

        composeRule.mainClock.autoAdvance = false
        try {
            holdSwipe()
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 2, position = Offset(280f, 30f))
                repeat(4) {
                    updatePointerBy(pointerId = 2, delta = Offset(-60f, 0f))
                    move(delayMillis = 10)
                }
                up(pointerId = 2)
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the row must glide", row.isScrollInProgress)
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 3, position = Offset(280f, 30f))
                updatePointerBy(pointerId = 3, delta = Offset(0f, 2f))
                move(delayMillis = 10)
                advanceEventTime(500)
                up(pointerId = 3)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // A list that a finger catches takes a sideways wobble too, but it's still the list's finger.
    @Test
    fun aSwipeThatCatchesTheGlidingListTurnsThePageWhileAnotherFingerRests() {
        show(listAt = 100)

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 2, position = Offset(20f, 290f))
                down(pointerId = 1, position = Offset(150f, 240f))
                repeat(4) {
                    updatePointerBy(pointerId = 1, delta = Offset(0f, -30f))
                    move(delayMillis = 10)
                }
                up(pointerId = 1)
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must glide", list.isScrollInProgress)
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 1, position = Offset(150f, 240f))
                updatePointerBy(pointerId = 1, delta = Offset(-2f, -1f))
                move(delayMillis = 10)
            }
            composeRule.runOnUiThread { list.dispatchRawDelta(LIST_END.toFloat() - list.value) }
            composeRule.onNodeWithTag("outer").performTouchInput {
                repeat(6) {
                    updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                    move(delayMillis = 10)
                }
                up(pointerId = 1)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertEquals(LIST_END, list.value)
        assertEquals(step, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // Only one of the fingers pulls the list, but both move alike, or the other one as far as the list scrolls once the
    // first move passed touch slop.
    @Test
    fun aSwipeTurnsThePageWhileAnotherFingerMovesAlongNextToTheList() {
        show()
        var touchSlop = 0f

        listOf(Offset(20f, 290f), Offset(280f, 30f)).forEach { besideTheList ->
            listOf(true, false).forEach { isOneMove ->
                composeRule.runOnIdle { outer.dispatchRawDelta(-outer.value.toFloat()) }
                composeRule.onNodeWithTag("outer").performTouchInput {
                    touchSlop = viewConfiguration.touchSlop
                    down(pointerId = 1, position = Offset(150f, 200f))
                    down(pointerId = 2, position = besideTheList)
                    repeat(if (isOneMove) 1 else 6) {
                        val pull = if (isOneMove) 60f else 25f
                        updatePointerBy(pointerId = 1, delta = Offset(0f, -pull))
                        updatePointerBy(pointerId = 2, delta = Offset(0f, if (isOneMove) touchSlop - pull else -pull))
                        move(delayMillis = 10)
                    }
                    up(pointerId = 1)
                }
                composeRule.waitForIdle()
                assertEquals("another finger at $besideTheList, in one move: $isOneMove", step, outer.value)

                composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
                composeRule.waitForIdle()
                assertEquals("after both lifted", step, outer.value)
            }
        }
    }

    // The row leaves the second finger's vertical move alone, although the list scrolls exactly that far with the first.
    @Test
    fun aRowSwipeThatFirstMovedAlongWithTheListDoesNotReleaseTheSwipe() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 200f))
            down(pointerId = 2, position = Offset(280f, 35f))
            updatePointerBy(pointerId = 1, delta = Offset(0f, -viewConfiguration.touchSlop - 22f))
            updatePointerBy(pointerId = 2, delta = Offset(0f, -22f))
            move(delayMillis = 10)
            repeat(4) {
                updatePointerBy(pointerId = 2, delta = Offset(-50f, 0f))
                move(delayMillis = 10)
            }
            advanceEventTime(500)
            up(pointerId = 2)
        }
        composeRule.waitForIdle()
        assertTrue("the row must have moved", row.value > 0)
        assertEquals("the first finger still holds the page", 0, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // A button takes the lift of a tap, and an item that was pressed long takes every move after that, but neither of
    // them scrolls.
    @Test
    fun aSecondFingerThatTapsOrPressesLongDoesNotReleaseTheSwipe() {
        var clicks = 0
        var longPresses = 0
        show(
            belowTheList = {
                Box(
                    modifier = Modifier
                        .size(width = 100.dp, height = 40.dp)
                        .combinedClickable(onLongClick = { longPresses++ }) { clicks++ },
                )
            },
        )
        holdSwipe()

        listOf(50L, 1000L).forEach { pressMillis ->
            composeRule.onNodeWithTag("outer").performTouchInput { down(pointerId = 2, position = Offset(50f, 280f)) }
            composeRule.mainClock.advanceTimeBy(pressMillis)
            composeRule.onNodeWithTag("outer").performTouchInput {
                updatePointerBy(pointerId = 2, delta = Offset(0f, 2f))
                if (pressMillis > 500) move()
                up(pointerId = 2)
                // Releasing the horizontal row after a pause produces a zero-velocity onPreFling.
                down(pointerId = 3, position = Offset(280f, 30f))
                repeat(4) {
                    updatePointerBy(pointerId = 3, delta = Offset(-50f, 0f))
                    move(delayMillis = 10)
                }
                advanceEventTime(500)
                up(pointerId = 3)
            }
            composeRule.waitForIdle()
            assertEquals("the first finger still holds the page after $pressMillis ms", 0, outer.value)
        }
        assertEquals("taps", 1, clicks)
        assertEquals("long presses", 1, longPresses)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 1) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    @Test
    fun aSlowSwipeWithSidewaysNoiseTurnsThePageWhileAnotherFingerRests() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 2, position = Offset(20f, 290f))
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(60) { index ->
                updatePointerBy(pointerId = 1, delta = Offset(if (index % 2 == 0) 3f else -3f, -2.5f))
                move()
            }
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    // A list doesn't care how far a finger moves sideways before it takes it.
    @Test
    fun aNestedSwipeThatSetsOffSidewaysTurnsThePageWhileAnotherFingerRests() {
        show()

        composeRule.onNodeWithTag("outer").performTouchInput { down(pointerId = 2, position = Offset(20f, 290f)) }
        listOf(Offset(-25f, 0f), Offset(20f, -15f), Offset(30f, -20f)).forEach { start ->
            composeRule.runOnIdle { outer.dispatchRawDelta(-outer.value.toFloat()) }
            composeRule.onNodeWithTag("outer").performTouchInput {
                down(pointerId = 1, position = Offset(150f, 240f))
                updatePointerBy(pointerId = 1, delta = start)
                move()
                repeat(6) {
                    updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                    move()
                }
                up(pointerId = 1)
            }
            composeRule.waitForIdle()
            assertEquals("after setting off by $start", step, outer.value)
        }

        // A shorter vertical pull after a wider sideways start still crosses vertical touch slop and spills past it.
        composeRule.runOnIdle { outer.dispatchRawDelta(-outer.value.toFloat()) }
        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            updatePointerBy(pointerId = 1, delta = Offset(-50f, 0f))
            move()
            updatePointerBy(pointerId = 1, delta = Offset(0f, -45f))
            move()
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertEquals("wider sideways start than vertical pull", step, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
    }

    @Test
    fun aNestedSwipeThatReversesWhileAnotherFingerRestsStillTurnsThePage() {
        show(listAt = LIST_END - 60)

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 2, position = Offset(20f, 290f))
            down(pointerId = 1, position = Offset(150f, 180f))
            // Scroll slightly backward, then reverse forward past the end with enough horizontal drift that net
            // |dy| < |dx|, while the initial vertical travel crosses touch slop first.
            repeat(3) {
                updatePointerBy(pointerId = 1, delta = Offset(15f, 30f))
                move()
            }
            repeat(5) {
                updatePointerBy(pointerId = 1, delta = Offset(10f, -35f))
                move()
            }
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
    }

    // Once the list has the finger, it scrolls on however far the finger drifts sideways.
    @Test
    fun aNestedSwipeThatDriftsFartherSidewaysAfterItReversesStillTurnsThePage() {
        show(listAt = LIST_END - 60)

        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 2, position = Offset(20f, 290f))
            down(pointerId = 1, position = Offset(30f, 180f))
            repeat(3) {
                updatePointerBy(pointerId = 1, delta = Offset(15f, 30f))
                move()
            }
            repeat(5) {
                updatePointerBy(pointerId = 1, delta = Offset(30f, -35f))
                move()
            }
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)

        composeRule.onNodeWithTag("outer").performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
        assertEquals(step, outer.value)
    }

    private fun show(
        listAt: Int = LIST_END,
        belowTheList: @Composable () -> Unit = {},
        around: @Composable (content: @Composable () -> Unit) -> Unit = { content -> content() },
    ) {
        list = ScrollState(initial = listAt)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme { around { Container(belowTheList) } }
        }
        composeRule.runOnIdle { assertEquals("the end of the list", LIST_END, list.maxValue) }
    }

    @Composable
    private fun Container(belowTheList: @Composable () -> Unit) {
        Column(
            modifier = Modifier
                .size(width = 300.dp, height = 300.dp)
                .testTag("outer")
                .risoVerticalScroll(state = outer, paging = RisoPaging(overlap = 0.dp)),
        ) {
            Row(modifier = Modifier.testTag("row").fillMaxWidth().height(60.dp).horizontalScroll(row)) {
                Spacer(modifier = Modifier.width(6000.dp).height(60.dp))
            }
            Column(modifier = Modifier.testTag("list").fillMaxWidth().height(200.dp).verticalScroll(list)) {
                Spacer(modifier = Modifier.height(700.dp))
                Box(modifier = Modifier.size(20.dp).testTag("item").focusable())
                Spacer(modifier = Modifier.height(80.dp))
            }
            belowTheList()
            Spacer(modifier = Modifier.height(2000.dp))
        }
    }

    // Compose's lists stop reporting a pan once they are at their edge, but a custom scrollable goes on with what is
    // left over.
    private fun showCustom(custom: ScrollableState) {
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(300.dp)
                        .testTag("outer")
                        .risoVerticalScroll(state = outer, paging = RisoPaging(overlap = 0.dp)),
                ) {
                    Spacer(
                        modifier = Modifier
                            .testTag("custom")
                            .fillMaxWidth()
                            .height(2000.dp)
                            .scrollable(custom, Orientation.Vertical),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    // The first finger pulls the list past its end and stays down.
    private fun holdSwipe() {
        composeRule.onNodeWithTag("outer").performTouchInput {
            down(pointerId = 1, position = Offset(150f, 240f))
            repeat(6) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, -25f))
                move()
            }
        }
    }

    private fun swipeList(moves: TouchInjectionScope.() -> Unit) {
        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(centerX, 180f))
            moves()
        }
        composeRule.waitForIdle()
    }

    private fun TouchInjectionScope.flickSideways() {
        down(Offset(280f, centerY))
        repeat(4) { moveBy(Offset(-60f, 0f), delayMillis = 10) }
        up()
    }
}
