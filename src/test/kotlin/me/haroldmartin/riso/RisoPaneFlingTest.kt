package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Two flings at once in a pane that follows the finger. With the pane's padding a page is 336dp tall.
@RunWith(AndroidJUnit4::class)
class RisoPaneFlingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = RisoScaffoldPagingState()
    private val turns = mutableListOf<Pair<Int, Int>>()
    private val list = ScrollState(initial = 350)
    private val row = ScrollState(initial = 0)
    private val otherList = ScrollState(initial = 0)

    @Test
    fun aRowFlickAfterAPageMoveDoesNotFreeTheListsGlide() {
        show {
            Spacer(modifier = Modifier.height(440.dp))
            List(tag = "list", state = list, height = 200.dp)
            Spacer(modifier = Modifier.height(200.dp))
            WideRow()
        }

        flickThePageMoveAndFlickAgain { onNode("row").performTouchInput { flickSideways() } }

        assertEquals("the list must have glided to its top", 0, list.value)
        assertEquals(listOf(2 to 3), turns)
        assertEquals(3, state.primary.page?.number)
    }

    @Test
    fun aSecondListFlickAfterAPageMoveDoesNotFreeTheFirstListsGlide() {
        show {
            Spacer(modifier = Modifier.height(440.dp))
            List(tag = "list", state = list, height = 200.dp)
            Spacer(modifier = Modifier.height(200.dp))
            List(tag = "other", state = otherList, height = 200.dp)
        }

        flickThePageMoveAndFlickAgain {
            onNode("other").performTouchInput {
                down(Offset(centerX, 150f))
                repeat(5) { moveBy(Offset(0f, -25f), delayMillis = 10) }
                up()
            }
        }

        assertEquals("the first list must have glided to its top", 0, list.value)
        assertTrue("the second list must have scrolled", otherList.value > 0)
        assertEquals(listOf(2 to 3), turns)
        assertEquals(3, state.primary.page?.number)
    }

    @Test
    fun aSwipeAndAPageMoveWhileARowGlidesAreTwoTurns() {
        show {
            Spacer(modifier = Modifier.height(440.dp))
            WideRow()
        }

        composeRule.mainClock.autoAdvance = false
        try {
            onNode("row").performTouchInput { flickSideways() }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            onNode("scaffold").performTouchInput {
                down(Offset(centerX, 340f))
                repeat(5) { moveBy(Offset(0f, -50f), delayMillis = 10) }
                up()
            }
            repeat(4) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the row must still glide", row.isScrollInProgress)
            state.primary.nextPage()
            repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the row must still glide after the move", row.isScrollInProgress)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertEquals(listOf(2 to 3, 3 to 4), turns)
    }

    // A row that stops while a finger holds the pane between two pages hasn't settled the pane.
    @Test
    fun aRowThatStopsDuringADragIsNotATurn() {
        show {
            Spacer(modifier = Modifier.height(440.dp))
            WideRow()
        }

        composeRule.mainClock.autoAdvance = false
        try {
            onNode("row").performTouchInput { flickSideways() }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            onNode("scaffold").performTouchInput {
                down(Offset(centerX, 60f))
                repeat(5) { moveBy(Offset(0f, 40f), delayMillis = 10) }
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertTrue("the row must have stopped", !row.isScrollInProgress)
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.waitForIdle()
        onNode("scaffold").performTouchInput {
            advanceEventTime(500)
            up()
        }
        composeRule.waitForIdle()

        assertTrue("one turn at most: $turns", turns.size <= 1)
        assertEquals(state.primary.page?.number, turns.lastOrNull()?.second ?: 2)
    }

    // A row that stops while a finger holds a nested vertical list spilling into the pane must not mark the drag done.
    @Test
    fun aRowThatStopsDuringANestedListSpillDoesNotReportAnExtraTurn() {
        show {
            Spacer(modifier = Modifier.height(340.dp))
            WideRow()
            List(tag = "list", state = ScrollState(initial = 0), height = 200.dp)
        }

        composeRule.mainClock.autoAdvance = false
        try {
            onNode("row").performTouchInput { flickSideways() }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the row must glide", row.isScrollInProgress)
            onNode("list").performTouchInput {
                down(Offset(centerX, 20f))
                repeat(5) { moveBy(Offset(0f, 30f), delayMillis = 10) }
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        assertTrue("the row must have stopped", !row.isScrollInProgress)
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.waitForIdle()
        onNode("list").performTouchInput {
            advanceEventTime(500)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf(2 to 3), turns)
        assertEquals(3, state.primary.page?.number)
    }

    private fun flickThePageMoveAndFlickAgain(flick: () -> Unit) {
        composeRule.mainClock.autoAdvance = false
        try {
            onNode("list").performTouchInput {
                down(Offset(centerX, 20f))
                repeat(5) { moveBy(Offset(0f, 25f), delayMillis = 10) }
                up()
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must have room left", list.isScrollInProgress && list.canScrollBackward)
            state.primary.nextPage()
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must still have room left", list.isScrollInProgress && list.canScrollBackward)
            flick()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        Column {
                            content()
                            Spacer(modifier = Modifier.height(2000.dp))
                        }
                    },
                    modifier = Modifier.size(width = 300.dp, height = 400.dp).testTag("scaffold"),
                    layoutMode = RisoLayoutMode.SinglePane,
                    paging = RisoPaging(overlap = 0.dp, swipeMode = RisoPageSwipeMode.FollowFinger),
                    pageButtons = false,
                    pagingState = state,
                    onPageTurn = { turn -> turns += turn.previousPage to turn.currentPage },
                )
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
    }

    @Composable
    private fun List(tag: String, state: ScrollState, height: Dp) {
        Column(modifier = Modifier.testTag(tag).fillMaxWidth().height(height).verticalScroll(state)) {
            Spacer(modifier = Modifier.height(6000.dp))
        }
    }

    @Composable
    private fun WideRow() {
        Row(modifier = Modifier.testTag("row").fillMaxWidth().height(100.dp).horizontalScroll(row)) {
            Spacer(modifier = Modifier.width(9000.dp).height(100.dp))
        }
    }

    private fun onNode(tag: String) = composeRule.onNodeWithTag(tag)

    private fun TouchInjectionScope.flickSideways() {
        down(Offset(280f, centerY))
        repeat(4) { moveBy(Offset(-60f, 0f), delayMillis = 10) }
        up()
    }
}
