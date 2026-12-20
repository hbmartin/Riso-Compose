package me.haroldmartin.riso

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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
    fun volumeKeysPassThroughWhenTheContentCantMove() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        press(Key.VolumeUp)
        assertEquals(listOf(Key.VolumeUp, Key.VolumeUp), passedThrough)
        assertEquals(0, state.value)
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
    fun aFlingThatCantMoveLeavesItsVelocityToAnEnclosingScroll() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        assertEquals(FAST, fling(from = state.maxValue, velocity = FAST), 0f)
        assertEquals(0f, fling(from = 10, velocity = FAST), 0f)
    }

    @Test
    fun twoPageDownPressesMoveTwoPages() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        composeRule.onNodeWithTag("focus").performKeyInput {
            pressKey(Key.PageDown)
            pressKey(Key.PageDown)
        }
        composeRule.waitForIdle()
        assertEquals(step * 2, state.value)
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
    fun pageKeysWorkWhileAPageButtonHasFocus() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val top = composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        composeRule.onNodeWithContentDescription("Next page").requestFocus().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()

        assertTrue(composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y < top)
    }

    @Test
    fun paneTooShortForItsButtonsKeepsItsContentInstead() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                // Buttons and their gap take 56dp, which would leave less than a touch target of content.
                Box(modifier = Modifier.size(width = 400.dp, height = 90.dp)) {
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
}
