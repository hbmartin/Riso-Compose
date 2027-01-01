package me.haroldmartin.riso

import android.view.KeyEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val ITEMS = List(20) { index -> "Row $index" }

// Sends keys to the window, as a device does, with nothing in it focused: after a tap, Compose has no focused element
// to give a hardware button's key to.
@RunWith(AndroidJUnit4::class)
class RisoPageKeysTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val state = RisoPagedListState()
    private var taps = 0
    private var isEnabled by mutableStateOf(true)

    @Test
    fun afterTouchDedicatedKeysWorkWithoutRegistrationAndVolumePassesThrough() {
        composeRule.setContent { RisoTheme { Rows(state = state) } }
        composeRule.onNodeWithText("Row 1").performClick()
        composeRule.onNode(isFocused()).assertDoesNotExist()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        assertFirstItem(0)
        assertFalse(press(KeyEvent.KEYCODE_PAGE_UP))
    }

    @Test
    fun pageAndVolumeKeysTurnPagesWithoutFocus() {
        showList()

        composeRule.onNodeWithText("Row 1").performClick()
        composeRule.runOnIdle { assertEquals(1, taps) }
        composeRule.onNode(isFocused()).assertDoesNotExist()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(8)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        assertFirstItem(0)
    }

    // Before Android 9 the window doesn't offer unhandled keys to its views. AndroidX does it from ComponentActivity.
    @Test
    @Config(sdk = [26])
    fun keysTurnPagesWithoutFocusOnTheOldestAndroid() {
        showList()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFirstItem(0)
    }

    @Test
    fun aKeyThatCannotTurnThePagePassesOn() {
        showList()

        assertFalse(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFalse(press(KeyEvent.KEYCODE_A))
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON))
        assertFirstItem(0)

        isEnabled = false
        composeRule.waitForIdle()
        assertFalse(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(0)
    }

    @Test
    fun queuedKeysEachTurnAPage() {
        showList()

        composeRule.runOnUiThread {
            repeat(3) { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN) }
            send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN)
        }

        assertFirstItem(12)
    }

    // The one that opened last is what the user is looking at, wherever it is in the code.
    @Test
    fun enablingGivesPriorityOverTheOnesAlreadyActive() {
        assertEnablingGivesPriority()
    }

    @Test
    @Config(sdk = [26])
    fun enablingGivesPriorityOnTheOldestAndroid() {
        assertEnablingGivesPriority()
    }

    private fun assertEnablingGivesPriority() {
        val detail = RisoPagedListState()
        isEnabled = false
        composeRule.setContent {
            RisoTheme {
                RisoPageKeys(pager = detail, enabled = isEnabled)
                RisoPageKeys(pager = state)
                Column {
                    listOf(detail, state).forEach { Rows(state = it) }
                }
            }
        }

        fun assertFirstItems(ofDetail: Int, ofList: Int) = composeRule.runOnIdle {
            assertEquals(ofDetail to ofList, detail.position?.firstIndex to state.position?.firstIndex)
        }

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItems(ofDetail = 0, ofList = 4)

        // Opening it in the middle of a press leaves that press's release to the list.
        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN) })
        isEnabled = true
        composeRule.waitForIdle()
        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN) })
        assertFirstItems(ofDetail = 0, ofList = 8)

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItems(ofDetail = 4, ofList = 8)

        isEnabled = false
        composeRule.waitForIdle()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItems(ofDetail = 4, ofList = 12)
    }

    // Swapping the pager of an already-active handler must not jump ahead of one enabled later.
    @Test
    fun changingPagerDoesNotStealPriorityFromANewerListener() {
        val detail = RisoPagedListState()
        val replacement = RisoPagedListState()
        var activeList by mutableStateOf(state)
        composeRule.setContent {
            RisoTheme {
                RisoPageKeys(pager = activeList)
                RisoPageKeys(pager = detail)
                Column {
                    listOf(activeList, detail).forEach { Rows(state = it) }
                }
            }
        }

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle {
            assertEquals(4 to 0, detail.position?.firstIndex to state.position?.firstIndex)
        }

        activeList = replacement
        composeRule.waitForIdle()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle {
            assertEquals(8 to 0, detail.position?.firstIndex to replacement.position?.firstIndex)
        }
    }

    @Test
    fun disablingMidPressStillConsumesTheRelease() {
        assertDisablingMidPressConsumesRelease()
    }

    @Test
    @Config(sdk = [26])
    fun disablingMidPressStillConsumesTheReleaseOnOldestAndroid() {
        assertDisablingMidPressConsumesRelease()
    }

    private fun assertDisablingMidPressConsumesRelease() {
        showList()

        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN) })
        isEnabled = false
        composeRule.waitForIdle()

        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN) })
        assertFalse(composeRule.runOnUiThread { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN) })
        assertFirstItem(4)
    }

    @Test
    @Config(sdk = [26])
    fun automaticPagingOnApi26HonorsNestedThemeAndVolumeChanges() {
        var settings by mutableStateOf(RisoPaging(keys = false, volumeKeys = true))
        composeRule.setContent {
            RisoTheme(paging = settings) { RisoTheme { Rows(state) } }
        }
        assertFalse(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        composeRule.runOnIdle { settings = settings.copy(keys = true) }
        composeRule.waitForIdle()
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(4)
        composeRule.runOnIdle { settings = RisoPaging() }
        composeRule.waitForIdle()
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN))
    }

    @Test
    fun twoPanesFollowTheActivePaneAndIndependentFallbackWithoutLeakingAtEdges() {
        val detail = RisoPagedListState()
        var fallback by mutableStateOf(RisoPane.Secondary)
        var mode by mutableStateOf(RisoLayoutMode.TwoPane)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Rows(state) },
                    secondaryPane = { Rows(detail) },
                    activePane = RisoPane.Secondary,
                    pageKeyPane = fallback,
                    layoutMode = mode,
                    scrollPanes = false,
                    topBar = { Text(LocalRisoPaneArrangement.current.name) },
                )
            }
        }
        composeRule.onNodeWithText("SideBySide").assertExists()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle {
            assertEquals(4, detail.position?.firstIndex)
            assertEquals(0, state.position?.firstIndex)
            fallback = RisoPane.Primary
        }
        composeRule.waitForIdle()
        assertFalse(press(KeyEvent.KEYCODE_PAGE_UP))
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle {
            assertEquals(4, detail.position?.firstIndex)
            assertEquals(4, state.position?.firstIndex)
            mode = RisoLayoutMode.SinglePane
        }
        composeRule.onNodeWithText("Single").assertExists()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(8, detail.position?.firstIndex) }
    }

    @Test
    fun keyboardFocusWinsOverActivePaneIncludingAtAnEdge() {
        val detail = RisoPagedListState()
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(paging = RisoPaging(volumeKeys = true)) {
                RisoScaffold(
                    primaryPane = { Rows(state) },
                    secondaryPane = { Rows(detail, prefix = "Reader ") },
                    activePane = RisoPane.Secondary,
                    layoutMode = RisoLayoutMode.TwoPane,
                    scrollPanes = false,
                )
            }
        }
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithText("Row 0").requestFocus()
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle {
            assertEquals(4, detail.position?.firstIndex)
            assertEquals(4, state.position?.firstIndex)
        }
    }

    @Test
    fun modalKeysNeverReachAnExplicitActivityHandlerEvenAtTheLastPage() {
        val detail = RisoPagedListState()
        lateinit var window: Window
        var showing by mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                RisoPageKeys(state)
                Rows(state)
                if (showing) {
                    RisoDialog(onDismissRequest = { showing = false }) {
                        window = (LocalView.current.parent as DialogWindowProvider).window
                        Rows(detail, prefix = "Reader ")
                    }
                }
            }
        }
        composeRule.onNodeWithText("Reader Row 1").performClick()
        repeat(5) {
            composeRule.runOnUiThread {
                window.sendKey(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN))
                window.sendKey(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN))
            }
            composeRule.waitForIdle()
        }
        composeRule.runOnIdle {
            assertFalse(detail.hasNext)
            assertTrue(detail.hasPrevious)
            assertEquals(0, state.position?.firstIndex)
            showing = false
        }
        composeRule.onNodeWithText("Row 1").assertIsDisplayed()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
    }

    // A nested scroll hears the key first. It can't move, so the pane turns, and it keeps turning for the repeats.
    @Test
    fun aHeldKeyKeepsTurningThePaneAroundAFocusedNestedScroll() {
        val pane = RisoPageState()
        showInKeyboardMode {
            RisoPagedScroll(state = pane, pageButtons = false) {
                RisoOptionGroup(
                    options = listOf("One", "Two"),
                    selected = "One",
                    onSelectionChange = {},
                    optionLabel = { it },
                )
                Spacer(modifier = Modifier.height(4000.dp))
            }
        }
        composeRule.onNode(isSelectable() and hasText("One")).requestFocus()

        assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = 0))
        assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = 1))
        assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = 2))
        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN) })

        composeRule.runOnIdle { assertEquals(4, pane.page?.number) }
    }

    // The key is the list's until it is let go. At the list's last page the pane around it doesn't take over.
    @Test
    fun aHeldKeyAtTheLastPageOfItsListMovesNothingAroundIt() {
        val pane = RisoPageState()
        showInKeyboardMode {
            RisoPagedScroll(state = pane, pageButtons = false) {
                Rows(state = state)
                Spacer(modifier = Modifier.height(4000.dp))
            }
        }
        composeRule.onNodeWithText("Row 0").requestFocus()

        repeat(4) { assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = it)) }
        assertFirstItem(16)
        // Left to itself, the scroll around the list would take these and move without regard for pages.
        repeat(2) { assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = it + 4)) }
        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN) })
        assertFirstItem(16)
        composeRule.runOnIdle { assertEquals(1, pane.page?.number) }

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(2, pane.page?.number) }
    }

    @Test
    fun aHeldKeyAtTheListEdgeDoesNotScrollAnOrdinaryComposeParent() {
        val scroll = ScrollState(0)
        showInKeyboardMode {
            Column(modifier = Modifier.verticalScroll(scroll)) {
                Rows(state = state)
                Spacer(modifier = Modifier.height(4000.dp))
            }
        }
        composeRule.onNodeWithText("Row 0").requestFocus()

        repeat(4) { assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = it)) }
        assertFirstItem(16)
        assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = 4))
        assertTrue(composeRule.runOnUiThread { send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN) })
        composeRule.runOnIdle { assertEquals(0, scroll.value) }

        assertTrue(hold(KeyEvent.KEYCODE_PAGE_DOWN, repeat = 0))
        composeRule.runOnUiThread { send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN) }
        composeRule.runOnIdle { assertTrue(scroll.value > 0) }
    }

    // A text field moves its cursor with Page Up and Page Down. The volume keys mean nothing to it.
    @Test
    fun volumeKeysTurnPagesWhileATextFieldHasFocusAndPageKeysStayWithIt() {
        var text by mutableStateOf("Note")
        composeRule.setContent {
            RisoTheme(paging = RisoPaging(volumeKeys = true)) {
                Column {
                    RisoTextField(label = "Title", value = text, onValueChange = { text = it })
                    Rows(state = state)
                }
            }
        }
        composeRule.onNode(hasSetTextAction()).requestFocus()
        composeRule.onNode(hasSetTextAction()).assertIsFocused()

        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(4)
        press(KeyEvent.KEYCODE_PAGE_DOWN)
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFirstItem(0)
    }

    @Test
    fun volumeKeysReachTheOtherPaneFromAFocusedEditorInAShortScroll() {
        var hasExplicitRegistration by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme(paging = RisoPaging(volumeKeys = true)) {
                if (hasExplicitRegistration) RisoPageKeys(pager = state, enabled = false)
                RisoScaffold(
                    primaryPane = { Rows(state) },
                    secondaryPane = {
                        RisoPagedScroll(pageButtons = false) {
                            RisoTextField(label = "Note", value = "Short note", onValueChange = {})
                        }
                    },
                    layoutMode = RisoLayoutMode.TwoPane,
                    scrollPanes = false,
                )
            }
        }
        val editor = composeRule.onNode(hasSetTextAction()).requestFocus().assertIsFocused()

        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(4)
        press(KeyEvent.KEYCODE_PAGE_DOWN)
        editor.assertIsFocused()
        assertFirstItem(4)

        composeRule.runOnIdle { hasExplicitRegistration = true }
        composeRule.waitForIdle()
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(4)
    }

    // A pane with pages keeps the volume keys of an editor inside it, at its edge too, as it does for any focused
    // control. The other pane's list must not turn in its place.
    @Test
    fun volumeKeysStayWithTheScrollOfAFocusedEditorAtItsEdge() {
        val pane = RisoPageState()
        composeRule.setContent {
            RisoTheme(paging = RisoPaging(volumeKeys = true)) {
                RisoScaffold(
                    primaryPane = { Rows(state) },
                    secondaryPane = {
                        RisoPagedScroll(state = pane, pageButtons = false) {
                            RisoTextField(label = "Note", value = "Long note", onValueChange = {})
                            Spacer(modifier = Modifier.height(2000.dp))
                        }
                    },
                    layoutMode = RisoLayoutMode.TwoPane,
                    scrollPanes = false,
                )
            }
        }
        composeRule.onNodeWithText("Row 1").performClick()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
        composeRule.onNode(hasSetTextAction()).requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(1, pane.page?.number) }

        assertFalse(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        composeRule.runOnIdle { assertEquals(2, pane.page?.number) }
        assertFirstItem(4)
    }

    @Test
    fun aListThatRefusesAKeyDoesNotKeepItFromAnother() {
        val loud = RisoPagedListState()
        var isQuietListPaging by mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoTheme(paging = RisoTheme.paging.copy(volumeKeys = true)) { Rows(loud, prefix = "Loud ") }
                    RisoTheme(paging = RisoTheme.paging.copy(keys = isQuietListPaging)) { Rows(state) }
                }
            }
        }
        composeRule.onNodeWithText("Row 1").performClick()

        // Both lists take Page Down, and nothing says which is meant.
        assertFalse(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        composeRule.runOnIdle { assertEquals(4 to 0, loud.position?.firstIndex to state.position?.firstIndex) }

        isQuietListPaging = false
        composeRule.waitForIdle()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(8 to 0, loud.position?.firstIndex to state.position?.firstIndex) }
    }

    // After a tap nothing is focused. The list pages to its end, then the pane around it, and back the same way.
    @Test
    fun aListInsideAScrollPagesFirstAndThenTheScrollAroundIt() {
        val pane = RisoPageState()
        composeRule.setContent {
            RisoTheme {
                RisoPagedScroll(state = pane, pageButtons = false) {
                    Rows(state = state)
                    Spacer(modifier = Modifier.height(4000.dp))
                }
            }
        }
        composeRule.onNodeWithText("Row 1").performClick()
        composeRule.onNode(isFocused()).assertDoesNotExist()

        repeat(4) { assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN)) }
        assertFirstItem(16)
        composeRule.runOnIdle { assertEquals(1, pane.page?.number) }
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(2, pane.page?.number) }

        // The list is out of sight now, so the pane comes back before the list turns.
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        composeRule.runOnIdle { assertEquals(1 to 16, pane.page?.number to state.position?.firstIndex) }
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        assertFirstItem(12)
    }

    @Test
    fun thePaneTheKeysAreNotMeantForPagesWhileTheOtherHasNothingToPage() {
        val detail = RisoPagedListState()
        var isListShort by mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { if (isListShort) Text("Nothing yet") else Rows(state) },
                    secondaryPane = { Rows(detail, prefix = "Reader ") },
                    pageKeyPane = RisoPane.Primary,
                    layoutMode = RisoLayoutMode.TwoPane,
                    scrollPanes = false,
                )
            }
        }
        composeRule.onNodeWithText("Reader Row 1").performClick()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(4, detail.position?.firstIndex) }

        isListShort = false
        composeRule.waitForIdle()
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(4 to 4, detail.position?.firstIndex to state.position?.firstIndex) }
    }

    @Test
    fun aNestedLayoutInTheFallbackPaneKeepsItsOwnPanePreference() {
        val detail = RisoPagedListState()
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Text("Nothing yet") },
                    secondaryPane = {
                        RisoScaffold(
                            primaryPane = { Rows(state) },
                            secondaryPane = { Rows(detail, prefix = "Detail ") },
                            pageKeyPane = RisoPane.Primary,
                            layoutMode = RisoLayoutMode.TwoPane,
                            scrollPanes = false,
                        )
                    },
                    pageKeyPane = RisoPane.Primary,
                    layoutMode = RisoLayoutMode.TwoPane,
                    scrollPanes = false,
                )
            }
        }
        composeRule.onNodeWithText("Row 1").performClick()
        composeRule.onNode(isFocused()).assertDoesNotExist()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        composeRule.runOnIdle { assertEquals(4 to 0, state.position?.firstIndex to detail.position?.firstIndex) }
    }

    @Test
    fun theSharedScrollOfAPickerDialogDoesNotBlockItsFallbackPane() {
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose a row",
                    modifier = Modifier.height(280.dp),
                    primaryPane = {
                        window = (LocalView.current.parent as DialogWindowProvider).window
                        Text("Primary has no pager")
                    },
                    secondaryPane = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            Rows(state)
                        }
                    },
                    dismiss = RisoPickerAction("Cancel", {}),
                    layoutMode = RisoLayoutMode.TwoPane,
                    minimumPaneHeight = 430.dp,
                )
            }
        }
        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN, window = window))
        composeRule.onNodeWithText("Row 1").assertIsDisplayed().performClick()
        composeRule.onNode(isFocused()).assertDoesNotExist()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN, window = window))
        assertFirstItem(4)
    }

    // A dialog of Compose's own takes the locals of the pane that opened it, and is all there is to page in its window.
    @Test
    fun aDialogOpenedFromThePaneTheKeysAreNotMeantForStillPages() {
        val detail = RisoPagedListState()
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Rows(state) },
                    secondaryPane = {
                        Dialog(onDismissRequest = {}) {
                            window = (LocalView.current.parent as DialogWindowProvider).window
                            Rows(detail, prefix = "Reader ")
                        }
                    },
                    pageKeyPane = RisoPane.Primary,
                    layoutMode = RisoLayoutMode.TwoPane,
                    scrollPanes = false,
                )
            }
        }
        composeRule.onNodeWithText("Reader Row 1").performClick()

        composeRule.runOnUiThread {
            assertTrue(window.sendKey(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN)))
            assertTrue(window.sendKey(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN)))
        }
        composeRule.runOnIdle { assertEquals(4 to 0, detail.position?.firstIndex to state.position?.firstIndex) }
    }

    private fun showInKeyboardMode(content: @Composable () -> Unit) {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(content = content)
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
    }

    private fun showList() {
        composeRule.setContent {
            RisoTheme(paging = RisoPaging(volumeKeys = true)) {
                RisoPageKeys(pager = state, enabled = isEnabled)
                Rows(state = state)
            }
        }
        assertFirstItem(0)
    }

    @Composable
    private fun Rows(state: RisoPagedListState, prefix: String = "") {
        Column(modifier = Modifier.height(200.dp)) {
            RisoPagedColumn(items = ITEMS, itemKey = { it }, state = state, pageButtons = false) { item ->
                Text(
                    text = prefix + item,
                    modifier = Modifier.fillMaxWidth().height(50.dp).risoClickable(onClick = { taps++ }),
                )
            }
        }
    }

    private fun assertFirstItem(index: Int) {
        composeRule.runOnIdle { assertEquals(index, state.position?.firstIndex) }
        composeRule.onNodeWithText("Row $index").assertExists()
    }

    private fun press(keyCode: Int, metaState: Int = 0, window: Window = composeRule.activity.window): Boolean =
        composeRule.runOnUiThread {
            val isHandled = send(KeyEvent.ACTION_DOWN, keyCode, metaState, window = window)
            val isReleaseHandled = send(KeyEvent.ACTION_UP, keyCode, metaState, window = window)
            assertEquals("the release goes where the press went", isHandled, isReleaseHandled)
            isHandled
        }

    // One press of a key that is being held down: the first, or one of the repeats that follow it.
    private fun hold(keyCode: Int, repeat: Int): Boolean {
        val isHandled = composeRule.runOnUiThread { send(KeyEvent.ACTION_DOWN, keyCode, repeat = repeat) }
        composeRule.waitForIdle()
        return isHandled
    }

    private fun send(
        action: Int,
        keyCode: Int,
        metaState: Int = 0,
        repeat: Int = 0,
        window: Window = composeRule.activity.window,
    ): Boolean = window.sendKey(KeyEvent(0L, 0L, action, keyCode, repeat, metaState))
}
