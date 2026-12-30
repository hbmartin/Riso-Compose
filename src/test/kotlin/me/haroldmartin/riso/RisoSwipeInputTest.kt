package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTrackpadInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// What a mouse, a trackpad, the system and nested scroll parents do with a container that turns pages by swipe.
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
class RisoSwipeInputTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = ScrollState(initial = 0)
    private val outer = ScrollState(initial = 0)

    private val step: Int
        get() = pageStep(viewport = state.viewportSize, overlap = 0)

    @Test
    fun aHighResolutionWheelTurnsOnePagePerNotch() {
        show()

        repeat(2) { index ->
            scrollWheel(times = 7, delta = 0.125f)
            assertEquals(step * index, state.value)
            scrollWheel(times = 1, delta = 0.125f)
            assertEquals(step * (index + 1), state.value)
        }
    }

    @Test
    fun whatGoesPastANotchCountsTowardTheNext() {
        show()
        scrollWheel(times = 5, delta = 0.4f)
        assertEquals(step * 2, state.value)
        scrollWheel(times = 1, delta = 3f)
        assertEquals("one event turns one page", step * 3, state.value)
    }

    @Test
    fun aWheelThatTurnsAroundOrPausesStartsANewNotch() {
        show()
        scrollWheel(times = 1, delta = 1f)
        assertEquals(step, state.value)

        scrollWheel(times = 3, delta = 0.25f)
        scrollWheel(times = 3, delta = -0.25f)
        assertEquals(step, state.value)

        composeRule.mainClock.advanceTimeBy(1000)
        scrollWheel(times = 3, delta = -0.25f)
        assertEquals(step, state.value)
        scrollWheel(times = 1, delta = -0.25f)
        assertEquals(0, state.value)
    }

    @Test
    fun aMouseDragLeavesThePageAlone() {
        show()

        composeRule.onNodeWithTag("scroll").performMouseInput {
            moveTo(center)
            press()
            repeat(5) { moveBy(Offset(0f, -20f)) }
            release()
        }
        composeRule.waitForIdle()

        assertEquals(0, state.value)
    }

    @Test
    fun aTrackpadPanTurnsOnePageWhenItEnds() {
        show()

        pan(Offset(0f, -30f))
        assertEquals(step, state.value)
        pan(Offset(0f, 30f))
        assertEquals(0, state.value)

        // Sideways, and back to where it started.
        pan(Offset(-30f, -10f))
        assertEquals(0, state.value)
        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            repeat(4) { panMoveBy(Offset(0f, -30f)) }
        }
        composeRule.waitForIdle()
        assertEquals("the page must stay still during the pan", 0, state.value)
        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            repeat(4) { panMoveBy(Offset(0f, 30f)) }
            panEnd()
        }
        composeRule.waitForIdle()
        assertEquals(0, state.value)
    }

    @Test
    fun aTrackpadPanThatTurnsAroundTurnsOnlyOneOfTwoNestedContainers() {
        showInside(outerMode = RisoPageSwipeMode.OnRelease)
        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            panMoveBy(Offset(0f, 60f))
            panMoveBy(Offset(0f, -120f))
            panEnd()
        }
        composeRule.waitForIdle()
        assertEquals("the inner page", step, state.value)
        assertEquals("the page around it", 300, outer.value)
    }

    @Test
    fun aTrackpadPanMovesTheSameWayInEveryMode() {
        show(paging = RisoPaging(overlap = 0.dp, swipeMode = RisoPageSwipeMode.FollowFinger))
        pan(Offset(0f, -60f))
        assertEquals(step, state.value)
    }

    @Test
    fun aTrackpadPanTurnsThePageWhenSwipesPassThrough() {
        show(paging = RisoPaging(overlap = 0.dp, swipeMode = RisoPageSwipeMode.PassThrough))
        pan(Offset(0f, -30f))
        assertEquals(step, state.value)
    }

    @Test
    fun scrollingScreenshotsCanScrollByAnOffset() {
        show()
        val scroll = composeRule.onNodeWithTag("scroll").fetchSemanticsNode().config
            .getOrNull(SemanticsActions.ScrollByOffset)

        val moved = composeRule.runOnIdle { runBlocking { checkNotNull(scroll)(Offset(0f, 120f)) } }

        assertEquals(Offset(0f, 120f), moved)
        assertEquals(120, state.value)
        assertEquals(Offset(0f, -120f), composeRule.runOnIdle { runBlocking { scroll!!(Offset(0f, -500f)) } })
    }

    @Test
    fun aPullAtTheTopRefreshes() {
        var refreshes = 0
        show { content ->
            PullToRefreshBox(isRefreshing = false, onRefresh = { refreshes++ }) { content() }
        }

        swipe { moveSlowly(Offset(0f, 220f)) }
        assertEquals(1, refreshes)
        assertEquals(0, state.value)

        // Pushing the indicator back up and on from there swipes instead.
        swipe {
            moveSlowly(Offset(0f, 100f))
            moveSlowly(Offset(0f, -220f))
        }
        assertEquals(1, refreshes)
        assertEquals(step, state.value)

        // Away from the top a pull turns the page back.
        swipe { moveSlowly(Offset(0f, 220f)) }
        assertEquals(1, refreshes)
        assertEquals(0, state.value)
    }

    @Test
    fun parentsGetAPullWithNoPageAndItsSpeed() {
        val parent = RecordingParent(isTaking = true)
        show { content -> Box(modifier = Modifier.nestedScroll(parent)) { content() } }

        swipe { repeat(4) { moveBy(Offset(0f, 40f), delayMillis = 10) } }
        assertEquals("everything past touch slop", 160f - composeRule.touchSlop(), parent.scrolled, 0.5f)
        assertTrue("the speed of the pull", parent.velocities.single() > 0f)

        swipe {
            repeat(4) { moveBy(Offset(0f, 40f), delayMillis = 10) }
            advanceEventTime(100)
        }
        assertEquals("a pull that rests has no speed", 0f, parent.velocities.last(), 0f)

        swipe { moveSlowly(Offset(0f, -120f)) }
        assertEquals("a swipe with a page stays here", 2, parent.velocities.size)
        assertEquals(step, state.value)
    }

    @Test
    fun aPullThatIsCancelledEndsWithoutSpeed() {
        val parent = RecordingParent(isTaking = true)
        show { content -> Box(modifier = Modifier.nestedScroll(parent)) { content() } }

        composeRule.onNodeWithTag("scroll").performTouchInput {
            down(Offset(centerX, 20f))
            repeat(4) { moveBy(Offset(0f, 40f), delayMillis = 10) }
            cancel()
        }
        composeRule.waitForIdle()

        assertEquals(listOf(0f), parent.velocities)
    }

    // A pull no parent takes still turns the page once it comes back far enough.
    @Test
    fun aParentThatTakesNothingLeavesTheTurnaroundAlone() {
        show { content -> Box(modifier = Modifier.nestedScroll(RecordingParent(isTaking = false))) { content() } }

        swipe {
            moveSlowly(Offset(0f, 60f))
            moveSlowly(Offset(0f, -60f))
        }

        assertEquals(step, state.value)
    }

    @Test
    fun aPullWithNoPageMovesAFollowingContainerAroundIt() {
        showInside(outerMode = RisoPageSwipeMode.FollowFinger)

        composeRule.onNodeWithTag("scroll").performTouchInput {
            down(Offset(centerX, 20f))
            moveSlowly(Offset(0f, 100f))
        }
        composeRule.waitForIdle()
        assertTrue("the container must follow: ${outer.value}", outer.value in 201..<300)

        composeRule.onNodeWithTag("scroll").performTouchInput {
            moveSlowly(Offset(0f, 80f))
            advanceEventTime(500)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, outer.value)
        assertEquals(0, state.value)
    }

    @Test
    fun aPullWithNoPageTurnsAReleasingContainerAroundItUnlessItComesBack() {
        showInside(outerMode = RisoPageSwipeMode.OnRelease)

        swipe {
            moveSlowly(Offset(0f, 100f))
            moveSlowly(Offset(0f, -100f))
        }
        assertEquals(300, outer.value)
        assertEquals(0, state.value)

        swipe { moveSlowly(Offset(0f, 100f)) }
        assertEquals(0, outer.value)
        assertEquals(0, state.value)
    }

    @Test
    fun aSingleStepReversalInNestedReleasingContainersTurnsOnlyInner() {
        showInside(outerMode = RisoPageSwipeMode.OnRelease)

        // Pull down into outer, then reverse across zero in one move: only inner should turn forward.
        swipe {
            moveBy(Offset(0f, 100f), delayMillis = 20)
            moveBy(Offset(0f, -180f), delayMillis = 20)
        }
        assertEquals(step, state.value)
        assertEquals(300, outer.value)

        // Return inner to top, then pull down and reverse only slightly past zero: neither container should turn.
        composeRule.runOnIdle { state.dispatchRawDelta(-step.toFloat()) }
        composeRule.waitForIdle()
        swipe {
            moveBy(Offset(0f, 100f), delayMillis = 20)
            moveBy(Offset(0f, -100f), delayMillis = 20)
        }
        assertEquals(0, state.value)
        assertEquals(300, outer.value)
    }

    @Test
    fun aFastShortReversalAfterPullingAFollowingParentDoesNotFlingParentForward() {
        showInside(outerMode = RisoPageSwipeMode.FollowFinger)

        swipe {
            moveSlowly(Offset(0f, 100f))
            repeat(4) { moveBy(Offset(0f, -26f), delayMillis = 8) }
        }
        assertEquals("parent must settle back on page 2", 300, outer.value)
        assertEquals("inner must not turn on a short reversal", 0, state.value)
    }

    @Test
    fun aTrackpadPanThatTurnsAroundInsideAFollowingContainerLeavesItOnAPage() {
        showInside(outerMode = RisoPageSwipeMode.FollowFinger)

        var midOuter = 0
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("scroll").performTrackpadInput {
                moveTo(Offset(centerX, 250f))
                panStart()
                repeat(3) { panMoveBy(Offset(0f, 60f)) }
            }
            repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
            midOuter = outer.value
            composeRule.onNodeWithTag("scroll").performTrackpadInput {
                panMoveBy(Offset(0f, -240f))
                panEnd()
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()

        assertTrue("outer must have scrolled mid-pan: $midOuter", midOuter < 300)
        assertEquals("outer must return to page 2", 300, outer.value)
        assertEquals("inner must stay on page 1 once outer owns the pan", 0, state.value)
    }

    // Coming back with a little sideways drift makes the pan's net travel sideways, but it's still the same pan.
    @Test
    fun aTrackpadPanThatComesBackWithSidewaysDriftLeavesTheContainerAroundItAlone() {
        showInside(outerMode = RisoPageSwipeMode.FollowFinger)

        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            repeat(4) { panMoveBy(Offset(3f, -30f)) }
            repeat(3) { panMoveBy(Offset(3f, 30f)) }
            panMoveBy(Offset(3f, 25f))
            repeat(2) { panMoveBy(Offset(0f, 12f)) }
            panEnd()
        }
        composeRule.waitForIdle()

        assertEquals("the page around it", 300, outer.value)
        assertEquals("the inner page", 0, state.value)
    }

    @Test
    fun aTrackpadPanWithTinyVerticalJitterStillScrollsAHorizontalParent() {
        val row = ScrollState(initial = 0)
        showInsideHorizontalRow(row)

        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            panMoveBy(Offset(0f, -1f))
            repeat(4) { panMoveBy(Offset(-40f, 0f)) }
            panEnd()
        }
        composeRule.waitForIdle()

        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
        assertEquals(0, state.value)
    }

    @Test
    fun aTrackpadPanWithBlockedVerticalTravelStillScrollsAHorizontalParent() {
        val row = ScrollState(initial = 0)
        showInsideHorizontalRow(row)

        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            // Pulls past touch slop in a blocked direction, reverses by 1px, then pans sideways.
            panMoveBy(Offset(0f, 30f))
            panMoveBy(Offset(0f, -31f))
            repeat(4) { panMoveBy(Offset(-40f, 0f)) }
            panEnd()
        }
        composeRule.waitForIdle()

        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
        assertEquals(0, state.value)
    }

    @Test
    fun aFastAngledHorizontalPanAfterVerticalJitterStillScrollsAHorizontalParent() {
        val row = ScrollState(initial = 0)
        showInsideHorizontalRow(row)

        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            panMoveBy(Offset(0f, -1f))
            repeat(3) { panMoveBy(Offset(-100f, -20f)) }
            panEnd()
        }
        composeRule.waitForIdle()

        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
        assertEquals(0, state.value)
    }

    // One early move that leans sideways doesn't make a vertical pan a sideways one. Going on that way does.
    @Test
    fun aTrackpadPanThatLeansSidewaysScrollsAHorizontalParentOnlyIfItGoesOn() {
        val row = ScrollState(initial = 0)
        showInsideHorizontalRow(row)

        panByFrame(listOf(Offset(0f, -10f), Offset(-30f, -12f)) + List(6) { Offset(0f, -30f) })
        assertEquals(step, state.value)
        assertEquals(0, row.value)

        panByFrame(listOf(Offset(0f, 10f)) + List(6) { Offset(-30f, 16f) })
        assertEquals(step, state.value)
        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
    }

    // The lead of the sideways travel stays small here, however far the pan goes.
    @Test
    fun aDiagonalTrackpadPanThatStaysSidewaysScrollsAHorizontalParent() {
        val row = ScrollState(initial = 0)
        showInsideHorizontalRow(row)

        panByFrame(listOf(Offset(0f, -10f), Offset(-30f, -12f)) + List(6) { Offset(-21f, -20f) })

        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
        assertEquals(0, state.value)
    }

    // Once a horizontal parent has scrolled with the pan, curving back vertical must not also turn the page.
    @Test
    fun aTrackpadPanThatYieldsToAHorizontalParentDoesNotAlsoTurnThePage() {
        val row = ScrollState(initial = 0)
        showInsideHorizontalRow(row)

        panByFrame(listOf(Offset(0f, -5f), Offset(-16f, -10f)) + List(6) { Offset(0f, -30f) })
        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
        assertEquals("must not turn after yielding to the horizontal parent", 0, state.value)

        composeRule.runOnIdle { row.dispatchRawDelta(-row.value.toFloat()) }
        panByFrame(listOf(Offset(0f, -10f), Offset(-30f, -12f), Offset(-21f, -20f)) + List(6) { Offset(0f, -30f) })
        assertTrue("horizontal parent must have scrolled: ${row.value}", row.value > 0)
        assertEquals("must not turn after yielding past lean slop", 0, state.value)
    }

    // A real pan spreads its moves over frames, so a parent that takes one of them keeps the rest.
    private fun panByFrame(moves: List<Offset>) {
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithTag("scroll").performTrackpadInput {
                moveTo(center)
                panStart()
            }
            moves.forEach { delta ->
                composeRule.onNodeWithTag("scroll").performTrackpadInput { panMoveBy(delta) }
                composeRule.mainClock.advanceTimeByFrame()
            }
            composeRule.onNodeWithTag("scroll").performTrackpadInput { panEnd() }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
    }

    private fun showInsideHorizontalRow(row: ScrollState) {
        composeRule.setContent {
            RisoTheme {
                Row(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .horizontalScroll(row),
                ) {
                    Box(modifier = Modifier.width(300.dp).height(300.dp)) {
                        Scroll(RisoPaging(overlap = 0.dp))
                    }
                    Spacer(modifier = Modifier.width(1200.dp).height(300.dp))
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun show(
        paging: RisoPaging = RisoPaging(overlap = 0.dp),
        around: @Composable (content: @Composable () -> Unit) -> Unit = { content -> content() },
    ) {
        composeRule.setContent { RisoTheme { around { Scroll(paging) } } }
        composeRule.waitForIdle()
    }

    // The container around it is on its second page.
    private fun showInside(outerMode: RisoPageSwipeMode) {
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .risoVerticalScroll(
                            state = outer,
                            paging = RisoPaging(overlap = 0.dp, swipeMode = outerMode),
                        ),
                ) {
                    Spacer(modifier = Modifier.height(300.dp))
                    Scroll(RisoPaging(overlap = 0.dp))
                    Spacer(modifier = Modifier.height(900.dp))
                }
            }
        }
        composeRule.runOnIdle { outer.dispatchRawDelta(300f) }
        composeRule.waitForIdle()
    }

    @Composable
    private fun Scroll(paging: RisoPaging) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .testTag("scroll")
                .risoVerticalScroll(state = state, paging = paging),
        ) {
            Spacer(modifier = Modifier.height(3000.dp))
        }
    }

    private fun swipe(moves: TouchInjectionScope.() -> Unit) {
        composeRule.onNodeWithTag("scroll").performTouchInput {
            down(center.copy(y = 60f))
            moves()
            up()
        }
        composeRule.waitForIdle()
    }

    private fun pan(delta: Offset) {
        composeRule.onNodeWithTag("scroll").performTrackpadInput {
            moveTo(center)
            panStart()
            repeat(4) { panMoveBy(delta) }
            panEnd()
        }
        composeRule.waitForIdle()
    }

    private fun scrollWheel(times: Int, delta: Float) {
        composeRule.onNodeWithTag("scroll").performMouseInput {
            moveTo(center)
            repeat(times) { scroll(delta = delta) }
        }
        composeRule.waitForIdle()
    }

    private fun TouchInjectionScope.moveSlowly(delta: Offset) {
        repeat(10) { moveBy(delta / 10f, delayMillis = 50) }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.touchSlop(): Float {
        var slop = 0f
        onNodeWithTag("scroll").performTouchInput { slop = viewConfiguration.touchSlop }
        return slop
    }

    private class RecordingParent(private val isTaking: Boolean) : NestedScrollConnection {
        var scrolled = 0f
        val velocities = mutableListOf<Float>()

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            scrolled += available.y
            return if (isTaking) available else Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            velocities += available.y
            return Velocity.Zero
        }
    }
}
