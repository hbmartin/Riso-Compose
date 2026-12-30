package me.haroldmartin.riso

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val NO_OVERLAP = RisoPaging(overlap = 0.dp)

// The region is 400 high. Its page buttons take 56 of that, so a page is 344, or 400 without them.
private val REGION = Modifier.size(width = 300.dp, height = 400.dp)

// A page state on content the caller scrolls: in a RisoPagedScroll, and on Modifier.risoVerticalScroll.
@RunWith(AndroidJUnit4::class)
class RisoPagedScrollTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val state = RisoPageState()
    private val turns = mutableListOf<Int>()
    private var contentHeight: Dp by mutableStateOf(1000.dp)
    private var isShown by mutableStateOf(true)

    private lateinit var input: InputModeManager

    // How far the content has scrolled.
    private val offset: Dp get() = -composeRule.onNodeWithTag("top").getUnclippedBoundsInRoot().top

    @Test
    fun publishesItsPageAndTurnsWithItsButtons() {
        showPagedScroll()
        composeRule.runOnIdle {
            assertEquals(RisoPageInfo(number = 1, total = 3, hasPrevious = false, hasNext = true), state.page)
        }
        composeRule.onNodeWithContentDescription("Previous page").assertIsNotEnabled()

        composeRule.onNodeWithContentDescription("Next page").performClick()
        assertEquals(344.dp, offset)
        composeRule.onNodeWithContentDescription("Next page").performClick()
        assertEquals(656.dp, offset)
        composeRule.runOnIdle {
            assertEquals(RisoPageInfo(number = 3, total = 3, hasPrevious = true, hasNext = false), state.page)
            assertEquals(listOf(2, 3), turns)
        }
        // Reaching the end disabled the button that had focus, so focus went to the one that still works.
        composeRule.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Previous page").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(listOf(2, 3, 2), turns) }
    }

    @Test
    fun aButtonTheStateAndAKeyAllMoveOnePage() {
        showPagedScroll()

        composeRule.onNodeWithContentDescription("Next page").performClick()
        assertEquals(344.dp, offset)
        composeRule.runOnIdle { state.previousPage() }
        assertEquals(0.dp, offset)

        composeRule.runOnIdle { state.nextPage() }
        assertEquals(344.dp, offset)
        composeRule.runOnIdle { state.previousPage() }
        assertEquals(0.dp, offset)

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("focus").requestFocus()
        composeRule.onNodeWithTag("focus").performKeyInput { pressKey(Key.PageDown) }
        assertEquals(344.dp, offset)
        composeRule.runOnIdle { assertEquals(listOf(2, 1, 2, 1, 2), turns) }
    }

    @Test
    fun pageKeysTurnItsPagesWithoutFocus() {
        showPagedScroll(hasPageKeys = true)

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertEquals(344.dp, offset)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(656.dp, offset)
        // At the end the volume key goes on to change the volume.
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(344.dp, offset)
    }

    @Test
    fun shortContentHasOnePageAndNoButtons() {
        contentHeight = 100.dp
        showPagedScroll()

        composeRule.runOnIdle {
            assertEquals(RisoPageInfo(number = 1, total = 1, hasPrevious = false, hasNext = false), state.page)
        }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()

        // Content that grows gets its buttons, and the page count follows without a turn.
        composeRule.runOnIdle { contentHeight = 1000.dp }
        composeRule.onNodeWithContentDescription("Next page").assertIsEnabled()
        composeRule.runOnIdle {
            assertEquals(3, state.page?.total)
            assertEquals(emptyList<Int>(), turns)
        }
    }

    @Test
    fun arrangesShortContentInTheWholeRegion() {
        show {
            RisoPagedScroll(
                modifier = REGION.testTag("region"),
                pageButtons = false,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(modifier = Modifier.size(100.dp).testTag("box"))
            }
        }

        val region = composeRule.onNodeWithTag("region").getUnclippedBoundsInRoot()
        assertEquals(region.bottom, composeRule.onNodeWithTag("box").getUnclippedBoundsInRoot().bottom)
    }

    @Test
    fun forgetsItsPageWhileItIsHidden() {
        showPagedScroll()
        composeRule.runOnIdle { state.nextPage() }
        composeRule.runOnIdle { isShown = false }
        composeRule.runOnIdle {
            assertNull(state.page)
            assertFalse(state.hasNext)
            // Nothing to turn, and nothing to crash.
            state.nextPage()
            isShown = true
        }
        // It comes back as a new region, at the top, and that isn't a turn.
        composeRule.runOnIdle {
            assertEquals(1, state.page?.number)
            assertEquals(listOf(2), turns)
        }
    }

    @Test
    fun pageButtonsOfYourOwnTurnThePagesAndKeepFocus() {
        show {
            Column {
                RisoPagedScroll(modifier = REGION, state = state, paging = NO_OVERLAP, pageButtons = false) {
                    Tall()
                }
                RisoPageButtons(pager = state)
                Text("Page ${state.page?.number} of ${state.page?.total}")
            }
        }
        composeRule.onNodeWithText("Page 1 of 3").assertExists()
        composeRule.onNodeWithContentDescription("Previous page").assertIsNotEnabled()

        composeRule.onNodeWithContentDescription("Next page").performClick()
        assertEquals(400.dp, offset)
        composeRule.onNodeWithText("Page 2 of 3").assertExists()

        // A paging key turns the page while a button has focus, as it does on a container's own buttons.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription("Next page").requestFocus()
        composeRule.onNodeWithContentDescription("Next page").performKeyInput { pressKey(Key.PageDown) }
        assertEquals(600.dp, offset)
        composeRule.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Previous page").assertIsFocused()
    }

    @Test
    fun pageStateOnTheModifierPublishesAndTurnsPages() {
        show {
            Column {
                Column(
                    modifier = REGION.risoVerticalScroll(
                        state = rememberScrollState(),
                        paging = NO_OVERLAP,
                        pageState = state,
                    ),
                ) {
                    Tall()
                }
                RisoPageButtons(pager = state)
                RisoPageKeys(pager = state)
            }
        }
        composeRule.runOnIdle {
            assertEquals(RisoPageInfo(number = 1, total = 3, hasPrevious = false, hasNext = true), state.page)
            state.nextPage()
        }
        assertEquals(400.dp, offset)

        composeRule.onNodeWithContentDescription("Next page").performClick()
        assertEquals(600.dp, offset)
        composeRule.runOnIdle { assertEquals(3, state.page?.number) }

        // The last page ends with the content, so the page before it starts a whole step from the top.
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        assertEquals(400.dp, offset)
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        assertEquals(0.dp, offset)
    }

    @Test
    fun aDisabledScrollStillTurnsPagesForItsState() {
        show {
            Column(
                modifier = REGION.risoVerticalScroll(
                    state = rememberScrollState(),
                    enabled = false,
                    paging = NO_OVERLAP,
                    pageState = state,
                ),
            ) {
                Tall()
            }
        }

        composeRule.runOnIdle { state.nextPage() }
        assertEquals(400.dp, offset)
    }

    @Test
    fun aHoistedModifierOnlyTurnsPagesWhileItsRegionIsAttached() {
        val scroll = ScrollState(0)
        show {
            RisoPageKeys(state)
            val region = REGION.risoVerticalScroll(state = scroll, pageState = state)
            if (isShown) Column(region) { Tall() }
        }
        composeRule.runOnIdle {
            assertTrue(state.hasNext)
            isShown = false
        }
        composeRule.runOnIdle {
            assertNull(state.page)
            state.nextPage()
        }
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        composeRule.runOnIdle {
            assertEquals(0, scroll.value)
            isShown = true
        }
        composeRule.runOnIdle { assertTrue(state.hasNext) }
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        composeRule.runOnIdle { assertEquals(2, state.page?.number) }
    }

    @Test
    fun zeroHeightRegionIgnoresMovesUntilItHasAPage() {
        val scroll = ScrollState(0)
        var height by mutableStateOf(0.dp)
        show {
            Column(Modifier.size(300.dp, height).risoVerticalScroll(state = scroll, pageState = state)) {
                Tall()
            }
        }
        composeRule.runOnIdle {
            assertNull(state.page)
            state.nextPage()
        }
        composeRule.runOnIdle { height = 200.dp }
        composeRule.runOnIdle {
            assertEquals(1, state.page?.number)
            assertEquals(0, scroll.value)
        }
    }

    @Test
    fun externalButtonFocusTransferKeepsTheMatchingKeyRelease() = checkButtonTransfer(external = true)

    @Test
    fun builtInButtonFocusTransferKeepsTheMatchingKeyRelease() = checkButtonTransfer(external = false)

    private fun checkButtonTransfer(external: Boolean) {
        val passed = mutableListOf<KeyEventType>()
        show {
            Column(Modifier.onKeyEvent {
                if (it.key == Key.VolumeDown || it.key == Key.VolumeUp) passed += it.type
                false
            }) {
                RisoPagedScroll(modifier = REGION, state = state, pageButtons = !external) {
                    Spacer(Modifier.height(500.dp))
                }
                if (external) RisoPageButtons(pager = state)
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val next = composeRule.onNodeWithContentDescription("Next page")
        val previous = composeRule.onNodeWithContentDescription("Previous page")
        next.requestFocus().performKeyInput { keyDown(Key.VolumeDown) }
        previous.assertIsFocused().performKeyInput { keyUp(Key.VolumeDown) }
        previous.performKeyInput { keyDown(Key.VolumeUp) }
        next.assertIsFocused().performKeyInput { keyUp(Key.VolumeUp) }
        composeRule.runOnIdle { assertEquals(emptyList<KeyEventType>(), passed) }
    }

    @Test
    fun leavingTheButtonsClearsTheHeldKey() {
        val passed = mutableListOf<KeyEventType>()
        show {
            Column(Modifier.onKeyEvent {
                if (it.key == Key.VolumeDown) passed += it.type
                false
            }) {
                RisoPagedScroll(modifier = REGION, state = state, pageButtons = false) { Tall() }
                RisoPageButtons(pager = state)
                RisoButton(onClick = {}, modifier = Modifier.testTag("outside")) { Text("Outside") }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val next = composeRule.onNodeWithContentDescription("Next page")
        next.requestFocus().performKeyInput { keyDown(Key.VolumeDown) }
        composeRule.onNodeWithTag("outside").requestFocus().assertIsFocused()
        composeRule.waitForIdle()
        next.requestFocus().performKeyInput { keyUp(Key.VolumeDown) }
        composeRule.runOnIdle { assertEquals(listOf(KeyEventType.KeyUp), passed) }
    }

    @Test
    fun changingThePageStateTransfersAnAttachedScroll() {
        val other = RisoPageState()
        var pager by mutableStateOf(state)
        show {
            Column(REGION.risoVerticalScroll(state = rememberScrollState(), pageState = pager)) { Tall() }
        }
        composeRule.runOnIdle {
            assertTrue(state.hasNext)
            pager = other
        }
        composeRule.runOnIdle {
            assertNull(state.page)
            state.nextPage()
            other.nextPage()
        }
        composeRule.runOnIdle {
            assertNull(state.page)
            assertEquals(2, other.page?.number)
        }
    }

    @Test
    fun turningOffExternalButtonKeysKeepsOnlyTheReleaseOfTheHeldKey() {
        var keys by mutableStateOf(true)
        val passed = mutableListOf<KeyEventType>()
        show {
            Column(Modifier.onKeyEvent {
                if (it.key == Key.VolumeDown) passed += it.type
                false
            }) {
                RisoPagedScroll(modifier = REGION, state = state, paging = RisoPaging.Disabled, pageButtons = false) {
                    Tall()
                }
                RisoPageButtons(pager = state, keys = keys)
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val next = composeRule.onNodeWithContentDescription("Next page")
        next.requestFocus().performKeyInput { keyDown(Key.VolumeDown) }
        composeRule.runOnIdle { keys = false }
        next.performKeyInput { keyUp(Key.VolumeDown) }
        next.performKeyInput { pressKey(Key.VolumeDown) }
        composeRule.runOnIdle {
            assertEquals(2, state.page?.number)
            assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passed)
        }
        next.performClick()
        composeRule.runOnIdle { assertEquals(3, state.page?.number) }
    }

    @Test
    fun unboundedWidthIncludesBothButtonsEvenWithNarrowContent() {
        show {
            Box(Modifier.wrapContentWidth(unbounded = true)) {
                RisoPagedScroll(modifier = Modifier.height(200.dp).testTag("region")) {
                    Spacer(Modifier.width(40.dp).height(800.dp))
                }
            }
        }
        val region = composeRule.onNodeWithTag("region").getUnclippedBoundsInRoot()
        listOf("Previous page", "Next page").forEach { label ->
            val bounds = composeRule.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            assertTrue("Button $bounds outside $region", bounds.left >= region.left && bounds.right <= region.right)
        }
    }

    private fun showPagedScroll(hasPageKeys: Boolean = false) = show {
        if (hasPageKeys) RisoPageKeys(pager = state)
        if (isShown) {
            RisoPagedScroll(
                modifier = REGION,
                state = state,
                paging = NO_OVERLAP,
                onPageTurn = { turns += it.number },
            ) {
                Tall()
            }
        }
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(content = content)
        }
    }

    @Composable
    private fun Tall() {
        Box(modifier = Modifier.height(60.dp).testTag("top")) {
            RisoButton(onClick = {}, modifier = Modifier.testTag("focus")) { Text("Top") }
        }
        Spacer(modifier = Modifier.height(contentHeight - 60.dp))
    }

    private fun press(keyCode: Int): Boolean = composeRule.runOnUiThread {
        val isHandled = send(KeyEvent.ACTION_DOWN, keyCode)
        assertEquals("the release goes where the press went", isHandled, send(KeyEvent.ACTION_UP, keyCode))
        isHandled
    }

    private fun send(action: Int, keyCode: Int): Boolean =
        composeRule.activity.window.sendKey(KeyEvent(0L, 0L, action, keyCode, 0, 0))
}
