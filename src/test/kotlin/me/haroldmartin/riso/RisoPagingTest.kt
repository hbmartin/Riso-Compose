package me.haroldmartin.riso

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val VIEWPORT = 300.dp
private val OVERLAP = 20.dp

// Pixels per second either side of the 400dp per second threshold at the test density.
private const val FAST = 2000f
private const val SLOW = 100f

@RunWith(AndroidJUnit4::class)
class RisoPagingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = ScrollState(initial = 0)

    // Key events that reached the host, because nothing inside consumed them.
    private val passedThrough = mutableListOf<Key>()

    private lateinit var scope: CoroutineScope

    private lateinit var fling: FlingBehavior

    private val step: Int
        get() = with(composeRule.density) { (VIEWPORT - OVERLAP).roundToPx() }

    @Test
    fun pageAndVolumeKeysMoveOnePageLessTheOverlap() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        press(Key.PageDown)
        assertEquals(step, state.value)
        press(Key.VolumeDown)
        assertEquals(step * 2, state.value)
        press(Key.PageUp)
        assertEquals(step, state.value)
        press(Key.VolumeUp)
        assertEquals(0, state.value)
        assertEquals(emptyList<Key>(), passedThrough)
    }

    @Test
    fun overlapDefaultsToOneBodyLine() {
        showPagedColumn(paging = RisoPaging())

        press(Key.PageDown)
        val line = with(composeRule.density) { RisoThemeDefaults.typography.body.lineHeight.roundToPx() }
        assertEquals(with(composeRule.density) { VIEWPORT.roundToPx() } - line, state.value)
    }

    @Test
    fun overlapHandlesEmAndUnspecifiedBodyLineHeights() {
        var emOverlap = -1
        var fallbackOverlap = -1
        composeRule.setContent {
            RisoTheme(typography = RisoTypography(body = TextStyle(fontSize = 16.sp, lineHeight = 1.5.em))) {
                emOverlap = RisoPaging().overlapPx()
            }
            RisoTheme(typography = RisoTypography(body = TextStyle(fontSize = 16.sp, lineHeight = TextUnit.Unspecified))) {
                fallbackOverlap = RisoPaging().overlapPx()
            }
        }
        with(composeRule.density) {
            assertEquals(24.sp.toPx().toInt(), emOverlap)
            assertEquals(16.sp.toPx().toInt(), fallbackOverlap)
        }
    }

    @Test
    fun volumeKeysPassThroughWhenTheContentCantMove() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        press(Key.VolumeUp)
        assertEquals(listOf(Key.VolumeUp, Key.VolumeUp), passedThrough)
        assertEquals(0, state.value)
    }

    @Test
    fun ctrlPageKeysAndModifiedVolumeKeysPassThroughWithoutPaging() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        composeRule.onNodeWithTag("focus").performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.PageDown) }
            withKeyDown(Key.AltLeft) { pressKey(Key.VolumeDown) }
            withKeyDown(Key.ShiftLeft) { pressKey(Key.VolumeDown) }
            withKeyDown(Key.MetaLeft) { pressKey(Key.VolumeDown) }
        }
        composeRule.waitForIdle()

        assertEquals(0, state.value)
        assertEquals(2, passedThrough.count { it == Key.PageDown })
        assertEquals(6, passedThrough.count { it == Key.VolumeDown })
    }

    // verticalScroll only leaves Page Up and Page Down alone with Ctrl, so passing these on would scroll a raw viewport.
    @Test
    fun pageKeysWithShiftAltOrMetaStillMoveOnePage() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        pressWith(modifier = Key.ShiftLeft, key = Key.PageDown)
        assertEquals(step, state.value)
        pressWith(modifier = Key.AltLeft, key = Key.PageDown)
        assertEquals(step * 2, state.value)
        pressWith(modifier = Key.MetaLeft, key = Key.PageUp)
        assertEquals(step, state.value)
        assertFalse(Key.PageDown in passedThrough)
        assertFalse(Key.PageUp in passedThrough)
    }

    @Test
    fun keyRepeatHittingBoundaryDoesNotSwallowReleaseAndOverlappingKeysTrackIndependently() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))
        composeRule.runOnIdle { scope.launch { state.scrollTo(state.maxValue - 10) } }
        composeRule.waitForIdle()

        val handler = PageKeyHandler(state = state, scope = scope)
        val overlapPx = with(composeRule.density) { OVERLAP.roundToPx() }
        val volumeDown = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_VOLUME_DOWN))
        val volumeDownUp = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_VOLUME_DOWN))
        val volumeUp = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_VOLUME_UP))
        val volumeUpUp = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_VOLUME_UP))

        // First press moves to bottom and consumes KeyDown.
        assertTrue(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        composeRule.waitForIdle()
        assertEquals(state.maxValue, state.value)
        // Repeat at bottom cannot move, so both repeat KeyDown and eventual KeyUp pass through.
        assertFalse(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(volumeDownUp, overlap = overlapPx, snap = true))

        // Overlapping presses from mid-scroll each consume their own KeyUp.
        composeRule.runOnIdle { scope.launch { state.scrollTo(step) } }
        composeRule.waitForIdle()
        assertTrue(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(volumeUp, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(volumeDownUp, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(volumeUpUp, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(volumeDownUp, overlap = overlapPx, snap = true))
    }

    @Test
    fun disabledPagingLeavesVolumeKeysAlone() {
        showPagedColumn(paging = RisoPaging.Disabled)

        press(Key.VolumeDown)
        assertEquals(0, state.value)
        assertEquals(listOf(Key.VolumeDown, Key.VolumeDown), passedThrough)
    }

    // Robolectric doesn't deliver drags to scroll containers, so these call the fling behavior a drag ends with.
    @Test
    fun fastFlingSettlesOnTheNextPageInItsDirection() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        fling(from = 10, velocity = FAST)
        assertEquals(step, state.value)
        fling(from = step * 2 - 10, velocity = -FAST)
        assertEquals(step, state.value)
    }

    @Test
    fun slowReleaseSettlesOnTheNearestPage() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        fling(from = step / 3, velocity = SLOW)
        assertEquals(0, state.value)
        fling(from = step * 2 / 3, velocity = -SLOW)
        assertEquals(step, state.value)
    }

    @Test
    fun aFlingOnlyLeavesVelocityWhenBlockedAtABoundary() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        // Blocked at bottom or top: hands velocity to an enclosing scroll.
        assertEquals(FAST, fling(from = state.maxValue, velocity = FAST), 0f)
        assertEquals(-FAST, fling(from = 0, velocity = -FAST), 0f)
        // Moving away from a boundary or settling in place at an interior page: consumes velocity.
        assertEquals(0f, fling(from = state.maxValue, velocity = -FAST), 0f)
        assertEquals(0f, fling(from = state.maxValue, velocity = -SLOW), 0f)
        assertEquals(0f, fling(from = 10, velocity = FAST), 0f)
        assertEquals(0f, fling(from = step, velocity = SLOW), 0f)
        assertEquals(0f, fling(from = step, velocity = -SLOW), 0f)
    }

    @Test
    fun twoQueuedPageDownPressesMoveTwoPages() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))
        val dispatcher = StandardTestDispatcher()
        val testScope = TestScope(dispatcher)
        val handler = PageKeyHandler(state = state, scope = testScope)
        val overlapPx = with(composeRule.density) { OVERLAP.roundToPx() }
        val pageDown = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_PAGE_DOWN))

        // Queue both presses before either launched scroll runs.
        assertTrue(handler.onKey(pageDown, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(pageDown, overlap = overlapPx, snap = true))
        assertEquals(0, state.value)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(step * 2, state.value)
    }

    @Test
    fun nestedOptionGroupDelegatesPageKeysToEnclosingScaffold() {
        lateinit var input: InputModeManager
        val options = (1..10).map { "Choice $it" }
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            RisoOptionGroup(
                                options = options.take(3),
                                selected = options.first(),
                                onSelectionChange = {},
                                optionLabel = { it },
                            )
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val choice = composeRule.onNode(isSelectable() and hasText("Choice 1"))
        val top = choice.fetchSemanticsNode().positionInRoot.y
        choice.requestFocus().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()

        val expected = with(composeRule.density) {
            VIEWPORT.roundToPx() - RisoThemeDefaults.typography.body.lineHeight.roundToPx()
        }
        val moved = top - choice.fetchSemanticsNode().positionInRoot.y
        assertEquals(expected.toFloat(), moved, 1f)
    }

    @Test
    fun boundedNestedOptionGroupAtBottomDelegatesPageKeysToEnclosingScaffold() {
        lateinit var input: InputModeManager
        val options = (1..12).map { "Choice $it" }
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            RisoOptionGroup(
                                options = options,
                                selected = options.first(),
                                onSelectionChange = {},
                                modifier = Modifier.size(width = 200.dp, height = 100.dp),
                                optionLabel = { it },
                            )
                            Text("Below", modifier = Modifier.testTag("below"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val choice = composeRule.onNode(isSelectable() and hasText("Choice 1"))
        val belowTop = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
        // Pressing PageDown pages the bounded option group to its bottom first, then delegates a full scaffold page.
        choice.requestFocus()
        repeat(6) {
            choice.performKeyInput { pressKey(Key.PageDown) }
            composeRule.waitForIdle()
        }

        val expected = with(composeRule.density) {
            VIEWPORT.roundToPx() - RisoThemeDefaults.typography.body.lineHeight.roundToPx()
        }
        val scaffoldMoved = belowTop - composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
        assertTrue("expected scaffold to advance by at least $expected px, moved $scaffoldMoved", scaffoldMoved >= expected - 1f)
        // Scaffold lands on a whole scaffold page step, not the nested group's 100dp height.
        assertEquals(0f, scaffoldMoved % expected, 1f)
    }

    @Test
    fun lastPageEndsWithTheContent() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        fling(from = state.maxValue - 10, velocity = FAST)
        assertEquals(state.maxValue, state.value)
    }

    @Test
    fun scaffoldShowsPageButtonsOnlyWhileAPaneOverflows() {
        val contentHeight = mutableStateOf(100.dp)
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            Spacer(modifier = Modifier.height(contentHeight.value))
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()

        composeRule.runOnIdle { contentHeight.value = 2000.dp }
        val previous = composeRule.onNodeWithContentDescription("Previous page").assertIsDisplayed()
        previous.assertIsNotEnabled()
        val top = composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        composeRule.onNodeWithContentDescription("Next page").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // The pane keeps a button height and a small gap below it, and pages by its height less one body line.
        val expected = with(composeRule.density) {
            val line = RisoThemeDefaults.typography.body.lineHeight.roundToPx()
            (VIEWPORT - RisoThemeDefaults.layout.minimumTouchTarget - RisoThemeDefaults.spacing.small).roundToPx() - line
        }
        val moved = top - composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        assertEquals(expected.toFloat(), moved, 1f)
        previous.assertIsEnabled()
    }

    @Test
    fun pageKeysWorkWhileAPageButtonHasFocusAndKeepFocusAtLastPage() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            // Two steps tall: first PageDown moves a full page, second hits the bottom.
                            Spacer(modifier = Modifier.height(VIEWPORT + 150.dp))
                        },
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val top = composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        val next = composeRule.onNodeWithContentDescription("Next page")
        val previous = composeRule.onNodeWithContentDescription("Previous page")

        next.requestFocus().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()

        val expected = with(composeRule.density) {
            val line = RisoThemeDefaults.typography.body.lineHeight.roundToPx()
            (VIEWPORT - RisoThemeDefaults.layout.minimumTouchTarget - RisoThemeDefaults.spacing.small).roundToPx() - line
        }
        val moved = top - composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        assertEquals(expected.toFloat(), moved, 1f)

        // Second PageDown hits the last page; disabling Next page transfers focus to Previous page.
        next.assertIsEnabled().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()
        next.assertIsNotEnabled()
        previous.assertIsFocused()

        previous.performKeyInput { pressKey(Key.PageUp) }
        composeRule.waitForIdle()
        assertEquals(expected.toFloat(), top - composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y, 1f)
    }

    @Test
    fun paneTooShortForItsButtonsKeepsFullContentHeightInstead() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                // Buttons and their gap take 56dp, which would leave less than a touch target of content.
                Box(modifier = Modifier.size(width = 400.dp, height = 90.dp)) {
                    RisoScaffold(
                        primaryPane = {
                            // 70dp fills most of the 90dp pane; a 56dp reservation would clip it to 34dp.
                            Box(modifier = Modifier.size(width = 100.dp, height = 70.dp).testTag("top"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()
        composeRule.onNodeWithContentDescription("Previous page").assertIsNotDisplayed()
        val topBounds = composeRule.onNodeWithTag("top").fetchSemanticsNode().boundsInRoot
        assertEquals(with(composeRule.density) { 70.dp.toPx() }, topBounds.height, 1f)
    }

    @Test
    fun paneTooNarrowForItsButtonsLeavesThemOut() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                // Two 48dp buttons and an 8dp gap need 104dp.
                Box(modifier = Modifier.size(width = 80.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()
        composeRule.onNodeWithContentDescription("Previous page").assertIsNotDisplayed()
        composeRule.onNodeWithTag("top").assertIsDisplayed()
    }

    @Test
    fun scaffoldCanLeaveOutPageButtons() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = { Spacer(modifier = Modifier.height(2000.dp)) },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
    }

    private fun showPagedColumn(paging: RisoPaging, contentHeight: Dp = 2000.dp) {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            scope = rememberCoroutineScope()
            fling = PageFlingBehavior(
                state = state,
                step = { step },
                velocityThreshold = with(LocalDensity.current) { 400.dp.toPx() },
            )
            RisoTheme {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                passedThrough += event.key
                            }
                            false
                        }
                        .size(width = 200.dp, height = VIEWPORT)
                        .testTag("viewport"),
                ) {
                    Column(modifier = Modifier.pagedVerticalScroll(state = state, paging = paging)) {
                        RisoButton(onClick = {}, modifier = Modifier.testTag("focus")) { Text("First") }
                        Spacer(modifier = Modifier.height(contentHeight))
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("focus").requestFocus()
    }

    // Returns the velocity the fling leaves for an enclosing scroll.
    private fun fling(from: Int, velocity: Float): Float {
        var left = Float.NaN
        composeRule.runOnIdle {
            scope.launch {
                state.scrollTo(from)
                state.scroll { left = with(fling) { performFling(velocity) } }
            }
        }
        composeRule.waitForIdle()
        return left
    }

    private fun press(key: Key) {
        composeRule.onNodeWithTag("focus").performKeyInput { pressKey(key) }
        composeRule.waitForIdle()
    }

    private fun pressWith(modifier: Key, key: Key) {
        composeRule.onNodeWithTag("focus").performKeyInput { withKeyDown(modifier) { pressKey(key) } }
        composeRule.waitForIdle()
    }
}
