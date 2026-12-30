package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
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

    // Compose's lists stop reporting a pan once they are at their edge, but a custom scrollable goes on with what is
    // left over.
    @Test
    fun aTrackpadPanThatPausesInACustomScrollableIsStillOnePan() {
        var room = 40f
        val custom = ScrollableState { delta -> maxOf(delta, -room).also { room += it } }
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(300.dp)
                        .testTag("outer")
                        .risoVerticalScroll(state = outer, paging = RisoPaging(overlap = 0.dp)),
                ) {
                    Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp).scrollable(custom, Orientation.Vertical))
                }
            }
        }
        composeRule.waitForIdle()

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
        around: @Composable (content: @Composable () -> Unit) -> Unit = { content -> content() },
    ) {
        list = ScrollState(initial = listAt)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme { around { Container() } }
        }
        composeRule.runOnIdle { assertEquals("the end of the list", LIST_END, list.maxValue) }
    }

    @Composable
    private fun Container() {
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
            Spacer(modifier = Modifier.height(2000.dp))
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
