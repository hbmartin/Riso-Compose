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
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val FOLLOW_FINGER = RisoPaging(swipeMode = RisoPageSwipeMode.FollowFinger)
private val FOLLOW_FINGER_NO_OVERLAP = RisoPaging(overlap = 0.dp, swipeMode = RisoPageSwipeMode.FollowFinger)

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
    fun onReleaseSwipeKeepsPageStillMidDragTurnsOnceOnReleaseAndCancelsOnReturnOrCancel() {
        composeRule.setContent {
            Scaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), pageButtons = false) {
                Column {
                    Text("Top", modifier = Modifier.testTag("top"))
                    Spacer(modifier = Modifier.height(contentHeight))
                }
            }
        }
        val scaffold = composeRule.onNodeWithTag("scaffold")
        val initialTop = composeRule.onNodeWithTag("top").getUnclippedBoundsInRoot().top

        // Mid-drag: content stays completely still on e-ink and no turn is reported yet.
        scaffold.performTouchInput {
            down(Offset(center.x, 300f))
            moveTo(Offset(center.x, 120f), delayMillis = 50)
        }
        composeRule.waitForIdle()
        assertEquals(initialTop, composeRule.onNodeWithTag("top").getUnclippedBoundsInRoot().top)
        assertEquals(1, state.primary.page?.number)
        assertEquals(emptyList<RisoPageTurn>(), turns)

        // Returning to the start cancels the swipe without turning.
        scaffold.performTouchInput {
            moveTo(Offset(center.x, 300f), delayMillis = 50)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }

        // A cancelled swipe leaves the page untouched.
        scaffold.performTouchInput {
            down(Offset(center.x, 300f))
            moveTo(Offset(center.x, 100f), delayMillis = 50)
            cancel()
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }

        // Releasing past touch slop turns one page cleanly.
        scaffold.performTouchInput {
            down(Offset(center.x, 300f))
            moveTo(Offset(center.x, 180f), delayMillis = 50)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }
    }

    @Test
    fun onReleaseNestedScrollSpillKeepsPaneStillMidDragTurnsOnReleaseAndCancelsOnReverse() {
        showNestedScroll()
        val nested = composeRule.onNodeWithTag("nested")

        // Pulling past the nested list's top keeps the outer pane still until release, and reversing cancels it.
        nested.performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, 15f), delayMillis = 50) }
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }
        nested.performTouchInput {
            repeat(3) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            advanceEventTime(500)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }

        // Pulling past the nested list's top and releasing turns one page back.
        nested.performTouchInput {
            down(topCenter)
            repeat(4) { moveBy(Offset(0f, 40f), delayMillis = 50) }
            advanceEventTime(500)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(listOf(2 to 1), turns.map { it.previousPage to it.currentPage })
        }
    }

    @Test
    fun passThroughSwipeModeIgnoresVerticalSwipesWhileButtonsAndWheelStillWork() {
        showScaffold(
            modifier = Modifier.size(width = 300.dp, height = 400.dp),
            hasSecondary = false,
            paging = RisoPaging(swipeMode = RisoPageSwipeMode.PassThrough),
        )
        val scaffold = composeRule.onNodeWithTag("scaffold")

        scaffold.performTouchInput {
            down(Offset(center.x, 300f))
            moveTo(Offset(center.x, 40f), delayMillis = 50)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(1, state.primary.page?.number)
            assertEquals(emptyList<RisoPageTurn>(), turns)
        }

        composeRule.onNodeWithContentDescription("Next page").performClick()
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(1 to 2), turns.map { it.previousPage to it.currentPage })
        }

        composeRule.onNode(hasScrollAction()).performMouseInput {
            moveTo(center)
            scroll(delta = 20f)
        }
        composeRule.runOnIdle {
            assertEquals(3, state.primary.page?.number)
            assertEquals(listOf(1 to 2, 2 to 3), turns.map { it.previousPage to it.currentPage })
        }
    }

    @Test
    fun scrollingWithoutADragReportsTheTurnOnce() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)
        val pane = composeRule.onNode(hasScrollAction())

        // What TalkBack does.
        pane.performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 400f)) }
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

    // In FollowFinger mode, a cancelled drag still leaves the pane on the page it reached.
    @Test
    fun aCancelledDragReportsThePageItReached() {
        showScaffold(
            modifier = Modifier.size(width = 300.dp, height = 400.dp),
            hasSecondary = false,
            paging = FOLLOW_FINGER,
        )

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
        composeRule.setContent {
            Scaffold(modifier = Modifier.size(width = 300.dp, height = height), paging = FOLLOW_FINGER)
        }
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

    @Test
    fun onReleaseResizeDuringCancelledSwipeIsNotATurn() {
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
            assertEquals(1, state.primary.page?.number)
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
                paging = FOLLOW_FINGER_NO_OVERLAP,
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
                paging = FOLLOW_FINGER_NO_OVERLAP,
                pageButtons = false,
            )
        }
        val scaffold = composeRule.onNodeWithTag("scaffold")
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

    // In FollowFinger mode, Compose's UserInput scroll mutex cancels a key move during an active direct drag so the
    // drag keeps its own turn.
    @Test
    fun aMoveRefusedDuringADirectFollowFingerDragLeavesTheDragsTurn() {
        showScaffold(
            modifier = Modifier.size(width = 300.dp, height = 400.dp),
            hasSecondary = false,
            paging = FOLLOW_FINGER,
        )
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
                paging = FOLLOW_FINGER_NO_OVERLAP,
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

    // A move right after a FollowFinger drag lifted during a resize must settle the drag's turn first.
    @Test
    fun aMoveRightAfterAResizedDragKeepsBothTurns() {
        showScaffold(
            modifier = Modifier.size(width = 300.dp, height = 400.dp),
            hasSecondary = false,
            paging = FOLLOW_FINGER,
        )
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

    // A finger that only scrolls a list in the pane doesn't block a page move.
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

    // Stopping a fling takes a finger, and one that then rests there doesn't block page turns.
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
        showNestedScroll(paging = FOLLOW_FINGER)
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

    // On a snapping FollowFinger pane, stopping a nested fling before the pane snaps leaves it unsnapped, so a page
    // move must not settle that intermediate offset and report two false turns.
    @Test
    fun aMoveUnderAFingerThatStoppedANestedFlingOnASnappingPaneReportsNoFalseTurns() {
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = FOLLOW_FINGER_NO_OVERLAP,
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

    // Removing a dragged nested scrollable while a thumb still rests on a FollowFinger pane keeps both turns.
    @Test
    fun aMoveUnderARestingThumbAfterARemovedNestedDragKeepsBothTurns() {
        showNestedScroll(paging = FOLLOW_FINGER)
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

    @Test
    fun aMoveEndsWhatAListsGlideDoesToANonSnappingPane() {
        lateinit var nestedScroll: ScrollState
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = RisoPaging(overlap = 0.dp, snap = false),
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(336.dp))
                    nestedScroll = rememberScrollState(initial = 40)
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(nestedScroll),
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

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("nested").performTouchInput {
                down(Offset(x = centerX, y = 10.dp.toPx()))
                repeat(5) { moveBy(Offset(0f, 22f), delayMillis = 10) }
                up()
            }
            repeat(4) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must be gliding", nestedScroll.isScrollInProgress)
            state.primary.nextPage()
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        val page = state.primary.page
        val turnsAtMove = turns.map { it.previousPage to it.currentPage }
        assertTrue("the move must turn the page", turnsAtMove.isNotEmpty())

        composeRule.runOnIdle {
            assertEquals(page, state.primary.page)
            assertEquals("the glide must not report more turns", turnsAtMove, turns.map { it.previousPage to it.currentPage })
            assertEquals(state.primary.page?.number, turnsAtMove.last().second)
        }
    }

    @Test
    fun aGlideThatReachesItsListsEndAfterAMoveLeavesASnappingPaneAlone() {
        assertGlideLeavesThePaneAlone(paging = FOLLOW_FINGER_NO_OVERLAP)
    }

    @Test
    fun aGlideThatReachesItsListsEndAfterAMoveLeavesAnOnReleasePaneAlone() {
        assertGlideLeavesThePaneAlone(paging = RisoPaging(overlap = 0.dp))
    }

    @Test
    fun aGlideThatReachesItsListsEndAfterAMoveLeavesANonSnappingPaneAlone() {
        assertGlideLeavesThePaneAlone(paging = RisoPaging(overlap = 0.dp, snap = false))
    }

    // Cancelling a drag while the finger stays pressed must neither turn an OnRelease pane nor block page keys.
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
                paging = FOLLOW_FINGER_NO_OVERLAP,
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
    // page turn in either OnRelease or FollowFinger mode.
    @Test
    fun aHorizontalNestedDragDuringAResizeIsNotATurn() {
        assertHorizontalNestedDragDuringAResizeIsNotATurn(paging = RisoPaging(overlap = 0.dp))
    }

    @Test
    fun aHorizontalNestedDragDuringAResizeIsNotATurnInFollowFingerMode() {
        assertHorizontalNestedDragDuringAResizeIsNotATurn(paging = FOLLOW_FINGER_NO_OVERLAP)
    }

    private fun assertHorizontalNestedDragDuringAResizeIsNotATurn(paging: RisoPaging) {
        var height by mutableStateOf(264.dp)
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = height),
                paging = paging,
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
            assertEquals("paging=$paging", emptyList<RisoPageTurn>(), turns)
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

    // Starting another FollowFinger drag before the previous one settles must not lose the first drag's page turn.
    @Test
    fun aSecondDragBeforeTheFirstSettlesStillReportsTheTurn() {
        showScaffold(
            modifier = Modifier.size(width = 300.dp, height = 400.dp),
            hasSecondary = false,
            paging = FOLLOW_FINGER,
        )
        val scaffold = composeRule.onNodeWithTag("scaffold")

        scaffold.performTouchInput {
            down(Offset(center.x, 290f))
            repeat(4) { moveBy(Offset(0f, -90f), delayMillis = 50) }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput { up() }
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

    // In FollowFinger mode, a scrollable in the pane that can't scroll further moves the pane and reports only the page
    // it ends on.
    @Test
    fun aNestedDragReportsOnlyThePageItEndsOn() {
        showNestedScroll(paging = FOLLOW_FINGER)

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
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 400f)) }

        composeRule.runOnIdle { assertEquals(1, turns.size) }
    }

    // A scroll that stays on its page isn't a turn.
    @Test
    fun aSmallScrollIsNotATurn() {
        showScaffold(modifier = Modifier.size(width = 300.dp, height = 400.dp), hasSecondary = false)

        composeRule.onNode(hasScrollAction())
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 20f)) }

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

    private fun assertGlideLeavesThePaneAlone(paging: RisoPaging) {
        lateinit var nestedScroll: ScrollState
        composeRule.setContent {
            Scaffold(
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                paging = paging,
                pageButtons = false,
            ) {
                Column {
                    Spacer(modifier = Modifier.height(336.dp))
                    nestedScroll = rememberScrollState(initial = 200)
                    Column(
                        modifier = Modifier
                            .testTag("nested")
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(nestedScroll),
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

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("nested").performTouchInput {
                down(Offset(x = centerX, y = 10.dp.toPx()))
                repeat(5) { moveBy(Offset(0f, 22f), delayMillis = 10) }
                up()
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must be gliding", nestedScroll.isScrollInProgress)
            assertTrue("the list must have room left", nestedScroll.canScrollBackward)
            state.primary.nextPage()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals("the list must have reached its end", 0, nestedScroll.value)
            assertEquals(listOf(2 to 3), turns.map { it.previousPage to it.currentPage })
            assertEquals(3, state.primary.page?.number)
        }
    }

    private fun showScaffold(
        modifier: Modifier = Modifier.fillMaxSize(),
        hasSecondary: Boolean = true,
        paging: RisoPaging = RisoPaging(),
    ) {
        composeRule.setContent { Scaffold(modifier = modifier, hasSecondary = hasSecondary, paging = paging) }
    }

    // The nested scrollable starts at the top of the second page, already scrolled to its own top.
    private fun showNestedScroll(modifier: Modifier = Modifier, paging: RisoPaging = RisoPaging()) {
        composeRule.setContent {
            Scaffold(modifier = modifier.size(width = 300.dp, height = 400.dp), paging = paging) {
                Column {
                    Spacer(modifier = Modifier.height(400.dp))
                    if (isNestedShown) {
                        Column(
                            modifier = Modifier.testTag("nested").height(300.dp).verticalScroll(rememberScrollState()),
                        ) {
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
