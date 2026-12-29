package me.haroldmartin.riso

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Several fingers, and several lists inside one pane: a page key must wait for whatever moves the pane, and for nothing
// else. Every test starts on the second page, with the lists at the end of the first page's content.
@RunWith(AndroidJUnit4::class)
class RisoPaneGestureTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = RisoScaffoldPagingState()
    private val turns = mutableListOf<RisoPageTurn>()
    private val firstScroll = ScrollState(initial = 0)
    private val secondScroll = ScrollState(initial = 0)
    private var isFirstShown by mutableStateOf(true)
    private var isFirstEnabled by mutableStateOf(true)
    private var isSecondEnabled by mutableStateOf(true)
    private var isFirstCleared by mutableStateOf(false)
    private var overscrollFactory by mutableStateOf<OverscrollFactory?>(null)

    private val scaffold get() = composeRule.onNodeWithTag("scaffold")
    private val turnedPages get() = turns.map { it.previousPage to it.currentPage }

    @Test
    fun aMoveIsRefusedWhileTheOtherOfTwoDraggingFingersHoldsThePane() {
        showLists()
        val first = positionIn("first", y = 10.dp)
        val second = positionIn("second", y = 10.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = first)
            down(pointerId = 2, position = second)
            repeat(3) { step ->
                updatePointerTo(pointerId = 1, position = first + Offset(0f, (step + 1) * 24f))
                updatePointerTo(pointerId = 2, position = second + Offset(0f, (step + 1) * 20f))
                move(delayMillis = 100)
            }
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    @Test
    fun aMoveIsRefusedDuringADragWhenASecondFingerStopsAnotherList() {
        showLists()
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        val second = positionIn("second", y = 100.dp)

        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                down(pointerId = 2, position = second)
                repeat(4) { moveBy(pointerId = 2, delta = Offset(0f, -20f), delayMillis = 10) }
                up(pointerId = 2)
            }
            repeat(5) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the second list must be gliding", secondScroll.isScrollInProgress)
            scaffold.performTouchInput {
                down(pointerId = 2, position = second)
                advanceEventTime(30)
                up(pointerId = 2)
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveTurnsThePage()
    }

    @Test
    fun aMoveIsRefusedDuringADragWhenAPausedSidewaysDragLifts() {
        showLists()
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        val sideways = positionIn("sideways", y = 20.dp)

        scaffold.performTouchInput {
            down(pointerId = 2, position = sideways)
            repeat(4) { moveBy(pointerId = 2, delta = Offset(-20f, 0f), delayMillis = 50) }
            advanceEventTime(500)
            up(pointerId = 2)
        }

        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveTurnsThePage()
    }

    // Compose hands a lifted finger's drag to a finger resting on the same list.
    @Test
    fun twoHandedOverDragsHoldThePaneUntilBothEnd() {
        val fingers = pullBothLists()
        scaffold.performTouchInput {
            down(pointerId = 3, position = fingers.first() + Offset(60f, 0f))
            down(pointerId = 4, position = fingers.last() + Offset(60f, 0f))
            advanceEventTime(500)
            up(pointerId = 1)
            up(pointerId = 2)
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            moveBy(pointerId = 3, delta = Offset(0f, 10f), delayMillis = 100)
            advanceEventTime(500)
            up(pointerId = 3)
        }

        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 4)
        }
        assertMoveTurnsThePage()
    }

    // Compose hands the drag to the finger that was pressed first, so the last one to rest on the list never gets it.
    @Test
    fun aSpareFingerThatLiftsLeavesThePaneToTheFingerWithTheHandedOverDrag() {
        dragFirstListUnderTwoRestingFingers()
        scaffold.performTouchInput { up(pointerId = 3) }
        composeRule.waitForIdle()

        assertMoveIsRefused()
        scaffold.performTouchInput {
            moveBy(pointerId = 2, delta = Offset(0f, 10f), delayMillis = 100)
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    @Test
    fun aRestingFingerWithTheHandedOverDragFreesThePaneWhenItLiftsAfterASpareOne() {
        dragFirstListUnderTwoRestingFingers()
        scaffold.performTouchInput { up(pointerId = 3) }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }

        assertMoveTurnsThePage()
    }

    // The flick is over before Compose scrolls anything, so only the thumb is still down by then.
    @Test
    fun aThumbThatShiftsDuringAFlickDoesNotHoldThePane() {
        showLists()
        val thumb = positionIn("sideways", y = 60.dp)
        val finger = positionIn("first", y = 10.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = thumb)
            down(pointerId = 2, position = finger)
            advanceEventTime(100)
            updatePointerTo(pointerId = 1, position = thumb + Offset(0f, 1f))
            updatePointerTo(pointerId = 2, position = finger + Offset(0f, 40f))
            move(delayMillis = 1)
            up(pointerId = 2)
        }

        assertMoveTurnsThePage()
        scaffold.performTouchInput { up(pointerId = 1) }
    }

    @Test
    fun aMoveEndsWhatAListsGlideDoesToANonSnappingPane() {
        showLists(paging = RisoPaging(overlap = 0.dp, snap = false), firstInitial = 40)

        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                down(positionIn("first", y = 10.dp))
                repeat(5) { moveBy(Offset(0f, 22f), delayMillis = 10) }
                up()
            }
            repeat(4) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must be gliding", firstScroll.isScrollInProgress)
            state.primary.nextPage()
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        val page = state.primary.page
        val turnsAtMove = turnedPages
        assertTrue("the move must turn the page", turnsAtMove.isNotEmpty())

        composeRule.runOnIdle {
            assertEquals(page, state.primary.page)
            assertEquals("the glide must not report more turns", turnsAtMove, turnedPages)
            assertEquals(state.primary.page?.number, turnedPages.last().second)
        }
    }

    @Test
    fun aGlideThatReachesItsListsEndAfterAMoveLeavesASnappingPaneAlone() {
        assertGlideLeavesThePaneAlone(snap = true)
    }

    @Test
    fun aGlideThatReachesItsListsEndAfterAMoveLeavesANonSnappingPaneAlone() {
        assertGlideLeavesThePaneAlone(snap = false)
    }

    // Nothing snaps the pane when a drag's list is gone, so the pane stays between two pages.
    @Test
    fun aDragWhoseListIsRemovedKeepsItsTurn() {
        showLists(firstHeight = 300.dp)
        val finger = positionIn("first", y = 10.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("sideways", y = 60.dp))
            down(pointerId = 2, position = finger)
            repeat(5) { moveBy(pointerId = 2, delta = Offset(0f, 50f), delayMillis = 100) }
        }
        composeRule.runOnIdle { isFirstShown = false }
        composeRule.waitForIdle()
        scaffold.performTouchInput { up(pointerId = 2) }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turnedPages)
        }
        scaffold.performTouchInput { up(pointerId = 1) }
        composeRule.runOnIdle { assertEquals(2, turns.size) }
    }

    // Compose hands a drag to a finger pressed later only when both touch the same scrollable.
    @Test
    fun aRemovedListsDragIsNotHandedToAFingerOutsideTheList() {
        showLists(firstHeight = 300.dp)
        val thumb = positionIn("sideways", y = 60.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(5) { moveBy(pointerId = 1, delta = Offset(0f, 50f), delayMillis = 100) }
            down(pointerId = 2, position = thumb)
        }
        composeRule.runOnIdle { isFirstShown = false }
        composeRule.waitForIdle()
        scaffold.performTouchInput { up(pointerId = 1) }
        composeRule.runOnIdle { state.primary.nextPage() }

        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            assertEquals(listOf(2 to 1, 1 to 2), turnedPages)
        }
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    // Compose hands a drag to a finger pressed later only when both touch the same scrollable, even while attached.
    @Test
    fun anAttachedListsDragIsNotHandedToAFingerOutsideTheList() {
        showLists()
        val thumb = positionIn("sideways", y = 60.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
            down(pointerId = 2, position = thumb)
            advanceEventTime(500)
            up(pointerId = 1)
        }

        assertMoveTurnsThePage()
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    // Lifting the dragging finger and a resting heir together ends the drag cleanly without leaving a ghost hold.
    @Test
    fun liftingDraggingFingerAndRestingHeirTogetherFreesThePaneImmediately() {
        showLists()
        val first = positionIn("first", y = 10.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = first)
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
            down(pointerId = 2, position = first + Offset(40f, 20f))
            advanceEventTime(500)
            updatePointerTo(pointerId = 1, position = first + Offset(0f, 60f))
            updatePointerTo(pointerId = 2, position = first + Offset(40f, 20f))
            up(pointerId = 1)
            up(pointerId = 2)
        }

        assertMoveTurnsThePage()
    }

    // Disabling another scrolling list while one finger holds the pane must not drop the first finger's hold.
    @Test
    fun cancellingASecondScrollingListDoesNotFreeAPaneHeldByTheFirstFinger() {
        showLists()
        composeRule.runOnIdle { secondScroll.dispatchRawDelta(500f) }

        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
            down(pointerId = 2, position = positionIn("second", y = 80.dp))
            repeat(3) { moveBy(pointerId = 2, delta = Offset(0f, -20f), delayMillis = 100) }
        }
        composeRule.runOnIdle { isSecondEnabled = false }
        composeRule.waitForIdle()

        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    @Test
    fun cancellingTheListThatHoldsThePaneFreesItWhileASecondListScrolls() {
        showLists()
        assertCancellingTheHoldingListFreesThePane()
    }

    @Test
    fun cancellingARisoListThatHoldsThePaneFreesItWhileASecondListScrolls() {
        showLists(isRisoScroll = true)
        assertCancellingTheHoldingListFreesThePane()
    }

    @Test
    fun cancellingANonOverflowingListThatHoldsThePaneFreesItWhileASecondListScrolls() {
        showLists(firstContentHeight = 40.dp)
        assertCancellingTheHoldingListFreesThePane()
    }

    @Test
    fun cancellingAListWithNoOverscrollFactoryStillFreesThePaneWhileASecondListScrolls() {
        showLists(disableOverscroll = true)
        assertCancellingTheHoldingListFreesThePane()
    }

    @Test
    fun cancellingAnOuterListFreesThePaneWhileANestedHorizontalRowScrolls() {
        showLists(hasNestedSideways = true)
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 90.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            down(pointerId = 2, position = positionIn("nested-sideways", y = 20.dp))
            repeat(3) { moveBy(pointerId = 2, delta = Offset(-20f, 0f), delayMillis = 100) }
        }
        assertMoveIsRefused()
        composeRule.runOnIdle { isFirstEnabled = false }

        assertMoveTurnsThePage()
        scaffold.performTouchInput {
            up(pointerId = 1)
            up(pointerId = 2)
        }
    }

    @Test
    fun cancellingAListThatGotAnotherOverscrollEffectDuringTheDragFreesThePane() {
        showLists(disableOverscroll = true)
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.runOnIdle { overscrollFactory = PlainOverscrollFactory }
        assertMoveIsRefused()
        composeRule.runOnIdle { isFirstEnabled = false }

        assertMoveTurnsThePage()
        scaffold.performTouchInput { up(pointerId = 1) }
    }

    // A list that has nothing left to scroll when its drag is cancelled still has to say that the drag was its own.
    @Test
    fun cancellingAListThatIsClearedAtTheSameTimeLeavesThePaneToTheOtherFinger() {
        showLists(secondContentHeight = 40.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            down(pointerId = 2, position = positionIn("second", y = 10.dp))
            repeat(3) { moveBy(pointerId = 2, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.runOnIdle {
            isFirstCleared = true
            isFirstEnabled = false
        }
        composeRule.waitForIdle()

        // The cancel has freed the first finger, so its lift changes nothing.
        scaffold.performTouchInput { up(pointerId = 1) }
        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    // The pane's own drag is handed on first, and then the list's, which is the one that the resting finger scrolls.
    @Test
    fun aFingerThatIsHandedThePanesDragAndThenAListsHoldsThePaneWhileItScrollsTheList() {
        showLists()
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("second", y = 160.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            down(pointerId = 2, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 2, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            down(pointerId = 3, position = positionIn("first", y = 80.dp))
            advanceEventTime(500)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput { up(pointerId = 2) }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            repeat(2) { moveBy(pointerId = 3, delta = Offset(0f, -20f), delayMillis = 100) }
        }

        composeRule.runOnIdle { assertTrue("the third finger must scroll the list", firstScroll.value > 0) }
        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 3)
        }
        assertMoveTurnsThePage()
    }

    @Test
    fun cancellingOneOfTwoListsThatHoldThePaneLeavesItToTheOther() {
        pullBothLists()
        composeRule.runOnIdle { isSecondEnabled = false }
        composeRule.waitForIdle()
        assertMoveIsRefused()

        // The first finger still holds the pane, so its lift is what frees it.
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveTurnsThePage()
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    @Test
    fun cancellingBothListsThatHoldThePaneFreesItUnderTheirFingers() {
        pullBothLists()
        composeRule.runOnIdle {
            isFirstEnabled = false
            isSecondEnabled = false
        }

        assertMoveTurnsThePage()
        scaffold.performTouchInput {
            up(pointerId = 1)
            up(pointerId = 2)
        }
    }

    @Test
    fun cancellingAHandedOverDragFreesThePaneUnderEveryRestingFinger() {
        dragFirstListUnderTwoRestingFingers()
        composeRule.runOnIdle { isFirstEnabled = false }

        assertMoveTurnsThePage()
        scaffold.performTouchInput {
            up(pointerId = 2)
            up(pointerId = 3)
        }
    }

    @Test
    fun pullingAShortListFromItsExpandedTouchTargetHoldsThePaneWhileAnotherFingerRestsInsideIt() {
        showLists(firstInitial = 10, firstHeight = 40.dp, firstTopGap = 16.dp)
        val expandedTop = positionIn("first", y = (-2).dp)
        val inside = positionIn("first", y = 20.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = expandedTop)
            down(pointerId = 2, position = inside)
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }

        composeRule.runOnIdle { assertEquals("the expanded touch target must scroll the list", 0, firstScroll.value) }
        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    @Test
    fun aMoveIsRefusedWhenTheOlderOfTwoGlidesStopsWhileTheOtherMovesThePane() {
        assertMoveWaitsForTheGlideThatMovesThePane(isPaneMovedByOlder = false)
    }

    @Test
    fun aMoveIsRefusedWhenTheNewerOfTwoGlidesStopsWhileTheOtherMovesThePane() {
        assertMoveWaitsForTheGlideThatMovesThePane(isPaneMovedByOlder = true)
    }

    @Test
    fun aShortListPulledFromItsExpandedTouchTargetHoldsThePaneForTheFingerThatGetsItsDrag() {
        showLists(firstInitial = 10, firstHeight = 40.dp, firstTopGap = 16.dp)
        val expandedTop = positionIn("first", y = (-2).dp)
        val inside = positionIn("first", y = 20.dp)

        scaffold.performTouchInput {
            down(pointerId = 1, position = expandedTop)
            down(pointerId = 2, position = inside)
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    // The list follows the second finger, which was pressed on it first, and nothing follows the third.
    @Test
    fun aMoveIsRefusedWhileAFingerThatWasHandedThePanesDragPullsAListAndAYoungerOneMovesAlongAndLifts() {
        showLists()
        val below = positionIn("second", y = 140.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = below)
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        val resting = positionIn("first", y = 30.dp)
        scaffold.performTouchInput {
            down(pointerId = 2, position = resting)
            down(pointerId = 3, position = resting + Offset(60f, 0f))
            advanceEventTime(500)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()

        scaffold.performTouchInput {
            repeat(2) {
                updatePointerBy(pointerId = 2, delta = Offset(0f, 40f))
                updatePointerBy(pointerId = 3, delta = Offset(0f, 40f))
                move(delayMillis = 100)
            }
            advanceEventTime(500)
            up(pointerId = 3)
        }
        assertMoveIsRefused()

        val before = positionIn("first", y = 0.dp)
        scaffold.performTouchInput { moveBy(pointerId = 2, delta = Offset(0f, 20f), delayMillis = 100) }
        composeRule.waitForIdle()
        assertTrue("the second finger must still pull the pane", positionIn("first", y = 0.dp).y > before.y)
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    // The knob takes the first finger, so the list beside it follows only the second one.
    @Test
    fun aFingerOnAControlBesideAShortListDoesNotHoldThePaneAfterAnotherOnePulledTheList() {
        showLists(firstHeight = 40.dp, hasKnobAboveFirst = true)
        val knob = positionIn("first", y = (-2).dp)
        val list = positionIn("first", y = 20.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = knob)
            down(pointerId = 2, position = list)
            repeat(3) {
                updatePointerBy(pointerId = 1, delta = Offset(20f, 1f))
                updatePointerBy(pointerId = 2, delta = Offset(0f, 20f))
                move(delayMillis = 100)
            }
        }
        assertMoveIsRefused()

        // A flick, because a fling without velocity frees any finger that seems to scroll the list.
        scaffold.performTouchInput {
            repeat(4) {
                updatePointerBy(pointerId = 1, delta = Offset(10f, 1f))
                updatePointerBy(pointerId = 2, delta = Offset(0f, 20f))
                move(delayMillis = 10)
            }
            up(pointerId = 2)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { state.primary.nextPage() }
        // The flick's own turn comes first, and then the move's.
        composeRule.runOnIdle { assertEquals("the pane is free", listOf(2 to 1, 1 to 2), turnedPages) }
        scaffold.performTouchInput { up(pointerId = 1) }
    }

    // The knob takes the second finger, so the list goes on with the third one when the first lifts.
    @Test
    fun aFingerOnAControlBesideAShortListDoesNotHoldThePaneAfterAnotherOneWasHandedTheListsDrag() {
        showLists(firstHeight = 40.dp, hasKnobAboveFirst = true)
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 20.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        val knob = positionIn("first", y = (-2).dp)
        val list = positionIn("first", y = 20.dp)
        scaffold.performTouchInput {
            down(pointerId = 2, position = knob)
            down(pointerId = 3, position = list)
            advanceEventTime(500)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()

        flickTogether(knobPointer = 2, listPointer = 3, distance = 20f)
        assertMoveTurnsThePageAfterAFlick()
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    // The list measures the third finger's drag from the first one's lift, so it leaves out the drift before that.
    @Test
    fun aFingerOnAControlBesideAShortListDoesNotHoldThePaneAfterTheListWentOnWithItsNextFinger() {
        showLists(firstHeight = 40.dp, hasKnobAboveFirst = true)
        val knob = positionIn("first", y = (-2).dp)
        val list = positionIn("first", y = 20.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = list)
            down(pointerId = 2, position = knob)
            down(pointerId = 3, position = list + Offset(40f, 0f))
            moveBy(pointerId = 3, delta = Offset(0f, 6f), delayMillis = 100)
            advanceEventTime(100)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()

        flickTogether(knobPointer = 2, listPointer = 3, distance = 24f)
        assertMoveTurnsThePageAfterAFlick()
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    // Lists that don't overflow don't name their scrolls. The first finger's drift on the second list isn't part of what
    // the knob's finger did, even though the two add up to the start of the first list's drag.
    @Test
    fun aFingerOnAControlDoesNotHoldThePaneAfterAnotherOnePulledAShortListAndAnEarlierOneDriftedOnTheNext() {
        showLists(hasKnobAboveFirst = true, firstContentHeight = 40.dp, secondContentHeight = 40.dp)
        val knob = positionIn("first", y = (-30).dp)
        val first = positionIn("first", y = 60.dp)
        val second = positionIn("second", y = 60.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = second)
            down(pointerId = 2, position = knob)
            down(pointerId = 3, position = first)
            moveBy(pointerId = 1, delta = Offset(0f, 4f), delayMillis = 100)
            advanceEventTime(100)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()

        scaffold.performTouchInput {
            repeat(4) {
                updatePointerBy(pointerId = 2, delta = Offset(0f, 20f))
                updatePointerBy(pointerId = 3, delta = Offset(0f, 24f))
                move(delayMillis = 10)
            }
            up(pointerId = 3)
        }
        composeRule.waitForIdle()
        assertMoveTurnsThePageAfterAFlick()
        scaffold.performTouchInput { up(pointerId = 2) }
    }

    // Rotating three stationary pointers many times before dragging must keep handover checks bounded.
    @Test
    fun rotatingThreeTouchesOnAListDoesNotFreezeThePaneBeforeDragging() {
        showLists()
        val list = positionIn("first", y = 60.dp)
        val before = positionIn("first", y = 0.dp)
        var oldest = 1
        scaffold.performTouchInput {
            down(pointerId = 1, position = list)
            down(pointerId = 2, position = list + Offset(20f, 0f))
            down(pointerId = 3, position = list + Offset(40f, 0f))
            var nextId = 4
            repeat(38) {
                up(pointerId = oldest)
                down(pointerId = nextId, position = list + Offset((nextId % 3) * 20f, 0f))
                oldest++
                nextId++
            }
            repeat(4) { moveBy(pointerId = oldest, delta = Offset(0f, 24f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        assertTrue("the drag must pull the pane", positionIn("first", y = 0.dp).y > before.y)
        assertMoveIsRefused()

        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = oldest)
            up(pointerId = oldest + 1)
            up(pointerId = oldest + 2)
        }
        assertMoveTurnsThePage()
    }

    // The first finger pulls the short list from above it while the second drags a control inside the list.
    @Test
    fun aShortListPulledFromItsExpandedTouchTargetHoldsThePaneWhileAControlInsideItIsDragged() {
        showLists(firstHeight = 40.dp, firstTopGap = 16.dp, hasKnobInsideFirst = true)
        val expandedTop = positionIn("first", y = (-2).dp)
        val knob = positionIn("first-knob", x = 40.dp, y = 20.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = expandedTop)
            down(pointerId = 2, position = knob)
            repeat(3) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, 20f))
                updatePointerBy(pointerId = 2, delta = Offset(-20f, 1f))
                move(delayMillis = 100)
            }
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveIsRefused()

        val before = positionIn("first", y = 0.dp)
        scaffold.performTouchInput { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        composeRule.waitForIdle()
        assertTrue("the first finger must still pull the pane", positionIn("first", y = 0.dp).y > before.y)
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveTurnsThePage()
    }

    // The control's finger drifted down before, so its travel matches the start of the first finger's pull.
    @Test
    fun aShortListPulledFromItsExpandedTouchTargetHoldsThePaneWhenAControlInsideItTravelledAsFar() {
        showLists(firstHeight = 40.dp, firstTopGap = 16.dp, hasKnobInsideFirst = true)
        val expandedTop = positionIn("first", y = (-2).dp)
        val knob = positionIn("first-knob", x = 40.dp, y = 20.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = expandedTop)
            down(pointerId = 2, position = knob)
            moveBy(pointerId = 2, delta = Offset(-20f, 30f))
        }
        composeRule.waitForIdle()
        scaffold.performTouchInput {
            advanceEventTime(500)
            updatePointerBy(pointerId = 1, delta = Offset(0f, 24f))
            updatePointerBy(pointerId = 2, delta = Offset(0f, -6f))
            move(delayMillis = 100)
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveIsRefused()
        scaffold.performTouchInput { up(pointerId = 1) }
    }

    // The control in the list takes only the second finger's first move, so the list's first scroll covers
    // more than one move.
    @Test
    fun aFingerOnAControlBesideAShortListDoesNotHoldThePaneAfterAControlInTheListLetAnotherOneGo() {
        showLists(firstHeight = 40.dp, hasKnobAboveFirst = true, hasKnobInsideFirst = true, isKnobLettingGo = true)
        val knobAbove = positionIn("first", y = (-2).dp)
        val knobInside = positionIn("first-knob", x = 40.dp, y = 20.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = knobAbove)
            down(pointerId = 2, position = knobInside)
            repeat(4) {
                updatePointerBy(pointerId = 1, delta = Offset(0f, 40f))
                updatePointerBy(pointerId = 2, delta = Offset(0f, 10f))
                move(delayMillis = 100)
            }
        }
        assertMoveIsRefused()

        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
        scaffold.performTouchInput { up(pointerId = 1) }
    }

    // A short clipping wrapper admits touches in its own 48dp touch target, so a pull below it still drags the list.
    @Test
    fun aShortClippedListPulledFromOutsideItsShortWrapperHoldsThePaneWhileAnotherFingerRestsInside() {
        showLists(firstHeight = 40.dp, firstClipHeight = 20.dp, firstTopGap = 16.dp)
        val belowWrapper = positionIn("first-clip", y = 22.dp)
        val insideWrapper = positionIn("first-clip", y = 10.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = belowWrapper)
            down(pointerId = 2, position = insideWrapper)
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        assertMoveIsRefused()

        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 1)
        }
        assertMoveIsRefused()
        scaffold.performTouchInput {
            advanceEventTime(500)
            up(pointerId = 2)
        }
        assertMoveTurnsThePage()
    }

    // The first finger drags the first list and the second finger the second one, and both pull the pane along.
    private fun pullBothLists(): List<Offset> {
        showLists()
        val fingers = listOf(positionIn("first", y = 10.dp), positionIn("second", y = 10.dp))
        scaffold.performTouchInput {
            fingers.forEachIndexed { index, position -> down(pointerId = index + 1, position = position) }
            repeat(3) { step ->
                fingers.forEachIndexed { index, position ->
                    val distance = Offset(0f, (step + 1) * (24f - index * 4))
                    updatePointerTo(pointerId = index + 1, position = position + distance)
                }
                move(delayMillis = 100)
            }
        }
        composeRule.waitForIdle()
        return listOf(positionIn("first", y = 50.dp), positionIn("second", y = 50.dp))
    }

    // The first finger pulls the pane with the first list and lifts, while the second and the third one rest there.
    private fun dragFirstListUnderTwoRestingFingers() {
        showLists()
        val first = positionIn("first", y = 10.dp)
        scaffold.performTouchInput {
            down(pointerId = 1, position = first)
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
        }
        composeRule.waitForIdle()
        val resting = positionIn("first", y = 50.dp)
        scaffold.performTouchInput {
            down(pointerId = 2, position = resting + Offset(40f, 0f))
            down(pointerId = 3, position = resting + Offset(80f, 0f))
            advanceEventTime(500)
            up(pointerId = 1)
        }
        composeRule.waitForIdle()
    }

    // The first finger pulls the pane with the first list, and the second one scrolls inside the second list.
    private fun assertCancellingTheHoldingListFreesThePane() {
        composeRule.runOnIdle { secondScroll.dispatchRawDelta(500f) }
        scaffold.performTouchInput {
            down(pointerId = 1, position = positionIn("first", y = 10.dp))
            repeat(3) { moveBy(pointerId = 1, delta = Offset(0f, 20f), delayMillis = 100) }
            down(pointerId = 2, position = positionIn("second", y = 80.dp))
            repeat(3) { moveBy(pointerId = 2, delta = Offset(0f, -20f), delayMillis = 100) }
        }
        assertMoveIsRefused()
        composeRule.runOnIdle { isFirstEnabled = false }

        assertMoveTurnsThePage()
        scaffold.performTouchInput {
            up(pointerId = 1)
            up(pointerId = 2)
        }
    }

    // The first list's glide stops inside the list while the second one is still pulling the pane along.
    private fun assertMoveWaitsForTheGlideThatMovesThePane(isPaneMovedByOlder: Boolean) {
        showLists()
        // Both glides start inside their lists, and the second list soon hands its glide to the pane.
        composeRule.runOnIdle { secondScroll.dispatchRawDelta(secondScroll.maxValue - 400f) }
        val glideInside = {
            scaffold.performTouchInput {
                down(positionIn("first", y = 100.dp))
                repeat(5) { moveBy(Offset(0f, -10f), delayMillis = 20) }
                up()
            }
        }
        val glideThePane = {
            scaffold.performTouchInput {
                down(positionIn("second", y = 110.dp))
                repeat(5) { moveBy(Offset(0f, -20f), delayMillis = 5) }
                up()
            }
        }

        composeRule.mainClock.autoAdvance = false
        try {
            if (isPaneMovedByOlder) glideThePane() else glideInside()
            if (isPaneMovedByOlder) glideInside() else glideThePane()
            var frames = 0
            while (firstScroll.isScrollInProgress && frames < 200) {
                composeRule.mainClock.advanceTimeByFrame()
                frames++
            }
            assertTrue("the first glide must have run and stopped", frames > 0 && !firstScroll.isScrollInProgress)
            assertTrue("the second glide must still run", secondScroll.isScrollInProgress)
            assertTrue("the second list must be at its end", !secondScroll.canScrollForward)
            state.primary.nextPage()
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("the pane is still moving", emptyList<Pair<Int, Int>>(), turnedPages)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    // The list still glides inside itself when the page turns, and has room to spare for the pane at its end.
    private fun assertGlideLeavesThePaneAlone(snap: Boolean) {
        showLists(paging = RisoPaging(overlap = 0.dp, snap = snap), firstInitial = 200)

        composeRule.mainClock.autoAdvance = false
        try {
            scaffold.performTouchInput {
                down(positionIn("first", y = 10.dp))
                repeat(5) { moveBy(Offset(0f, 22f), delayMillis = 10) }
                up()
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            assertTrue("the list must be gliding", firstScroll.isScrollInProgress)
            assertTrue("the list must have room left", firstScroll.canScrollBackward)
            state.primary.nextPage()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle {
            assertEquals("the list must have reached its end", 0, firstScroll.value)
            assertEquals(listOf(2 to 3), turnedPages)
            assertEquals(3, state.primary.page?.number)
        }
    }

    // Lifts only the finger on the list, and fast, because a fling without velocity frees any finger that seems to
    // scroll the list.
    private fun flickTogether(knobPointer: Int, listPointer: Int, distance: Float) {
        scaffold.performTouchInput {
            repeat(4) {
                updatePointerBy(pointerId = knobPointer, delta = Offset(0f, distance))
                updatePointerBy(pointerId = listPointer, delta = Offset(0f, distance))
                move(delayMillis = 10)
            }
            up(pointerId = listPointer)
        }
        composeRule.waitForIdle()
    }

    // The flick's own turn comes first, and then the move's.
    private fun assertMoveTurnsThePageAfterAFlick() {
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertEquals("the pane is free", listOf(2 to 1, 1 to 2), turnedPages) }
    }

    // A move from between two pages can end on the page that the pane was on, so the pane mustn't move at all.
    private fun assertMoveIsRefused() {
        composeRule.waitForIdle()
        val before = turnedPages
        val page = state.primary.page
        val position = positionIn("second", y = 0.dp)
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle {
            assertEquals("the pane is still held", before, turnedPages)
            assertEquals(page, state.primary.page)
        }
        assertEquals("the pane must stay where the drag left it", position, positionIn("second", y = 0.dp))
    }

    private fun assertMoveTurnsThePage() {
        composeRule.waitForIdle()
        val count = turns.size
        composeRule.runOnIdle { state.primary.nextPage() }
        composeRule.runOnIdle { assertEquals("the pane is free", count + 1, turns.size) }
    }

    private fun positionIn(tag: String, x: Dp = 100.dp, y: Dp): Offset {
        val pane = scaffold.getUnclippedBoundsInRoot()
        val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        return with(composeRule.density) {
            Offset(x = (bounds.left - pane.left + x).toPx(), y = (bounds.top - pane.top + y).toPx())
        }
    }

    private fun showLists(
        paging: RisoPaging = RisoPaging(overlap = 0.dp),
        firstInitial: Int = 0,
        firstHeight: Dp = 120.dp,
        firstClipHeight: Dp? = null,
        firstTopGap: Dp = 0.dp,
        hasKnobAboveFirst: Boolean = false,
        hasKnobInsideFirst: Boolean = false,
        isKnobLettingGo: Boolean = false,
        firstContentHeight: Dp = 6000.dp,
        secondContentHeight: Dp = 6000.dp,
        isRisoScroll: Boolean = false,
        hasNestedSideways: Boolean = false,
        disableOverscroll: Boolean = false,
    ) {
        composeRule.setContent {
            val content: @Composable () -> Unit = {
                RisoTheme {
                    RisoScaffold(
                        primaryPane = {
                            Lists(
                                firstHeight = firstHeight,
                                firstClipHeight = firstClipHeight,
                                firstTopGap = firstTopGap,
                                hasKnobAboveFirst = hasKnobAboveFirst,
                                hasKnobInsideFirst = hasKnobInsideFirst,
                                isKnobLettingGo = isKnobLettingGo,
                                firstContentHeight = firstContentHeight,
                                secondContentHeight = secondContentHeight,
                                isRisoScroll = isRisoScroll,
                                hasNestedSideways = hasNestedSideways,
                            )
                        },
                        modifier = Modifier.size(width = 300.dp, height = 480.dp).testTag("scaffold"),
                        paging = paging,
                        pageButtons = false,
                        pagingState = state,
                        onPageTurn = { turns += it },
                    )
                }
            }
            if (disableOverscroll) {
                CompositionLocalProvider(LocalOverscrollFactory provides overscrollFactory, content = content)
            } else {
                content()
            }
        }
        composeRule.runOnIdle {
            firstScroll.dispatchRawDelta(firstInitial.toFloat())
            state.primary.nextPage()
        }
        composeRule.runOnIdle {
            assertEquals(2, state.primary.page?.number)
            turns.clear()
        }
    }

    @Composable
    private fun Lists(
        firstHeight: Dp,
        firstClipHeight: Dp?,
        firstTopGap: Dp,
        hasKnobAboveFirst: Boolean,
        hasKnobInsideFirst: Boolean,
        isKnobLettingGo: Boolean,
        firstContentHeight: Dp,
        secondContentHeight: Dp,
        isRisoScroll: Boolean,
        hasNestedSideways: Boolean,
    ) {
        Column {
            Spacer(Modifier.height(416.dp))
            Row(Modifier.testTag("sideways").fillMaxWidth().height(80.dp).horizontalScroll(rememberScrollState())) {
                Spacer(Modifier.size(width = 1000.dp, height = 80.dp))
            }
            if (firstTopGap > 0.dp) Spacer(Modifier.height(firstTopGap))
            if (hasKnobAboveFirst) {
                Spacer(
                    Modifier.fillMaxWidth().height(40.dp)
                        .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } },
                )
            }
            if (isFirstShown) {
                val firstList: @Composable (Modifier) -> Unit = { sizeModifier ->
                    Column(
                        sizeModifier.testTag("first").fillMaxWidth()
                            .listScroll(firstScroll, isEnabled = isFirstEnabled, isRiso = isRisoScroll),
                    ) {
                        if (hasKnobInsideFirst) {
                            Row(Modifier.fillMaxWidth().height(firstHeight)) {
                                Spacer(Modifier.weight(1f).height(firstHeight))
                                Spacer(
                                    Modifier.testTag("first-knob").weight(1f).height(firstHeight)
                                        .pointerInput(isKnobLettingGo) {
                                            if (isKnobLettingGo) {
                                                consumeFirstMoves()
                                            } else {
                                                detectDragGestures { change, _ -> change.consume() }
                                            }
                                        },
                                )
                            }
                        }
                        if (hasNestedSideways) {
                            Row(
                                Modifier.testTag("nested-sideways").fillMaxWidth().height(60.dp)
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                Spacer(Modifier.size(width = 1000.dp, height = 60.dp))
                            }
                        }
                        Spacer(Modifier.width(100.dp).height(if (isFirstCleared) 0.dp else firstContentHeight))
                    }
                }
                if (firstClipHeight != null) {
                    Box(Modifier.testTag("first-clip").fillMaxWidth().height(firstClipHeight).clipToBounds()) {
                        firstList(Modifier.requiredHeight(firstHeight))
                    }
                    Spacer(Modifier.height(16.dp))
                } else {
                    firstList(Modifier.height(firstHeight))
                }
            } else {
                Spacer(Modifier.height(firstHeight))
            }
            Column(
                Modifier.testTag("second").fillMaxWidth().height(120.dp)
                    .listScroll(secondScroll, isEnabled = isSecondEnabled, isRiso = isRisoScroll),
            ) {
                Spacer(Modifier.width(100.dp).height(secondContentHeight))
            }
            Spacer(Modifier.height(2000.dp))
        }
    }

    private suspend fun PointerInputScope.consumeFirstMoves() = awaitEachGesture {
        awaitFirstDown()
        awaitPointerEvent().changes.forEach { it.consume() }
    }

    @Composable
    private fun Modifier.listScroll(state: ScrollState, isEnabled: Boolean, isRiso: Boolean): Modifier =
        if (isRiso) risoVerticalScroll(state, enabled = isEnabled) else verticalScroll(state, enabled = isEnabled)

    private data object PlainOverscrollFactory : OverscrollFactory {
        override fun createOverscrollEffect(): OverscrollEffect = PlainOverscrollEffect()
    }

    private class PlainOverscrollEffect : OverscrollEffect {
        override val isInProgress = false
        override val node = object : Modifier.Node() {}

        override fun applyToScroll(
            delta: Offset,
            source: NestedScrollSource,
            performScroll: (Offset) -> Offset,
        ): Offset = performScroll(delta)

        override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
            val _ = performFling(velocity)
        }
    }
}
