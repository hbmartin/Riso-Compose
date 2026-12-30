package me.haroldmartin.riso

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val LIST = Modifier.size(width = 240.dp, height = 156.dp).testTag("list")

// Turning pages: what a page holds, and every way to turn it. The list is 156dp tall: 100dp of rows above the 48dp page
// buttons and their gap.
@RunWith(AndroidJUnit4::class)
class RisoPagedColumnTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = RisoPagedListState()
    private val turns = mutableListOf<RisoListPosition>()
    private lateinit var inputMode: InputModeManager

    @Test
    fun turnsWholeRowsAndSlicesOfATallRow() {
        showRows(heights = listOf(40, 60, 60, 230, 30))
        assertEquals(
            RisoListPosition(firstIndex = 0, lastIndex = 1, itemCount = 5, hasPrevious = false, hasNext = true),
            state.position,
        )

        goForward()
        assertShown(2)
        row(3).assertIsNotDisplayed()
        // The tall row takes three pages, which all report the same item.
        repeat(3) {
            goForward()
            assertShown(3)
            assertEquals(3 to 3, state.position?.run { firstIndex to lastIndex })
        }
        goForward()
        assertShown(4)
        assertEquals(false, state.hasNext)
        goForward()

        assertEquals(listOf(2, 3, 3, 3, 4), turns.map { it.firstIndex })
        repeat(5) { goBack() }
        assertEquals(listOf(3, 3, 3, 2, 0), turns.drop(5).map { it.firstIndex })
        assertEquals(false, state.hasPrevious)
    }

    // Filling a page upward from its end can break rows differently than downward from its start did.
    @Test
    fun goingBackShowsThePagesTheReaderCameFrom() {
        showRows(heights = listOf(60, 60, 30, 60, 30, 60, 60))
        val forward = generateSequence { state.position?.firstIndex.also { goForward() } }.take(4).toList()

        val back = generateSequence { state.position?.firstIndex.also { goBack() } }.take(4).toList()

        assertEquals(listOf(0, 1, 3, 5), forward)
        assertEquals(listOf(6, 5, 3, 1), back)
    }

    @Test
    fun movesAskedForTogetherEachTurnAPageInOrder() {
        showRows(heights = List(10) { 60 })

        composeRule.runOnIdle {
            repeat(3) { state.nextPage() }
            state.previousPage()
        }

        composeRule.runOnIdle { assertEquals(listOf(1, 2, 3, 2), turns.map { it.firstIndex }) }
    }

    @Test
    fun callbackRunsOnceThePageHasTurned() {
        val published = mutableListOf<RisoListPosition?>()
        showRows(heights = List(4) { 60 }) { published += state.position }

        goForward()

        assertEquals(turns, published)
        assertEquals(1, turns.single().firstIndex)
    }

    @Test
    fun showItemStartsThePageAtTheItem() {
        showRows(heights = List(20) { 50 })

        composeRule.runOnIdle { state.showItem(7) }
        composeRule.runOnIdle { assertEquals(7 to 8, state.position?.run { firstIndex to lastIndex }) }
        // An item too near the end to fill a page shows on the last full one, and so does an index past the end.
        composeRule.runOnIdle { state.showItem(19) }
        composeRule.runOnIdle { assertEquals(18 to 19, state.position?.run { firstIndex to lastIndex }) }
        composeRule.runOnIdle { state.showItem(900) }
        composeRule.runOnIdle {
            assertEquals(18, state.position?.firstIndex)
            assertEquals(listOf(7, 18), turns.map { it.firstIndex })
            assertThrows(IllegalArgumentException::class.java) { state.showItem(-1) }
        }
        goBack()
        assertEquals(16, state.position?.firstIndex)
    }

    // Like showItem, so a list short enough to show whole never opens in the middle.
    @Test
    fun aListOpensAtItsInitialItem() {
        val states = mapOf(3 to RisoPagedListState(initialIndex = 3), 40 to RisoPagedListState(initialIndex = 3))
        composeRule.setContent {
            RisoTheme {
                Column {
                    states.forEach { (count, state) ->
                        RisoPagedColumn(
                            items = (0 until count).toList(),
                            itemKey = { it },
                            modifier = Modifier.size(200.dp),
                            state = state,
                        ) { Box(modifier = Modifier.height(20.dp)) }
                    }
                }
            }
        }

        composeRule.runOnIdle { assertEquals(listOf(0, 3), states.values.map { it.position?.firstIndex }) }
    }

    @Test
    fun pageButtonsAppearOnlyWhileThereIsAnotherPage() {
        var heights by mutableStateOf(listOf(60, 60))
        composeRule.setContent { RisoTheme { Rows(heights = heights, modifier = LIST) } }
        val next = composeRule.onNodeWithContentDescription("Next page")
        next.performClick()
        assertShown(1)
        composeRule.onNodeWithContentDescription("Previous page").performClick()
        assertShown(0)
        val top = row(0).fetchSemanticsNode().positionInRoot

        composeRule.runOnIdle { heights = listOf(60) }

        next.assertIsNotDisplayed()
        assertEquals(top, row(0).fetchSemanticsNode().positionInRoot)
    }

    @Test
    fun aListTooSmallForButtonsKeepsItsRows() {
        composeRule.setContent {
            RisoTheme { Rows(heights = listOf(60, 60), modifier = Modifier.size(width = 240.dp, height = 90.dp)) }
        }

        assertShown(0)
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()
        assertEquals(true, state.hasNext)
    }

    @Test
    fun keysTurnPagesAndFocusMovesToTheNewPage() {
        showRows(heights = List(6) { 50 })
        requestKeyboardFocus(0)

        listOf(Key.PageDown to 2, Key.VolumeDown to 4, Key.PageUp to 2, Key.VolumeUp to 0).forEach { (key, first) ->
            composeRule.onNodeWithTag("list").performKeyInput { pressKey(key) }
            composeRule.runOnIdle { assertEquals("$key", first, state.position?.firstIndex) }
            row(first).assertIsFocused()
        }
    }

    // A held key repeats without a release in between, while each turn removes the focused row.
    @Test
    fun aHeldKeyKeepsTurningPages() {
        showRows(heights = List(12) { 50 })
        requestKeyboardFocus(1)

        composeRule.onNodeWithTag("list").performKeyInput {
            keyDown(Key.PageDown)
            advanceEventTime(1_000)
            keyUp(Key.PageDown)
        }

        composeRule.runOnIdle { assertEquals(false, state.hasNext) }
        row(10).assertIsFocused()
    }

    @Test
    fun aKeyThatCannotTurnThePagePassesOn() {
        var isHandlingKeys by mutableStateOf(true)
        val passed = mutableListOf<Key>()
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.onKeyEvent { passed += it.key; false }) {
                    Rows(heights = listOf(60, 60), modifier = LIST, keys = isHandlingKeys)
                }
            }
        }
        requestKeyboardFocus(0)
        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.VolumeUp) }
        assertEquals(listOf(Key.VolumeUp, Key.VolumeUp), passed)
        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.VolumeDown) }
        assertEquals(2, passed.size)
        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.VolumeDown) }
        assertEquals(4, passed.size)

        composeRule.runOnIdle { isHandlingKeys = false }
        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.PageUp) }
        assertEquals(6, passed.size)
        assertEquals(1, state.position?.firstIndex)
    }

    @Test
    fun aSwipeTurnsOnePageWhenItEnds() {
        showRows(heights = List(4) { 60 })
        val list = composeRule.onNodeWithTag("list")
        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f), delayMillis = 50)
        }
        assertShown(0)
        assertTrue(turns.isEmpty())

        list.performTouchInput { up() }

        assertShown(1)
        assertEquals(1, turns.size)
    }

    @Test
    fun movingTheFingerBackTakesTheSwipeBack() {
        showRows(heights = List(4) { 60 })

        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f), delayMillis = 50)
            moveTo(Offset(center.x, 88f), delayMillis = 50)
            up()
        }

        assertShown(0)
        assertTrue(turns.isEmpty())
    }

    // Compose carries a drag on with a finger that's still down when the first one lifts, wherever that finger is.
    @Test
    fun aSecondFingerCarriesTheSwipeOnInItsDirection() {
        showRows(heights = List(6) { 60 })
        goForward()
        turns.clear()

        composeRule.onNodeWithTag("list").performTouchInput {
            down(pointerId = 0, position = Offset(center.x, 50f))
            down(pointerId = 1, position = Offset(center.x, 95f))
            moveTo(pointerId = 0, position = Offset(center.x, 10f), delayMillis = 50)
            up(pointerId = 0)
            moveTo(pointerId = 1, position = Offset(center.x, 85f), delayMillis = 50)
            up(pointerId = 1)
        }

        composeRule.runOnIdle { assertEquals(listOf(2), turns.map { it.firstIndex }) }
    }

    // The second finger can take over before the first has gone far enough to start the swipe.
    @Test
    fun aSecondFingerCanStartTheSwipe() {
        showRows(heights = List(6) { 60 })
        goForward()
        turns.clear()

        composeRule.onNodeWithTag("list").performTouchInput {
            down(pointerId = 0, position = Offset(center.x, 10f))
            down(pointerId = 1, position = Offset(center.x, 95f))
            up(pointerId = 0)
            repeat(2) { moveBy(pointerId = 1, delta = Offset(0f, -15f), delayMillis = 50) }
            up(pointerId = 1)
        }

        composeRule.runOnIdle { assertEquals(listOf(2), turns.map { it.firstIndex }) }
    }

    // The distance between two fingers isn't speed.
    @Test
    fun changingFingersIsNotAFling() {
        showRows(heights = List(6) { 60 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        goForward()
        turns.clear()

        composeRule.onNodeWithTag("list").performTouchInput {
            down(pointerId = 0, position = Offset(center.x, 40f))
            down(pointerId = 1, position = Offset(center.x, 95f))
            repeat(4) { moveBy(pointerId = 0, delta = Offset(0f, -5f), delayMillis = 100) }
            up(pointerId = 0)
            repeat(4) { moveBy(pointerId = 1, delta = Offset(0f, -1f), delayMillis = 10) }
            up(pointerId = 1)
        }

        assertShown(1)
        composeRule.runOnIdle { assertTrue(turns.isEmpty()) }
    }

    // However far the finger went, bringing it back to where it started takes the swipe back.
    @Test
    fun aSwipePastAWholePageCanBeTakenBack() {
        showRows(heights = List(6) { 60 })
        goForward()
        turns.clear()

        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, -160f), delayMillis = 50)
            moveTo(Offset(center.x, 90f), delayMillis = 50)
            up()
        }

        assertShown(1)
        assertTrue(turns.isEmpty())

        // Returning just past where the finger started is still within touch slop and must not turn the other way.
        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, -160f), delayMillis = 50)
            moveTo(Offset(center.x, 92f), delayMillis = 50)
            up()
        }

        assertShown(1)
        assertTrue(turns.isEmpty())
    }

    @Test
    fun followFingerSwipePastAWholePageCanBeTakenBack() {
        showRows(heights = List(6) { 60 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        goForward()
        turns.clear()
        val list = composeRule.onNodeWithTag("list")
        val top = row(1).fetchSemanticsNode().positionInRoot.y

        for (endY in listOf(80f, 90f, 92f)) {
            list.performTouchInput {
                down(Offset(center.x, 90f))
                moveTo(Offset(center.x, -160f), delayMillis = 50)
                moveTo(Offset(center.x, endY), delayMillis = 50)
            }
            // Stopping within touch slop of the start must not uncover the previous page.
            assertEquals("at $endY", top, row(1).fetchSemanticsNode().positionInRoot.y, 0.5f)
            list.performTouchInput { up() }
            assertShown(1)
            assertTrue("turned on return to $endY: $turns", turns.isEmpty())
        }
    }

    // The first and last page have nothing to uncover on one side. Pulling that way does nothing, but turning around in
    // the same gesture starts a swipe from there.
    @Test
    fun followFingerFollowsAFingerThatTurnsAround() {
        showRows(heights = List(2) { 60 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("list")
        val top = row(0).fetchSemanticsNode().positionInRoot.y

        list.performTouchInput {
            down(Offset(center.x, 30f))
            repeat(3) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, -20f), delayMillis = 50) }
        }
        assertTrue(row(0).fetchSemanticsNode().positionInRoot.y < top)
        list.performTouchInput {
            repeat(3) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            up()
        }
        assertShown(1)

        list.performTouchInput {
            down(Offset(center.x, 70f))
            repeat(3) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, 20f), delayMillis = 50) }
        }
        assertTrue(row(1).fetchSemanticsNode().positionInRoot.y > top)
        list.performTouchInput {
            repeat(3) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            up()
        }
        assertShown(0)
    }

    @Test
    fun onReleaseTurnsPageAfterTurningAroundAtAnEdge() {
        showRows(heights = List(2) { 60 })
        val list = composeRule.onNodeWithTag("list")

        // Pull down 60 px in the blocked direction, then swipe up only 40 px: still turns from the turnaround.
        list.performTouchInput {
            down(Offset(center.x, 30f))
            repeat(3) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            up()
        }
        assertShown(1)

        // Same from the last page: pull up 60 px, then swipe down 40 px.
        list.performTouchInput {
            down(Offset(center.x, 70f))
            repeat(3) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            up()
        }
        assertShown(0)

        // Returning back to the turnaround point cancels the swipe.
        turns.clear()
        list.performTouchInput {
            down(Offset(center.x, 30f))
            repeat(3) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            up()
        }
        assertShown(0)
        assertTrue(turns.isEmpty())
    }

    // A finger drifts back a little as it lifts from a pull. That isn't a swipe the other way, however quick it is.
    @Test
    fun aRecoilAfterABlockedPullDoesNotTurnThePage() {
        lateinit var viewConfig: ViewConfiguration
        var mode by mutableStateOf(RisoPageSwipeMode.OnRelease)
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(2) { 60 }, modifier = LIST, swipeMode = mode) }
        }
        val slop = viewConfig.touchSlop

        for (swipeMode in listOf(RisoPageSwipeMode.OnRelease, RisoPageSwipeMode.FollowFinger)) {
            composeRule.runOnIdle { mode = swipeMode }
            for ((index, blocked) in listOf(0 to 1f, 1 to -1f)) {
                for ((recoil, expected) in listOf(1f to index, 1.25f to index, 1.9f to index, 2f to 1 - index)) {
                    if (index == 0) goBack() else goForward()
                    composeRule.onNodeWithTag("list").performTouchInput {
                        down(center)
                        repeat(10) { moveBy(Offset(0f, blocked * 30f), delayMillis = 20) }
                        moveBy(Offset(0f, -blocked * slop * recoil), delayMillis = 20)
                        up()
                    }
                    composeRule.runOnIdle {
                        assertEquals("$swipeMode on $index, $recoil slop", expected, state.position?.firstIndex)
                    }
                }
            }
        }
    }

    @Test
    fun followFingerDoesNotFlingOnASlowReversalAfterBlockedPull() {
        lateinit var viewConfig: ViewConfiguration
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(2) { 60 }, modifier = LIST, swipeMode = RisoPageSwipeMode.FollowFinger) }
        }
        val slop = viewConfig.touchSlop
        val list = composeRule.onNodeWithTag("list")

        // Reverse at 375 px/s (< 400 px/s) for only a few pixels past touch slop: must not turn.
        list.performTouchInput {
            down(Offset(center.x, 30f))
            moveBy(Offset(0f, 20f), delayMillis = 8)
            moveBy(Offset(0f, -(slop + 1f)), delayMillis = 24)
            moveBy(Offset(0f, -2.625f), delayMillis = 7)
            up()
        }

        assertShown(0)
        assertTrue(turns.isEmpty())
    }

    @Test
    fun followFingerDoesNotFlingAfterRestingBeforeLift() {
        showRows(heights = List(2) { 60 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("list")

        // Pull quickly less than half a page, then rest for 500ms before lifting: must settle back to page 0.
        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 55f), delayMillis = 10)
            advanceEventTime(500)
            up()
        }

        assertShown(0)
        assertTrue(turns.isEmpty())
    }

    @Test
    fun followFingerFlingsAfterABlockedPull() {
        showRows(heights = List(2) { 60 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("list")

        // Fast short upward flick (-40 px in 10 ms) immediately after a blocked downward pull.
        list.performTouchInput {
            down(Offset(center.x, 30f))
            moveBy(Offset(0f, 50f), delayMillis = 15)
            moveBy(Offset(0f, -40f), delayMillis = 10)
            up()
        }
        assertShown(1)

        // Same after a blocked pull longer than VelocityTracker's 40 ms stop window.
        list.performTouchInput {
            down(Offset(center.x, 70f))
            moveBy(Offset(0f, -50f), delayMillis = 50)
            moveBy(Offset(0f, 40f), delayMillis = 10)
            up()
        }
        assertShown(0)
    }

    @Test
    fun followFingerMeasuresReversalFromTheFarthestBlockedPoint() {
        lateinit var viewConfig: ViewConfiguration
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(2) { 60 }, modifier = LIST, swipeMode = RisoPageSwipeMode.FollowFinger) }
        }
        val slop = viewConfig.touchSlop
        val list = composeRule.onNodeWithTag("list")
        val top = row(0).fetchSemanticsNode().positionInRoot.y

        // End the blocked pull with a sub-slop step, then slowly reverse 53 px past slop from that turnaround.
        list.performTouchInput {
            down(Offset(center.x, 30f))
            moveBy(Offset(0f, 20f), delayMillis = 50)
            moveBy(Offset(0f, 20f), delayMillis = 50)
            moveBy(Offset(0f, slop * 0.625f), delayMillis = 50)
            moveBy(Offset(0f, -20f), delayMillis = 50)
            moveBy(Offset(0f, -20f), delayMillis = 50)
            moveBy(Offset(0f, -(13f + slop)), delayMillis = 50)
        }
        assertEquals(top - 53f, row(0).fetchSemanticsNode().positionInRoot.y, 1f)
        list.performTouchInput { up() }
        assertShown(1)
    }

    @Test
    fun followFingerCancelAfterTurnaroundReturnsWithoutTurning() {
        showRows(heights = List(2) { 60 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("list")
        val top = row(0).fetchSemanticsNode().positionInRoot.y

        list.performTouchInput {
            down(Offset(center.x, 30f))
            repeat(3) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            repeat(2) { moveBy(Offset(0f, -20f), delayMillis = 50) }
        }
        assertTrue(row(0).fetchSemanticsNode().positionInRoot.y < top)
        list.performTouchInput {
            repeat(2) { moveBy(Offset(0f, 20f), delayMillis = 50) }
        }
        assertEquals(top, row(0).fetchSemanticsNode().positionInRoot.y, 0.5f)
        list.performTouchInput { up() }

        assertShown(0)
        assertTrue(turns.isEmpty())
    }

    // The first and last page have no page on one side. A finger that wobbles that way within touch slop still taps.
    @Test
    fun aWobblyTapOnAnEdgePageClicksTheRow() {
        lateinit var viewConfig: ViewConfiguration
        var mode by mutableStateOf(RisoPageSwipeMode.OnRelease)
        val clicks = mutableListOf<Int>()
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme {
                Rows(heights = List(2) { 60 }, modifier = LIST, swipeMode = mode, onRowClick = { clicks += it })
            }
        }
        val slop = viewConfig.touchSlop

        for (swipeMode in listOf(RisoPageSwipeMode.OnRelease, RisoPageSwipeMode.FollowFinger)) {
            composeRule.runOnIdle { mode = swipeMode }
            for ((index, blocked) in listOf(0 to 1f, 1 to -1f)) {
                if (index == 0) goBack() else goForward()
                clicks.clear()
                turns.clear()
                row(index).performTouchInput {
                    down(center)
                    moveBy(Offset(0f, blocked * slop * 0.75f), delayMillis = 50)
                    moveBy(Offset(0f, -blocked * slop * 1.25f), delayMillis = 50)
                    up()
                }
                assertShown(index)
                composeRule.runOnIdle {
                    assertEquals("$swipeMode on $index", listOf(index), clicks)
                    assertTrue("$swipeMode on $index: $turns", turns.isEmpty())
                }
            }
        }
    }

    // The same wobble before a swipe doesn't stop it.
    @Test
    fun aSwipeAfterAWobbleOnAnEdgePageStillTurnsThePage() {
        lateinit var viewConfig: ViewConfiguration
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(2) { 60 }, modifier = LIST) }
        }
        val slop = viewConfig.touchSlop
        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(center.x, 50f))
            moveBy(Offset(0f, slop * 0.75f), delayMillis = 50)
            repeat(2) { moveBy(Offset(0f, -slop), delayMillis = 50) }
            up()
        }
        assertShown(1)
    }

    // At touch slop the list takes the gesture from the row, so it has to act on it.
    @Test
    fun aSwipeOfExactlyTouchSlopTurnsThePage() {
        lateinit var viewConfig: ViewConfiguration
        val clicks = mutableListOf<Int>()
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(2) { 60 }, modifier = LIST, onRowClick = { clicks += it }) }
        }
        val slop = viewConfig.touchSlop

        for ((index, delta) in listOf(0 to -slop, 1 to slop)) {
            assertShown(index)
            row(index).performTouchInput {
                down(center)
                moveBy(Offset(0f, delta), delayMillis = 50)
                up()
            }
            assertShown(1 - index)
        }
        assertTrue("$clicks", clicks.isEmpty())
    }

    @Test
    fun stepsMatchingTouchSlopExactlyStillTurnThePage() {
        lateinit var viewConfig: ViewConfiguration
        var mode by mutableStateOf(RisoPageSwipeMode.OnRelease)
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(2) { 60 }, modifier = LIST, swipeMode = mode) }
        }
        val slop = viewConfig.touchSlop
        val list = composeRule.onNodeWithTag("list")

        list.performTouchInput {
            down(Offset(center.x, 90f))
            repeat(8) { moveBy(Offset(0f, -slop), delayMillis = 50) }
            up()
        }
        assertShown(1)

        mode = RisoPageSwipeMode.FollowFinger
        composeRule.waitForIdle()
        list.performTouchInput {
            down(Offset(center.x, 10f))
            repeat(8) { moveBy(Offset(0f, slop), delayMillis = 50) }
            up()
        }
        assertShown(0)
    }

    @Test
    fun followFingerMovesTheRowsAndCancellingReturnsThem() {
        showRows(heights = List(3) { 80 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("list")
        val top = row(0).fetchSemanticsNode().positionInRoot.y

        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f), delayMillis = 50)
        }
        assertTrue(row(0).fetchSemanticsNode().positionInRoot.y < top)
        // The next page follows, one page below.
        assertEquals(
            100f,
            row(1).fetchSemanticsNode().positionInRoot.y - row(0).fetchSemanticsNode().positionInRoot.y,
            0.5f,
        )
        list.performTouchInput { cancel() }
        assertEquals(top, row(0).fetchSemanticsNode().positionInRoot.y)
        assertTrue(turns.isEmpty())

        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 10f), delayMillis = 50)
            up()
        }
        assertShown(1)
        assertEquals(top, row(1).fetchSemanticsNode().positionInRoot.y)
    }

    // Between two slices of one tall row, the page and the one the finger uncovers hold the same row.
    @Test
    fun followFingerMovesThroughATallRow() {
        showRows(heights = listOf(230, 30), swipeMode = RisoPageSwipeMode.FollowFinger)
        val list = composeRule.onNodeWithTag("list")
        val top = row(0).fetchSemanticsNode().positionInRoot.y

        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 10f), delayMillis = 50)
        }
        assertTrue(row(0).fetchSemanticsNode().positionInRoot.y < top)
        list.performTouchInput { up() }
        assertEquals(top - 100f, row(0).fetchSemanticsNode().positionInRoot.y, 0.5f)

        list.performTouchInput {
            down(Offset(center.x, 10f))
            moveTo(Offset(center.x, 90f), delayMillis = 50)
        }
        assertTrue(row(0).fetchSemanticsNode().positionInRoot.y > top - 100f)
        list.performTouchInput { up() }
        assertEquals(top, row(0).fetchSemanticsNode().positionInRoot.y, 0.5f)
    }

    // After a jump, the page before isn't one the reader came from. It fills up from the first item, and so can hold
    // rows that are on this page too.
    @Test
    fun followFingerUncoversAPageThatSharesRows() {
        showRows(heights = List(4) { 40 }, swipeMode = RisoPageSwipeMode.FollowFinger)
        composeRule.runOnIdle { state.showItem(1) }
        assertShown(1)
        val list = composeRule.onNodeWithTag("list")
        val top = row(1).fetchSemanticsNode().positionInRoot.y

        list.performTouchInput {
            down(Offset(center.x, 10f))
            moveTo(Offset(center.x, 90f), delayMillis = 50)
        }
        assertTrue(row(1).fetchSemanticsNode().positionInRoot.y > top)
        assertEquals(
            100f,
            row(1).fetchSemanticsNode().positionInRoot.y - row(0).fetchSemanticsNode().positionInRoot.y,
            0.5f,
        )
        list.performTouchInput { up() }

        assertShown(0)
        assertShown(1)
        assertEquals(top, row(0).fetchSemanticsNode().positionInRoot.y, 0.5f)
        assertEquals(top + 40f, row(1).fetchSemanticsNode().positionInRoot.y, 0.5f)
    }

    @Test
    fun passThroughLeavesTheSwipeToTheParent() {
        var distance = 0f
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.pointerInput(Unit) { detectVerticalDragGestures { _, y -> distance += y } }) {
                    Rows(heights = List(3) { 60 }, modifier = LIST, swipeMode = RisoPageSwipeMode.PassThrough)
                }
            }
        }

        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f))
            up()
        }

        assertTrue(distance < 0f)
        assertShown(0)
    }

    // A row's own horizontal swipe, such as swipe to delete, and the list's vertical one don't take each other's.
    @Test
    fun horizontalRowSwipesWorkBesideVerticalPaging() {
        var swiped = 0f
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(items = (0..5).toList(), itemKey = { it }, state = state, modifier = LIST) { item ->
                    val drag = rememberDraggableState { delta -> swiped += delta }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .draggable(state = drag, orientation = Orientation.Horizontal)
                            .testTag("row$item"),
                    )
                }
            }
        }
        val list = composeRule.onNodeWithTag("list")

        list.performTouchInput {
            down(Offset(200f, 25f))
            repeat(5) { moveBy(Offset(-30f, 4f)) }
            up()
        }
        assertTrue("swiped $swiped", swiped < -100f)
        assertShown(0)

        swiped = 0f
        list.performTouchInput {
            down(Offset(120f, 90f))
            repeat(4) { moveBy(Offset(3f, -18f)) }
            up()
        }
        assertShown(2)
        assertEquals(0f, swiped)
    }

    @Test
    fun aSwipeOnACheckboxTurnsThePageWithoutTogglingIt() {
        var isChecked by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoPagedColumn(items = listOf("Calendar"), itemKey = { it }, state = state, modifier = LIST) { item ->
                    RisoCheckboxRow(
                        checked = isChecked,
                        onCheckedChange = { isChecked = it },
                        modifier = Modifier.height(230.dp).testTag("choice"),
                    ) { Text(item) }
                }
            }
        }
        val list = composeRule.onNodeWithTag("list")

        list.performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 25f))
            up()
        }
        composeRule.onNodeWithTag("choice").assertIsOff()
        assertEquals(true, state.hasPrevious)

        list.performTouchInput { click(Offset(center.x, 50f)) }
        composeRule.onNodeWithTag("choice").assertIsOn()
    }

    @Test
    fun accessibilityHearsAListAndCanMoveThroughIt() {
        showRows(heights = List(30) { 50 })
        val list = composeRule.onNode(hasScrollToIndexAction())
        val semantics = list.fetchSemanticsNode().config
        val range = checkNotNull(semantics.getOrNull(SemanticsProperties.VerticalScrollAxisRange))
        val info = semantics.getOrNull(SemanticsProperties.CollectionInfo)
        assertEquals(30 to 1, info?.run { rowCount to columnCount })
        assertEquals(0f to 29f, range.value() to range.maxValue())

        list.performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 100f)) }
        assertShown(2)
        list.performSemanticsAction(SemanticsActions.PageDown) { turn -> assertTrue(turn()) }
        assertShown(4)
        list.performSemanticsAction(SemanticsActions.PageUp) { turn -> assertTrue(turn()) }
        assertShown(2)
        list.performScrollToIndex(20)
        assertShown(20)
        list.performScrollToNode(hasTestTag("row29"))
        assertShown(29)
        composeRule.runOnIdle { assertEquals(range.maxValue(), range.value()) }
    }

    // Android offers its scroll actions only while the reported position leaves room to move that way.
    @Test
    fun accessibilityCanMoveThroughATallRow() {
        showRows(heights = listOf(230))
        val list = composeRule.onNode(hasScrollToIndexAction())
        val range = checkNotNull(
            list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.VerticalScrollAxisRange),
        )
        val canMove = { (range.value() > 0f) to (range.value() < range.maxValue()) }
        composeRule.runOnIdle { assertEquals(false to true, canMove()) }
        list.performSemanticsAction(SemanticsActions.PageDown) { turn -> assertTrue(turn()) }
        composeRule.runOnIdle { assertEquals(true to true, canMove()) }
        list.performSemanticsAction(SemanticsActions.PageDown) { turn -> assertTrue(turn()) }
        composeRule.runOnIdle { assertEquals(true to false, canMove()) }
        list.performSemanticsAction(SemanticsActions.PageUp) { turn -> assertTrue(turn()) }
        composeRule.runOnIdle { assertEquals(true to true, canMove()) }
    }

    @Test
    fun oneStateCannotDriveTwoLists() {
        val error = assertThrows(IllegalStateException::class.java) {
            composeRule.setContent {
                RisoTheme {
                    Column {
                        Rows(heights = listOf(60), modifier = LIST)
                        Rows(heights = listOf(60), modifier = LIST)
                    }
                }
            }
            composeRule.waitForIdle()
        }
        assertTrue(error.message.orEmpty().contains("RisoPagedListState"))
    }

    @Test
    fun anUnboundedHeightExplainsWhatToDo() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            composeRule.setContent {
                RisoTheme { RisoScaffold(primaryPane = { Rows(heights = listOf(60), modifier = Modifier) }) }
            }
            composeRule.waitForIdle()
        }
        assertTrue(error.message.orEmpty().contains("scrollPanes = false"))
    }

    @Test
    fun positionIsUnknownWhileTheListIsOffScreen() {
        var isShown by mutableStateOf(true)
        composeRule.setContent { RisoTheme { if (isShown) Rows(heights = List(9) { 50 }, modifier = LIST) } }
        goForward()

        composeRule.runOnIdle { isShown = false }
        composeRule.runOnIdle {
            assertNull(state.position)
            state.nextPage()
            state.showItem(6)
            isShown = true
        }

        assertShown(6)
        assertEquals(1, turns.size)
    }

    @Test
    fun aShortOnReleaseSwipeJustPastTouchSlopTurnsThePage() {
        lateinit var viewConfig: ViewConfiguration
        composeRule.setContent {
            viewConfig = LocalViewConfiguration.current
            RisoTheme { Rows(heights = List(4) { 60 }, modifier = LIST) }
        }
        val travel = viewConfig.touchSlop * 1.5f
        composeRule.onNodeWithTag("list").performTouchInput {
            down(Offset(center.x, 90f))
            moveTo(Offset(center.x, 90f - travel), delayMillis = 50)
            up()
        }
        assertShown(1)
    }

    @Test
    fun pageButtonsAreEnabledOnTheFirstFrame() {
        composeRule.mainClock.autoAdvance = false
        try {
            showRows(heights = List(4) { 60 })
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNodeWithContentDescription("Next page").assertIsEnabled()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun rapidPageTurnsPreserveKeyboardFocus() {
        showRows(heights = List(6) { 50 })
        requestKeyboardFocus(0)

        composeRule.runOnIdle {
            state.nextPage()
            state.nextPage()
        }
        composeRule.waitForIdle()

        assertShown(4)
        row(4).assertIsFocused()
    }

    @Test
    fun nonFocusableFirstRowFallsBackToNextFocusableRow() {
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                RisoPagedColumn(items = (0..3).toList(), itemKey = { it }, modifier = LIST, state = state) { index ->
                    val clickable = if (index == 2) Modifier else Modifier.risoClickable(onClick = {})
                    Box(modifier = Modifier.height(50.dp).testTag("row$index").then(clickable)) {
                        Text("Row $index")
                    }
                }
            }
        }
        requestKeyboardFocus(0)

        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.PageDown) }

        assertShown(2)
        row(3).assertIsFocused()
    }

    // P04: turns queued before detach are cleared on detach and never run after reattaching.
    @Test
    fun queuedTurnsBeforeDetachNeverRunAfterReattach() {
        var isShown by mutableStateOf(true)
        composeRule.setContent { RisoTheme { if (isShown) Rows(heights = List(20) { 50 }, modifier = LIST) } }
        goForward()
        assertShown(2)
        assertEquals(1, turns.size)

        composeRule.mainClock.autoAdvance = false
        try {
            state.nextPage()
            state.nextPage()
            isShown = false
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeByFrame()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        composeRule.runOnIdle { assertNull(state.position) }
        composeRule.runOnIdle { isShown = true }
        assertShown(2)
        composeRule.runOnIdle { assertEquals(listOf(2), turns.map { it.firstIndex }) }
    }

    @Test
    fun buttonFocusTransferKeepsTheMatchingKeyRelease() {
        val passed = mutableListOf<KeyEventType>()
        composeRule.setContent {
            RisoTheme {
                Box(Modifier.onKeyEvent {
                    if (it.key == Key.VolumeDown) passed += it.type
                    false
                }) {
                    Rows(heights = listOf(60, 60), modifier = LIST)
                }
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val next = composeRule.onNodeWithContentDescription("Next page")
        val previous = composeRule.onNodeWithContentDescription("Previous page")
        next.requestFocus().performKeyInput { keyDown(Key.VolumeDown) }
        previous.assertIsFocused().performKeyInput { keyUp(Key.VolumeDown) }
        composeRule.runOnIdle { assertEquals(emptyList<KeyEventType>(), passed) }
    }

    // P05: disabling keys between KeyDown and KeyUp still consumes the matching release so it never leaks.
    @Test
    fun disablingKeysMidPressStillConsumesRelease() {
        var isHandlingKeys by mutableStateOf(true)
        val passed = mutableListOf<Pair<Key, KeyEventType>>()
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.onKeyEvent { passed += it.key to it.type; false }) {
                    Rows(heights = List(6) { 60 }, modifier = LIST, keys = isHandlingKeys)
                }
            }
        }
        requestKeyboardFocus(0)

        composeRule.onNodeWithTag("list").performKeyInput { keyDown(Key.PageDown) }
        composeRule.runOnIdle {
            assertEquals(1, state.position?.firstIndex)
            assertTrue("press should be consumed: $passed", passed.isEmpty())
            isHandlingKeys = false
        }

        composeRule.onNodeWithTag("list").performKeyInput { keyUp(Key.PageDown) }
        composeRule.runOnIdle {
            assertTrue("release must not leak after keys turned off: $passed", passed.isEmpty())
        }

        composeRule.onNodeWithTag("list").performKeyInput { pressKey(Key.PageDown) }
        composeRule.runOnIdle {
            assertEquals(1, state.position?.firstIndex)
            assertEquals(
                listOf(Key.PageDown to KeyEventType.KeyDown, Key.PageDown to KeyEventType.KeyUp),
                passed,
            )
        }
    }

    private fun showRows(
        heights: List<Int>,
        swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease,
        onPageTurn: () -> Unit = {},
    ) {
        composeRule.setContent {
            RisoTheme { Rows(heights = heights, modifier = LIST, swipeMode = swipeMode, onPageTurn = onPageTurn) }
        }
    }

    @Composable
    private fun Rows(
        heights: List<Int>,
        modifier: Modifier,
        swipeMode: RisoPageSwipeMode = RisoPageSwipeMode.OnRelease,
        keys: Boolean = true,
        onPageTurn: () -> Unit = {},
        onRowClick: (Int) -> Unit = {},
    ) {
        inputMode = LocalInputModeManager.current
        RisoPagedColumn(
            items = heights.indices.toList(),
            itemKey = { it },
            modifier = modifier,
            state = state,
            swipeMode = swipeMode,
            keys = keys,
            onPageTurn = {
                turns += it
                onPageTurn()
            },
        ) { index ->
            Box(
                modifier = Modifier
                    .height(heights[index].dp)
                    .testTag("row$index")
                    .risoClickable(onClick = { onRowClick(index) }),
            ) {
                Text("Row $index")
            }
        }
    }

    private fun requestKeyboardFocus(index: Int) {
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        row(index).requestFocus().assertIsFocused()
    }

    private fun goForward() {
        composeRule.runOnIdle { state.nextPage() }
        composeRule.waitForIdle()
    }

    private fun goBack() {
        composeRule.runOnIdle { state.previousPage() }
        composeRule.waitForIdle()
    }

    private fun row(index: Int) = composeRule.onNodeWithTag("row$index")

    private fun assertShown(index: Int) {
        row(index).assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(index in checkNotNull(state.position).run { firstIndex..lastIndex }) }
    }
}
