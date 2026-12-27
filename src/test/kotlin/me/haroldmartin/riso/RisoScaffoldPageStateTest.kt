package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.awaitCancellation

@RunWith(AndroidJUnit4::class)
class RisoScaffoldPageStateTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = RisoScaffoldPagingState()
    private val turns = mutableListOf<RisoPageTurn>()
    private var layout by mutableStateOf(RisoLayoutMode.TwoPane)
    private var contentHeight: Dp by mutableStateOf(3000.dp)
    private var isScrolling by mutableStateOf(true)
    private var isNestedShown by mutableStateOf(true)

    @Test
    fun turnsEachPaneOnItsOwnAndRestoresAHiddenOneWithoutATurn() {
        showScaffold()
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(1, state.secondary.page?.number)
            state.primary.previousPage()
            repeat(2) { state.primary.nextPage() }
            state.secondary.nextPage()
        }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(2, state.secondary.page?.number)
            assertEquals(
                listOf(
                    RisoPageTurn(pane = RisoPane.Primary, previousPage = 1, currentPage = 2),
                    RisoPageTurn(pane = RisoPane.Primary, previousPage = 2, currentPage = 3),
                ),
                turns.filter { it.pane == RisoPane.Primary },
            )
            assertEquals(
                listOf(RisoPageTurn(pane = RisoPane.Secondary, previousPage = 1, currentPage = 2)),
                turns.filter { it.pane == RisoPane.Secondary },
            )
            layout = RisoLayoutMode.SinglePane
        }
        composeRule.runOnIdle {
            assertNull(state.secondary.page)
            assertEquals(false, state.secondary.hasNext)
            layout = RisoLayoutMode.TwoPane
        }
        composeRule.runOnIdle {
            assertEquals(2, state.secondary.page?.number)
            assertEquals(3, turns.size)
        }
    }

    @Test
    fun buttonsAndSwipesReportTheTurnToo() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNodeWithContentDescription("Next page").performClick()
        composeRule.runOnIdle { assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage }) }

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(center.x, 300f))
            moveTo(Offset(center.x, 40f), delayMillis = 50)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(listOf(1 to 2, 2 to 3), turns.map { it.previousPage to it.currentPage })
            assertEquals(3, state.primary.page?.number)
        }
    }

    @Test
    fun scrollingWithoutADragReportsTheTurnOnce() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val pane = composeRule.onNode(hasScrollAction())

        // What TalkBack does.
        pane.performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 400f) }
        composeRule.runOnIdle { assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage }) }

        pane.performMouseInput {
            moveTo(center)
            scroll(delta = 20f)
        }
        composeRule.runOnIdle {
            assertEquals(2, turns.size)
            assertEquals(2, turns.last().previousPage)
            assertEquals(state.primary.page?.number, turns.last().currentPage)
        }
    }

    // A cancelled drag, such as one the system takes for a gesture, still leaves the pane on the page it reached.
    @Test
    fun aCancelledDragReportsThePageItReached() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(center.x, 290f))
            repeat(4) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput { cancel() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A window that resizes takes the drag away, and the sizes it leaves can put the pane on another page.
    @Test
    fun aDragCancelledByAResizeIsNotATurn() {
        var height by mutableStateOf(240.dp)
        composeRule.setContent { Scaffold(modifier = Modifier.size(width = 300.dp, height = height)) }
        composeRule.runOnIdle { repeat(2) { state.primary.nextPage() } }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            turns.clear()
        }

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(center)
            repeat(2) { moveBy(Offset(0f, -10f), delayMillis = 50) }
        }
        composeRule.runOnIdle { height = 460.dp }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput { cancel() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // A cancelled drag during a resize to a larger step snaps cleanly without reporting a false turn.
    @Test
    fun aDragCancelledByAResizeToALargerStepIsNotATurn() {
        // 32dp vertical screenPadding on each side leaves a 200dp viewport, resizing to 380dp where snap(200) is 380.
        var height by mutableStateOf(264.dp)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            )
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(center)
            repeat(2) { moveBy(Offset(0f, -12f), delayMillis = 50) }
        }
        composeRule.runOnIdle { height = 444.dp }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput { cancel() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // The keyboard resizes a pane over several frames, and one of them can come between the snap and the report.
    @Test
    fun aDragReleasedWhileThePaneIsStillResizingIsNotATurn() {
        var height by mutableStateOf(444.dp)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            )
        }
        val scaffold = composeRule.onNodeWithTag("scaffold")
        // The pane is 64dp lower than the scaffold. The second case ends at the height it started with, so the pane
        // settles at the size it had before the drag.
        for ((page, sizes) in listOf(2 to listOf(292.dp, 280.dp), 3 to listOf(292.dp, 444.dp))) {
            for (delta in listOf(-10f, 10f)) {
                height = 444.dp
                composeRule.runOnIdle { repeat(9) { state.primary.previousPage() } }
                composeRule.runOnIdle { repeat(page - 1) { state.primary.nextPage() } }
                composeRule.runOnIdle {
                    assertEquals(page, state.primary.page?.number)
                    turns.clear()
                }

                composeRule.mainClock.autoAdvance = false
                try {
                    scaffold.performTouchInput {
                        down(center)
                        repeat(3) { moveBy(Offset(0f, delta), delayMillis = 50) }
                        advanceEventTime(300)
                    }
                    height = sizes.first()
                    composeRule.waitForIdle()
                    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
                    // The pane snaps at once, but settles a frame later, which is when it gets the next height.
                    height = sizes.last()
                    composeRule.waitForIdle()
                    scaffold.performTouchInput { up() }
                    composeRule.waitForIdle()
                    composeRule.mainClock.advanceTimeByFrame()
                } finally {
                    composeRule.mainClock.autoAdvance = true
                }

                composeRule.runOnIdle {
                    assertEquals("page $page, $sizes, $delta", emptyList<RisoPageTurn>(), turns)
                }
            }
        }
    }

    // A key can't move a pane that a finger holds, so it mustn't take the drag's page turn away either.
    @Test
    fun aMoveRefusedDuringADragLeavesTheDragsTurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val scaffold = composeRule.onNodeWithTag("scaffold")

        scaffold.performTouchInput {
            down(Offset(center.x, 290f))
            repeat(3) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.runOnIdle {
            state.primary.nextPage()
            contentHeight = 4000.dp
        }
        composeRule.runOnIdle { assertEquals(emptyList<RisoPageTurn>(), turns) }
        scaffold.performTouchInput {
            advanceEventTime(300)
            up()
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A drag that really turns the page still reports the turn even when the pane resizes again before settling.
    @Test
    fun aRealDragReleasedWhileThePaneIsStillResizingStillReportsTheTurn() {
        var height by mutableStateOf(444.dp)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            )
        }
        val scaffold = composeRule.onNodeWithTag("scaffold")
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            turns.clear()
        }

        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                down(Offset(center.x, 320f))
                repeat(4) { moveBy(Offset(0f, -60f), delayMillis = 50) }
                advanceEventTime(300)
            }
            height = 292.dp
            composeRule.waitForIdle()
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            height = 280.dp
            composeRule.waitForIdle()
            scaffold.performTouchInput { up() }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // Holding a nested scrollable that spills into the pane must also refuse a key or button move and keep the turn.
    @Test
    fun aMoveRefusedDuringANestedDragLeavesTheDragsTurn() {
        showNestedScroll()

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(topCenter)
            repeat(5) { moveBy(Offset(0f, 60f), delayMillis = 100) }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertEquals(emptyList<RisoPageTurn>(), turns) }
        composeRule.onNodeWithTag("nested").performTouchInput {
            advanceEventTime(500)
            up()
        }

        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(listOf(2 to 1), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A move right after a drag lifted during a resize must settle the drag's turn first instead of dropping it.
    @Test
    fun aMoveRightAfterAResizedDragKeepsBothTurns() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val scaffold = composeRule.onNodeWithTag("scaffold")

        scaffold.performTouchInput {
            down(Offset(center.x, 290f))
            repeat(3) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.runOnIdle { contentHeight = 4000.dp }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                advanceEventTime(300)
                up()
            }
            Snapshot.sendApplyNotifications()
            composeRule.mainClock.advanceTimeBy(milliseconds = 1, ignoreFrameDuration = true)
            assertEquals(1, state.primary.page?.number)
            state.primary.nextPage()
            composeRule.mainClock.advanceTimeBy(milliseconds = 1, ignoreFrameDuration = true)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(1 to 2, 2 to 3), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A finger lifts before the drag's fling snaps the pane. A key handled in between must not report the page the pane
    // is on for that moment.
    @Test
    fun aMoveBetweenALiftAndItsFlingReportsNoTurn() {
        showNestedScroll(
            modifier = Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.type == PointerEventType.Release) state.primary.nextPage()
                    }
                }
            },
        )

        // The first drag scrolls the pane itself, the second one a scrollable in it that can't scroll further.
        for ((tag, top) in listOf("scaffold" to 60f, "nested" to 10f)) {
            composeRule.onNodeWithTag(tag).performTouchInput {
                down(Offset(x = centerX, y = top))
                repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
                advanceEventTime(500)
                up()
            }

            composeRule.runOnIdle {
                assertEquals(tag, 2, state.primary.page?.number)
                assertEquals(tag, emptyList<RisoPageTurn>(), turns)
            }
        }
    }

    // A finger that only scrolls a list in the pane doesn't hold the pane, so a key still turns its page.
    @Test
    fun aMoveDuringADragThatLeavesThePaneAloneTurnsThePage() {
        showNestedScroll()

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, -30f), delayMillis = 100) }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
        }
        composeRule.onNodeWithTag("nested").performTouchInput {
            advanceEventTime(500)
            up()
        }

        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(1, turns.size)
        }
    }

    // Stopping a fling takes a finger, and one that then rests there isn't dragging.
    @Test
    fun aMoveUnderAFingerThatStoppedAFlingTurnsThePage() {
        showNestedScroll()
        val nested = composeRule.onNodeWithTag("nested")

        composeRule.mainClock.autoAdvance = false
        try {
            nested.performTouchInput {
                down(bottomCenter - Offset(x = 0f, y = 20f))
                repeat(5) { moveBy(Offset(0f, -40f), delayMillis = 10) }
                up()
            }
            repeat(6) { composeRule.mainClock.advanceTimeByFrame() }
            nested.performTouchInput { down(center) }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
        }
        nested.performTouchInput { up() }

        composeRule.runOnIdle { assertEquals(1, turns.size) }
    }

    // A finger can come down again before the last drag's turn is reported. A move then reports both turns.
    @Test
    fun aMoveUnderAFingerThatFollowsADragKeepsBothTurns() {
        showNestedScroll()
        val nested = composeRule.onNodeWithTag("nested")

        nested.performTouchInput {
            down(topCenter)
            repeat(5) { moveBy(Offset(0f, 60f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            nested.performTouchInput {
                advanceEventTime(500)
                up()
            }
            composeRule.mainClock.advanceTimeBy(milliseconds = 1, ignoreFrameDuration = true)
            composeRule.onNodeWithTag("scaffold").performTouchInput { down(center) }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.runOnIdle {
            assertEquals("must not settle under the second finger", emptyList<RisoPageTurn>(), turns)
            state.primary.nextPage()
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turns.map { it.previousPage to it.currentPage })
        }
        composeRule.onNodeWithTag("scaffold").performTouchInput { up() }

        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // A thumb that holds the device can rest on the pane while another finger drags and lifts.
    @Test
    fun aMoveUnderAThumbThatRestsDuringADragKeepsBothTurns() {
        showNestedScroll()
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val bounds = scaffold.getUnclippedBoundsInRoot()
        val nested = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        val left = nested.left - bounds.left
        val top = nested.top - bounds.top

        // The thumb rests in the pane, just above the scrollable.
        scaffold.performTouchInput {
            down(pointerId = 1, position = Offset(x = (left + 20.dp).toPx(), y = (top - 20.dp).toPx()))
            down(pointerId = 2, position = Offset(x = centerX, y = (top + 10.dp).toPx()))
            repeat(5) { moveBy(pointerId = 2, delta = Offset(0f, 60f), delayMillis = 100) }
            advanceEventTime(500)
            up(pointerId = 2)
        }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turns.map { it.previousPage to it.currentPage })
        }
        scaffold.performTouchInput { up(pointerId = 1) }

        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // A key handled between a finger lift and its fling must also be refused on upward drags and fast flicks, so a
    // small drag stays on its page and a flick does not turn twice.
    @Test
    fun aMoveBetweenALiftAndItsFlingIsRefusedForUpwardDragsAndFlicks() {
        showScaffold(
            modifier = Modifier
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            if (event.type == PointerEventType.Release) state.primary.nextPage()
                        }
                    }
                }
                .size(width = 300.dp, height = 400.dp),
            hasSecondary = false,
        )
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        // A small upward drag snaps back to page 2 instead of letting nextPage jump to page 3.
        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(x = centerX, y = 260f))
            repeat(3) { moveBy(Offset(0f, -15f), delayMillis = 100) }
            advanceEventTime(500)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }

        // A fast upward flick turns once to page 3 instead of letting nextPage and the fling turn twice.
        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(x = centerX, y = 260f))
            repeat(3) { moveBy(Offset(0f, -45f), delayMillis = 10) }
            up()
        }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A past-halfway drag whose lift races a page key still finishes its own snap instead of losing the turn.
    @Test
    fun aMoveBetweenALiftAndItsFlingKeepsAPastHalfwayNestedDrag() {
        showNestedScroll(
            modifier = Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.type == PointerEventType.Release) state.primary.nextPage()
                    }
                }
            },
        )

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(topCenter)
            repeat(5) { moveBy(Offset(0f, 60f), delayMillis = 100) }
            advanceEventTime(500)
            up()
        }

        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(listOf(2 to 1), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A nested fling that started after spilling into the pane still owns the pane until it snaps.
    @Test
    fun aMoveDuringANestedFlingAfterPaneSpillIsRefused() {
        lateinit var nestedScroll: ScrollState
        composeRule.setContent {
            Scaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp)) {
                Column {
                    Spacer(modifier = Modifier.height(400.dp))
                    nestedScroll = rememberScrollState()
                    Column(modifier = Modifier.testTag("nested").height(300.dp).verticalScroll(nestedScroll)) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(4000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
        val nested = composeRule.onNodeWithTag("nested")

        composeRule.mainClock.autoAdvance = false
        try {
            nested.performTouchInput {
                down(center)
                repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
                repeat(4) { moveBy(Offset(0f, -30f), delayMillis = 10) }
                up()
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("nested fling must be active", nestedScroll.isScrollInProgress)
            assertEquals("must not settle mid-fling", emptyList<RisoPageTurn>(), turns)
            state.primary.previousPage()
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("mid-fling move must be refused", emptyList<RisoPageTurn>(), turns)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // On a non-snapping pane, stopping a nested fling that followed a pane spill leaves the pane where it stopped,
    // so a move under that finger settles the drag's turn first.
    @Test
    fun aMoveUnderAFingerThatStoppedANestedFlingAfterPaneSpillKeepsBothTurns() {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp, snap = false),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(100.dp))
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(500.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        val scaffold = composeRule.onNodeWithTag("scaffold")
        scaffold.performTouchInput {
            down(Offset(x = centerX, y = 80f))
            repeat(5) { moveBy(Offset(0f, 40f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                repeat(5) { moveBy(Offset(0f, -40f), delayMillis = 10) }
                up()
            }
            repeat(4) { composeRule.mainClock.advanceTimeByFrame() }
            scaffold.performTouchInput { down(Offset(x = centerX, y = 200f)) }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.runOnIdle {
            assertEquals("must not settle under the stopping finger", emptyList<RisoPageTurn>(), turns)
            state.primary.nextPage()
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turns.map { it.previousPage to it.currentPage })
        }
        scaffold.performTouchInput { up() }

        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // On a snapping pane, stopping a nested fling before the pane snaps leaves it unsnapped, so a page move must not
    // settle that intermediate offset and report two false turns.
    @Test
    fun aMoveUnderAFingerThatStoppedANestedFlingOnASnappingPaneReportsNoFalseTurns() {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(400.dp))
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(300.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(4000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
        val nested = composeRule.onNodeWithTag("nested")

        composeRule.mainClock.autoAdvance = false
        try {
            nested.performTouchInput {
                down(center)
                repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
                repeat(4) { moveBy(Offset(0f, -30f), delayMillis = 10) }
                up()
            }
            repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
            nested.performTouchInput { down(center) }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
        nested.performTouchInput { up() }
    }

    // A resting thumb that shifts slightly in the same move event as a dragging finger must not keep holding the pane
    // once the dragging finger lifts.
    @Test
    fun aMoveUnderAThumbThatShiftsDuringADragKeepsBothTurns() {
        showNestedScroll()
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val bounds = scaffold.getUnclippedBoundsInRoot()
        val nested = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        val left = nested.left - bounds.left
        val top = nested.top - bounds.top

        scaffold.performTouchInput {
            val thumbStart = Offset(x = (left + 20.dp).toPx(), y = (top - 20.dp).toPx())
            val fingerStart = Offset(x = centerX, y = (top + 10.dp).toPx())
            down(pointerId = 1, position = thumbStart)
            down(pointerId = 2, position = fingerStart)
            repeat(5) { step ->
                updatePointerTo(pointerId = 1, position = thumbStart + Offset(0f, step + 1f))
                updatePointerTo(pointerId = 2, position = fingerStart + Offset(0f, (step + 1) * 60f))
                move(delayMillis = 100)
            }
            advanceEventTime(500)
            up(pointerId = 2)
        }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turns.map { it.previousPage to it.currentPage })
        }
        scaffold.performTouchInput { up(pointerId = 1) }

        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // If an unconsumed resting thumb shifts farther than the dragging finger on the first spill into the pane and
    // lifts first, the still-held nested drag must keep refusing page moves.
    @Test
    fun aMoveRefusedWhenAShiftingThumbLiftsDuringANestedDrag() {
        lateinit var viewConfig: ViewConfiguration
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            Scaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp)) {
                Column {
                    Spacer(modifier = Modifier.height(400.dp))
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .height(300.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        val slop = viewConfig.touchSlop
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val bounds = scaffold.getUnclippedBoundsInRoot()
        val nested = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        val left = nested.left - bounds.left
        val top = nested.top - bounds.top

        scaffold.performTouchInput {
            val thumbStart = Offset(x = (left + 20.dp).toPx(), y = (top - 20.dp).toPx())
            val fingerStart = Offset(x = centerX, y = (top + 50.dp).toPx())
            down(pointerId = 1, position = thumbStart)
            down(pointerId = 2, position = fingerStart)
            // Start dragging the nested scrollable down slightly, then spill back into the pane while the thumb
            // shifts farther without crossing touch slop.
            val pulledUp = fingerStart + Offset(0f, -(slop + 2f))
            moveTo(pointerId = 2, position = pulledUp, delayMillis = 100)
            updatePointerTo(pointerId = 1, position = thumbStart + Offset(0f, slop * 0.5f))
            updatePointerTo(pointerId = 2, position = pulledUp + Offset(0f, 3f))
            move(delayMillis = 100)
            up(pointerId = 1)
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertEquals(emptyList<RisoPageTurn>(), turns) }
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // Removing a dragged nested scrollable while a thumb still rests on the pane must not leave the pane locked or drop
    // the drag's turn once the dragging finger lifts.
    @Test
    fun aMoveUnderARestingThumbAfterARemovedNestedDragKeepsBothTurns() {
        showNestedScroll()
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val bounds = scaffold.getUnclippedBoundsInRoot()
        val nested = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        val left = nested.left - bounds.left
        val top = nested.top - bounds.top

        scaffold.performTouchInput {
            down(pointerId = 1, position = Offset(x = (left + 20.dp).toPx(), y = (top - 20.dp).toPx()))
            down(pointerId = 2, position = Offset(x = centerX, y = (top + 10.dp).toPx()))
            repeat(5) { moveBy(pointerId = 2, delta = Offset(0f, 60f), delayMillis = 100) }
        }
        composeRule.runOnIdle { isNestedShown = false }
        composeRule.waitForIdle()
        scaffold.performTouchInput { up(pointerId = 2) }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turns.map { it.previousPage to it.currentPage })
        }
        scaffold.performTouchInput { up(pointerId = 1) }

        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // A second finger flinging a horizontal scrollable must not release another finger's active drag on the pane.
    @Test
    fun aHorizontalFlingWhileHoldingAPaneDragStillRefusesMoves() {
        showHorizontalAndNestedScroll()
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val scaffoldBounds = scaffold.getUnclippedBoundsInRoot()
        val nestedBounds = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        scaffold.performTouchInput {
            down(
                pointerId = 1,
                position = Offset(x = centerX, y = (nestedBounds.top - scaffoldBounds.top + 10.dp).toPx()),
            )
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 15f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        val horizontalBounds = composeRule.onNodeWithTag("horizontal").getUnclippedBoundsInRoot()
        scaffold.performTouchInput {
            down(
                pointerId = 2,
                position = Offset(
                    x = (horizontalBounds.right - scaffoldBounds.left - 20.dp).toPx(),
                    y = (horizontalBounds.top - scaffoldBounds.top + 30.dp).toPx(),
                ),
            )
            repeat(4) { moveBy(pointerId = 2, delta = Offset(-40f, 0f), delayMillis = 16) }
            up(pointerId = 2)
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertEquals(emptyList<RisoPageTurn>(), turns) }
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // A diagonal horizontal swipe moving alongside a pane drag must not keep blocking page moves after the vertical
    // finger lifts.
    @Test
    fun aDiagonalHorizontalSwipeDuringAPaneDragDoesNotBlockMoves() {
        showHorizontalAndNestedScroll()
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val scaffoldBounds = scaffold.getUnclippedBoundsInRoot()
        val nestedBounds = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        val horizontalBounds = composeRule.onNodeWithTag("horizontal").getUnclippedBoundsInRoot()

        scaffold.performTouchInput {
            val verticalStart = Offset(x = centerX, y = (nestedBounds.top - scaffoldBounds.top + 10.dp).toPx())
            val horizontalStart = Offset(
                x = (horizontalBounds.right - scaffoldBounds.left - 20.dp).toPx(),
                y = (horizontalBounds.top - scaffoldBounds.top + 30.dp).toPx(),
            )
            down(pointerId = 1, position = verticalStart)
            down(pointerId = 2, position = horizontalStart)
            repeat(5) { step ->
                updatePointerTo(pointerId = 1, position = verticalStart + Offset(0f, (step + 1) * 45f))
                updatePointerTo(
                    pointerId = 2,
                    position = horizontalStart + Offset(-(step + 1) * 30f, (step + 1) * 2f),
                )
                move(delayMillis = 100)
            }
            advanceEventTime(500)
            up(pointerId = 1)
        }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turns.map { it.previousPage to it.currentPage })
        }
        scaffold.performTouchInput { up(pointerId = 2) }

        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // Pulling a nested scrollable against the pane's top edge still holds the pane, so a key must not turn it mid-drag.
    @Test
    fun aMoveRefusedDuringANestedBoundaryPullStaysOnThePage() {
        composeRule.setContent {
            Scaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), pageButtons = false) {
                Column {
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(200.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            turns.clear()
        }

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(topCenter)
            repeat(4) { moveBy(Offset(0f, 40f), delayMillis = 100) }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
        composeRule.onNodeWithTag("nested").performTouchInput {
            advanceEventTime(500)
            up()
        }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // Tapping a second finger down and lifting it while holding a pane drag must not clear the active drag.
    @Test
    fun aSecondFingerTapWhileHoldingAPaneDragStillRefusesMoves() {
        showNestedScroll()
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val bounds = scaffold.getUnclippedBoundsInRoot()
        val nested = composeRule.onNodeWithTag("nested").getUnclippedBoundsInRoot()
        val left = nested.left - bounds.left
        val top = nested.top - bounds.top

        scaffold.performTouchInput {
            down(pointerId = 1, position = Offset(x = centerX, y = (top + 10.dp).toPx()))
            repeat(5) { moveBy(pointerId = 1, delta = Offset(0f, 60f), delayMillis = 100) }
            down(pointerId = 2, position = Offset(x = (left + 20.dp).toPx(), y = (top - 20.dp).toPx()))
            up(pointerId = 2)
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertEquals(emptyList<RisoPageTurn>(), turns) }
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }

        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(listOf(2 to 1), turns.map { it.previousPage to it.currentPage })
        }
    }

    // Hovering a mouse over the pane does not count as a press or drag, so page moves still turn the page.
    @Test
    fun aMouseHoverDoesNotBlockMoves() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNodeWithTag("scaffold").performMouseInput { moveTo(center) }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // Moving a mouse over a pane with two fingers resting on it cancels touch without sending release events for
    // every pointer, so it must not leave the pane permanently touched and freeze page reporting.
    @Test
    fun aMouseHoverWithTwoFingersRestingDoesNotFreezePaging() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val scaffold = composeRule.onNodeWithTag("scaffold")

        scaffold.performTouchInput {
            down(pointerId = 0, position = Offset(x = 80f, y = 120f))
            down(pointerId = 1, position = Offset(x = 200f, y = 120f))
        }
        scaffold.performMouseInput {
            enter(Offset(x = 10f, y = 10f))
            moveTo(center)
        }
        composeRule.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 400f)) }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // On a non-snapping pane, page moves must interrupt a running glide instead of doing nothing while it coasts.
    @Test
    fun aMoveWhileANonSnappingPaneIsGlidingTurnsThePage() {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(snap = false),
                pageButtons = false,
            )
        }
        val scaffold = composeRule.onNodeWithTag("scaffold")
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            turns.clear()
        }

        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                down(Offset(x = centerX, y = 320f))
                repeat(5) { moveBy(Offset(0f, -50f), delayMillis = 10) }
                up()
            }
            repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
            assertEquals("must still be gliding before the page move", emptyList<RisoPageTurn>(), turns)
            state.primary.nextPage()
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("expected the move to interrupt the glide and report a turn", turns.isNotEmpty())
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    // A page key arriving right as a one-move nested drag lifts must be refused until the fling snaps the pane.
    @Test
    fun aMoveBetweenAOneMoveNestedDragLiftAndItsFlingReportsNoTurn() {
        showNestedScroll(
            modifier = Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.type == PointerEventType.Release) state.primary.nextPage()
                    }
                }
            },
        )

        for (pauseMillis in listOf(500L, 0L)) {
            composeRule.onNodeWithTag("nested").performTouchInput {
                down(Offset(x = centerX, y = 10f))
                moveBy(Offset(0f, 45f), delayMillis = 100)
                if (pauseMillis > 0L) advanceEventTime(pauseMillis)
                up()
            }

            composeRule.runOnIdle {
                assertEquals("pause=$pauseMillis", 2, state.primary.page?.number)
                assertEquals("pause=$pauseMillis", emptyList<RisoPageTurn>(), turns)
            }
        }
    }

    // When a pane drag passes to a second finger on the same scrollable, a page key must still be refused mid-drag.
    @Test
    fun aMoveRefusedWhenADragPassesToASecondFinger() {
        showNestedScroll()
        val nested = composeRule.onNodeWithTag("nested")

        nested.performTouchInput {
            down(pointerId = 1, position = Offset(x = centerX - 20f, y = 20f))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 15f), delayMillis = 100) }
            down(pointerId = 2, position = Offset(x = centerX + 20f, y = 20f))
            up(pointerId = 1)
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
        nested.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // Cancelling a drag while the finger stays pressed ends the drag, so page keys must work without waiting for lift.
    @Test
    fun aMoveAfterADragCancelledWithTheFingerStillDownTurnsThePage() {
        var shouldConsume by mutableStateOf(false)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column(
                    modifier = Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (shouldConsume) event.changes.forEach { it.consume() }
                            }
                        }
                    },
                ) {
                    Spacer(modifier = Modifier.height(400.dp))
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(300.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
        val nested = composeRule.onNodeWithTag("nested")

        nested.performTouchInput {
            down(topCenter)
            repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
        }
        composeRule.runOnIdle { shouldConsume = true }
        nested.performTouchInput { moveBy(Offset(0f, 15f), delayMillis = 100) }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
        }
        nested.performTouchInput { up() }
    }

    // A tiny pull against the pane's edge that never moves the pane must not make the list's whole fling block moves.
    @Test
    fun aMoveDuringAListFlingAfterATinyBoundaryPullTurnsThePage() {
        lateinit var nestedScroll: ScrollState
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    nestedScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(250.dp)
                            .verticalScroll(nestedScroll),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(4000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            turns.clear()
        }
        val nested = composeRule.onNodeWithTag("nested")

        composeRule.mainClock.autoAdvance = false
        try {
            nested.performTouchInput {
                down(center)
                repeat(3) { moveBy(Offset(0f, 10f), delayMillis = 100) }
                repeat(4) { moveBy(Offset(0f, -40f), delayMillis = 10) }
                up()
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("nested fling must be active", nestedScroll.isScrollInProgress)
            state.primary.nextPage()
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // After flinging two lists in a row, page moves must work once the first list's pane spill finishes, even while the
    // second list keeps flinging inside itself.
    @Test
    fun aMoveAfterTheFirstOfTwoListFlingsSpillsIntoThePaneTurnsThePage() {
        lateinit var firstScroll: ScrollState
        lateinit var secondScroll: ScrollState
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(336.dp))
                    firstScroll = rememberScrollState(initial = 150)
                    Column(
                        modifier = Modifier
                            .testTag("first")
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(firstScroll),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    secondScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .testTag("second")
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(secondScroll),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(6000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("first").performTouchInput {
                down(Offset(x = centerX, y = 20f))
                repeat(4) { moveBy(Offset(0f, 20f), delayMillis = 10) }
                up()
            }
            composeRule.onNodeWithTag("second").performTouchInput {
                down(Offset(x = centerX, y = 120f))
                repeat(5) { moveBy(Offset(0f, -20f), delayMillis = 10) }
                up()
            }
            var frames = 0
            while (firstScroll.isScrollInProgress && frames < 120) {
                composeRule.mainClock.advanceTimeByFrame()
                frames++
            }
            assertTrue("first fling must have finished", !firstScroll.isScrollInProgress)
            assertTrue("second fling must still be active", secondScroll.isScrollInProgress)
            state.primary.nextPage()
            composeRule.mainClock.advanceTimeByFrame()
            assertTrue("page move must not wait for the second list's fling", turns.isNotEmpty())
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    // A slanted pane drag must not be credited to another finger moving straight vertically in an inner list.
    @Test
    fun aMoveRefusedDuringASlantedPaneDragWhenAnotherVerticalFingerLifts() {
        showTwoVerticalLists(secondInitial = 0)
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val scaffoldBounds = scaffold.getUnclippedBoundsInRoot()
        val firstBounds = composeRule.onNodeWithTag("first").getUnclippedBoundsInRoot()
        val secondBounds = composeRule.onNodeWithTag("second").getUnclippedBoundsInRoot()

        scaffold.performTouchInput {
            val firstStart = Offset(x = 40f, y = (firstBounds.top - scaffoldBounds.top + 10.dp).toPx())
            val secondStart = Offset(x = centerX, y = (secondBounds.top - scaffoldBounds.top + 80.dp).toPx())
            down(pointerId = 1, position = firstStart)
            down(pointerId = 2, position = secondStart)
            updatePointerTo(pointerId = 1, position = firstStart + Offset(40f, 25f))
            updatePointerTo(pointerId = 2, position = secondStart + Offset(0f, -25f))
            move(delayMillis = 100)
            updatePointerTo(pointerId = 1, position = firstStart + Offset(80f, 50f))
            updatePointerTo(pointerId = 2, position = secondStart + Offset(0f, -50f))
            move(delayMillis = 100)
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput { up(pointerId = 2) }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }
    }

    // When two vertical lists drag in the same direction and only one spills into the pane, lifting that finger must
    // release the pane even while the second finger keeps holding its own list.
    @Test
    fun aMoveAfterAPaneDragEndsWhileAnotherVerticalListStillDragsTurnsThePage() {
        showTwoVerticalLists(secondInitial = 500)
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val scaffoldBounds = scaffold.getUnclippedBoundsInRoot()
        val firstBounds = composeRule.onNodeWithTag("first").getUnclippedBoundsInRoot()
        val secondBounds = composeRule.onNodeWithTag("second").getUnclippedBoundsInRoot()

        scaffold.performTouchInput {
            val firstStart = Offset(x = centerX, y = (firstBounds.top - scaffoldBounds.top + 10.dp).toPx())
            val secondStart = Offset(x = centerX, y = (secondBounds.top - scaffoldBounds.top + 10.dp).toPx())
            down(pointerId = 1, position = firstStart)
            down(pointerId = 2, position = secondStart)
            repeat(4) { step ->
                updatePointerTo(pointerId = 1, position = firstStart + Offset(0f, (step + 1) * 30f))
                updatePointerTo(pointerId = 2, position = secondStart + Offset(0f, (step + 1) * 30f))
                move(delayMillis = 100)
            }
            advanceEventTime(500)
            up(pointerId = 1)
        }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
        }
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    // A nested drag that dispatches scroll without consuming its pointer change in Pass.Main must still hold the pane.
    @Test
    fun aMoveRefusedDuringAnUnconsumedNestedDrag() {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                val dispatcher = remember { NestedScrollDispatcher() }
                val connection = remember { object : NestedScrollConnection {} }
                Column {
                    Spacer(modifier = Modifier.height(336.dp))
                    Box(
                        modifier = Modifier
                            .testTag("custom")
                            .fillMaxWidth()
                            .height(200.dp)
                            .nestedScroll(connection, dispatcher)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull() ?: continue
                                        val dy = change.position.y - change.previousPosition.y
                                        if (change.pressed && dy != 0f) {
                                            dispatcher.dispatchPreScroll(Offset(0f, dy * 10f), NestedScrollSource.UserInput)
                                            dispatcher.dispatchPostScroll(
                                                Offset.Zero,
                                                Offset(0f, dy * 10f),
                                                NestedScrollSource.UserInput,
                                            )
                                        }
                                    }
                                }
                            },
                    )
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
        val custom = composeRule.onNodeWithTag("custom")

        custom.performTouchInput {
            down(topCenter)
            moveBy(Offset(0f, 5f), delayMillis = 100)
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
        custom.performTouchInput { up() }
    }

    // A synchronous scroll while a finger is resting must neither lock the resting finger nor leak a pending drag claim
    // into the next inner-list gesture.
    @Test
    fun aSynchronousScrollDoesNotLockARestingFingerOrLeakIntoTheNextGesture() {
        val dispatcher = NestedScrollDispatcher()
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                val connection = remember { object : NestedScrollConnection {} }
                Column(modifier = Modifier.nestedScroll(connection, dispatcher)) {
                    Spacer(modifier = Modifier.height(336.dp))
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(300.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        // Scroll inside the nested list, rest the finger, then dispatch a synchronous scroll on the pane.
        val nested = composeRule.onNodeWithTag("nested")
        nested.performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, -30f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            dispatcher.dispatchPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
            dispatcher.dispatchPostScroll(Offset.Zero, Offset(0f, -50f), NestedScrollSource.UserInput)
        }
        composeRule.waitForIdle()
        turns.clear()
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
        }
        nested.performTouchInput { up() }
        composeRule.runOnIdle { state.primary.previousPage() }
        composeRule.runOnIdle { turns.clear() }

        // A synchronous scroll under a stationary finger must not leak a pending claim into the next inner-list drag.
        composeRule.onNodeWithTag("scaffold").performTouchInput { down(center) }
        composeRule.runOnIdle {
            dispatcher.dispatchPreScroll(Offset(0f, 50f), NestedScrollSource.UserInput)
            dispatcher.dispatchPostScroll(Offset.Zero, Offset(0f, 50f), NestedScrollSource.UserInput)
        }
        composeRule.onNodeWithTag("scaffold").performTouchInput { up() }
        composeRule.runOnIdle { turns.clear() }
        nested.performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, -30f), delayMillis = 100) }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertTrue("expected page to turn during inner-list scroll", turns.isNotEmpty()) }
        nested.performTouchInput { up() }
    }

    // Tapping a button inside the pane touches the pane too, so its click must still turn the page.
    @Test
    fun aButtonInsideThePaneStillTurnsThePage() {
        composeRule.setContent {
            Scaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), pageButtons = false) {
                Column {
                    RisoButton(onClick = { state.primary.nextPage() }, modifier = Modifier.testTag("jump")) {
                        Text("Jump")
                    }
                    Spacer(modifier = Modifier.height(3000.dp))
                }
            }
        }

        composeRule.onNodeWithTag("jump").performClick()

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A nested scrollable that spills movement into the pane and leaves composition mid-drag during a resize leaves the
    // pane unsnapped and must not report a false turn against a snapped baseline.
    @Test
    fun aNestedScrollRemovedMidDragDuringAResizeIsNotATurn() {
        var height by mutableStateOf(264.dp)
        var isInnerShown by mutableStateOf(true)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(200.dp))
                    if (isInnerShown) {
                        Column(
                            modifier = Modifier
                                .testTag("inner")
                                .fillMaxWidth()
                                .height(120.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Spacer(modifier = Modifier.fillMaxWidth().height(120.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        composeRule.onNodeWithTag("inner").performTouchInput {
            down(center)
            repeat(2) { moveBy(Offset(0f, -15f), delayMillis = 50) }
        }
        composeRule.runOnIdle {
            height = 444.dp
            isInnerShown = false
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput { up() }

        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // Scrolling solely within a nested vertical scrollable during a resize must not report a page turn when the outer
    // pane itself did not move.
    @Test
    fun aVerticalNestedScrollDuringAResizeIsNotATurn() {
        var height by mutableStateOf(264.dp)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = RisoPaging(overlap = 0.dp, snap = false),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(200.dp))
                    Column(
                        modifier = Modifier
                            .testTag("inner")
                            .fillMaxWidth()
                            .height(120.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(1000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        composeRule.onNodeWithTag("inner").performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, -30f), delayMillis = 50) }
        }
        composeRule.runOnIdle { height = 444.dp }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inner").performTouchInput { up() }

        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // A horizontal fling inside a pane does not drag the pane vertically, so a concurrent resize must not report a
    // page turn even if the pane snaps when the nested fling finishes.
    @Test
    fun aHorizontalNestedDragDuringAResizeIsNotATurn() {
        var height by mutableStateOf(264.dp)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(200.dp))
                    Row(
                        modifier = Modifier
                            .testTag("horizontal")
                            .fillMaxWidth()
                            .height(120.dp)
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.width(1000.dp).height(120.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }

        composeRule.onNodeWithTag("horizontal").performTouchInput {
            down(center)
            moveBy(Offset(-30f, 0f), delayMillis = 16)
        }
        composeRule.runOnIdle { height = 444.dp }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("horizontal").performTouchInput {
            repeat(4) { moveBy(Offset(-40f, 0f), delayMillis = 16) }
            up()
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // A nested fling dispatched from a long-lived coroutine must finish in onPostFling instead of blocking later turns.
    @Test
    fun aNestedFlingOnALongLivedCoroutineStillAllowsLaterTurns() {
        composeRule.setContent {
            Scaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp)) {
                val dispatcher = remember { NestedScrollDispatcher() }
                val connection = remember { object : NestedScrollConnection {} }
                LaunchedEffect(dispatcher) {
                    dispatcher.dispatchPreFling(Velocity(0f, -500f))
                    dispatcher.dispatchPostFling(Velocity(0f, -500f), Velocity.Zero)
                    awaitCancellation()
                }
                Box(modifier = Modifier.nestedScroll(connection, dispatcher)) {
                    Spacer(modifier = Modifier.height(contentHeight))
                }
            }
        }
        composeRule.runOnIdle { turns.clear() }

        composeRule.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 400f)) }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // Starting another drag before the previous one settles must not lose the first drag's page turn.
    @Test
    fun aSecondDragBeforeTheFirstSettlesStillReportsTheTurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val scaffold = composeRule.onNodeWithTag("scaffold")

        scaffold.performTouchInput {
            down(Offset(center.x, 290f))
            repeat(4) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput { up() }
            // Drain snapshotFlow during the idle gap before withFrameNanos resumes on the next frame.
            Snapshot.sendApplyNotifications()
            composeRule.mainClock.advanceTimeBy(milliseconds = 1, ignoreFrameDuration = true)
            assertEquals("must not publish an intermediate page before settling", 1, state.primary.page?.number)
            scaffold.performTouchInput {
                down(Offset(center.x, 200f))
                moveBy(Offset(0f, -30f), delayMillis = 50)
                up()
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    // An image that loads during a swipe changes the content's size, but the swipe still turned the page.
    @Test
    fun aSwipeWhileTheContentGrowsIsATurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNodeWithTag("scaffold").performTouchInput {
            down(Offset(center.x, 290f))
            repeat(2) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.runOnIdle { contentHeight = 4000.dp }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput {
            moveBy(Offset(0f, -90f), delayMillis = 50)
            up()
        }

        composeRule.runOnIdle { assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage }) }
    }

    // A scrollable in the pane that can't scroll further moves the pane instead, without the pane knowing it's a drag.
    @Test
    fun aNestedDragReportsOnlyThePageItEndsOn() {
        showNestedScroll()

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
        }
        composeRule.runOnIdle { assertEquals(emptyList<RisoPageTurn>(), turns) }
        composeRule.onNodeWithTag("nested").performTouchInput {
            advanceEventTime(500)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(topCenter)
            repeat(5) { moveBy(Offset(0f, 60f), delayMillis = 100) }
            advanceEventTime(500)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(listOf(2 to 1), turns.map { it.previousPage to it.currentPage })
        }
    }

    // The nested scrollable flings first, and the pane settles on its page only after that.
    @Test
    fun aNestedFlingReportsNoTurnBeforeThePaneSettles() {
        showNestedScroll()

        composeRule.onNodeWithTag("nested").performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
            repeat(4) { moveBy(Offset(0f, -30f), delayMillis = 10) }
            up()
        }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
    }

    // A mouse wheel has no release to wait for.
    @Test
    fun aNestedWheelStillReportsTheTurn() {
        showNestedScroll()

        composeRule.onNodeWithTag("nested").performMouseInput {
            moveTo(center)
            scroll(delta = -1f)
        }

        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(listOf(2 to 1), turns.map { it.previousPage to it.currentPage })
        }
    }

    // A scrollable whose removal ends its drag leaves the pane able to report the next turn.
    @Test
    fun removingTheNestedScrollableDuringItsDragKeepsReporting() {
        showNestedScroll()
        composeRule.onNodeWithTag("nested").performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 100) }
        }
        composeRule.runOnIdle { isNestedShown = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scaffold").performTouchInput { up() }
        composeRule.runOnIdle { turns.clear() }

        composeRule.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 400f) }

        composeRule.runOnIdle { assertEquals(1, turns.size) }
    }

    // A scroll that stays on its page isn't a turn.
    @Test
    fun aSmallScrollIsNotATurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 20f) }

        composeRule.runOnIdle { assertTrue(turns.isEmpty()) }
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w900dp-h600dp")
    fun singlePaneBarsAndActionAlignWithSinglePaneMaxWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 360.dp, dialogMaxWidth = 700.dp)) {
                Box(modifier = Modifier.size(width = 900.dp, height = 600.dp)) {
                    RisoScaffold(
                        primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(20.dp).testTag("pane")) },
                        layoutMode = RisoLayoutMode.SinglePane,
                        topBar = { RisoTopBar(title = "Tasks", modifier = Modifier.testTag("top")) },
                        bottomBar = { RisoBanner(message = "Saved", modifier = Modifier.testTag("bottom")) },
                        floatingActionButton = {
                            RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("fab")) { Text("Add") }
                        },
                    )
                }
            }
        }

        val pane = composeRule.onNodeWithTag("pane").getUnclippedBoundsInRoot()
        val top = composeRule.onNodeWithTag("top").getUnclippedBoundsInRoot()
        val bottom = composeRule.onNodeWithTag("bottom").getUnclippedBoundsInRoot()
        val fab = composeRule.onNodeWithTag("fab").getUnclippedBoundsInRoot()
        assertEquals(360f, pane.width.value, 0.5f)
        assertEquals(pane.left.value, top.left.value, 0.5f)
        assertEquals(pane.right.value, top.right.value, 0.5f)
        assertEquals(pane.left.value, bottom.left.value, 0.5f)
        assertEquals(pane.right.value, bottom.right.value, 0.5f)
        assertEquals(pane.right.value, fab.right.value, 0.5f)
    }

    @Test
    fun totalsFollowTheContentWithoutCountingAsATurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        composeRule.runOnIdle { repeat(20) { state.primary.nextPage() } }
        val last = composeRule.runOnIdle { checkNotNull(state.primary.page) }
        assertEquals(last.total, last.number)
        assertEquals(false, last.hasNext)
        val turnCount = turns.size

        composeRule.runOnIdle { contentHeight = 900.dp }

        composeRule.runOnIdle {
            val page = checkNotNull(state.primary.page)
            assertTrue("$page after $last", page.total < last.total)
            assertEquals(page.total, page.number)
            contentHeight = 50.dp
        }
        composeRule.runOnIdle {
            assertEquals(
                RisoPageInfo(number = 1, total = 1, hasPrevious = false, hasNext = false),
                state.primary.page,
            )
            assertEquals(turnCount, turns.size)
        }
    }

    @Test
    fun aPaneThatScrollsItselfHasNoPage() {
        isScrolling = false
        showScaffold(hasSecondary = false)

        composeRule.runOnIdle {
            assertNull(state.primary.page)
            state.primary.nextPage()
        }

        composeRule.runOnIdle { assertTrue(turns.isEmpty()) }
    }

    private fun showScaffold(modifier: Modifier = Modifier.fillMaxSize(), hasSecondary: Boolean = true) {
        composeRule.setContent { Scaffold(modifier = modifier, hasSecondary = hasSecondary) }
    }

    // The nested scrollable starts at the top of the second page, already scrolled to its own top.
    private fun showNestedScroll(modifier: Modifier = Modifier) {
        composeRule.setContent {
            Scaffold(modifier = modifier.size(width = 300.dp, height = 400.dp)) {
                Column {
                    Spacer(modifier = Modifier.height(400.dp))
                    if (isNestedShown) {
                        Column(modifier = Modifier.testTag("nested").height(300.dp).verticalScroll(rememberScrollState())) {
                            Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
    }

    private fun showHorizontalAndNestedScroll() {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(340.dp))
                    Row(
                        modifier = Modifier
                            .testTag("horizontal")
                            .fillMaxWidth()
                            .height(60.dp)
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.width(1000.dp).height(60.dp))
                    }
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(160.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
    }

    private fun showTwoVerticalLists(secondInitial: Int) {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(336.dp))
                    Column(
                        modifier = Modifier
                            .testTag("first")
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Column(
                        modifier = Modifier
                            .testTag("second")
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(rememberScrollState(initial = secondInitial)),
                    ) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(2000.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
    }

    @Composable
    private fun Scaffold(
        modifier: Modifier,
        hasSecondary: Boolean = false,
        paging: RisoPaging = RisoPaging(),
        pageButtons: Boolean = true,
        content: @Composable () -> Unit = { Spacer(modifier = Modifier.height(contentHeight)) },
    ) {
        RisoTheme {
            RisoScaffold(
                primaryPane = content,
                modifier = modifier.testTag("scaffold"),
                layoutMode = layout,
                scrollPanes = isScrolling,
                paging = paging,
                pageButtons = pageButtons,
                pagingState = state,
                onPageTurn = { turn ->
                    val pane = if (turn.pane == RisoPane.Primary) state.primary else state.secondary
                    assertEquals("the page is up to date in the callback", turn.currentPage, pane.page?.number)
                    turns += turn
                },
                secondaryPane = if (hasSecondary) {
                    { Spacer(modifier = Modifier.height(3000.dp)) }
                } else {
                    null
                },
            )
        }
    }
}
