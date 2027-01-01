package me.haroldmartin.riso.showcase

import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.Window
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.riso.RisoLayoutTokens
import me.haroldmartin.riso.RisoPagedListState
import me.haroldmartin.riso.RisoPane
import me.haroldmartin.riso.RisoPaging
import me.haroldmartin.riso.RisoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w480dp-h800dp")
class CollectionExampleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ShowcaseActivity>()

    // Section 3.1 walkthrough + I01: paging, reader return, search/filter, trailing save, cancel/confirm/undo, error/retry.
    @Test
    fun collectionWalkthroughCoversPagingSearchRemovalUndoAndErrorRecovery() {
        openCollection()
        position("1–", " of 25").assertIsDisplayed()

        // Step 1: Turn two pages and open an article.
        repeat(2) { composeRule.onNodeWithContentDescription("Next page").performClick() }
        val pageAfterTwoTurns = shownPosition(" of 25")
        assertFalse("expected page past start: $pageAfterTwoTurns", pageAfterTwoTurns.startsWith("1–"))
        val firstVisibleRow = composeRule.onAllNodes(hasClickLabel("Read") and isPlaced).onFirst()
        firstVisibleRow.performClick()

        // Step 2: Turn a page in the detail pane, then return to the exact same list position.
        composeRule.onNodeWithContentDescription("Next page").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(pageAfterTwoTurns, shownPosition(" of 25"))

        // Step 3: Search, change filter, and toggle a row's saved flag without opening the article.
        val search = composeRule.onNode(hasSetTextAction())
        search.performTextInput(DUPLICATE_TITLE)
        search.performImeAction()
        composeRule.onNodeWithText("1–2 of 2").assertIsDisplayed()

        val issue19Save = composeRule.onNodeWithContentDescription("Save: $DUPLICATE_TITLE (Issue 19 · 6 min read)")
        issue19Save.assertIsOff().performClick()
        composeRule.onNodeWithContentDescription("Saved: $DUPLICATE_TITLE (Issue 19 · 6 min read)").assertIsOn()
        // Toggling saved did not open the article.
        composeRule.onNode(hasText("Articles") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()

        composeRule.onNode(hasText("Saved") and isSelectable()).performClick()
        composeRule.onNodeWithText("1–2 of 2").assertIsDisplayed()

        // Zero matches -> Clear filters restores rows and a valid position.
        composeRule.onNodeWithContentDescription("Clear search").performClick()
        search.performTextInput("zzznomatch")
        search.performImeAction()
        composeRule.onNodeWithText("No matching articles").assertIsDisplayed()
        composeRule.onNodeWithText("Clear filters").performClick()
        position("1–", " of 25").assertIsDisplayed()

        // Step 4: Open an article, open removal dialog, cancel once, confirm once, verify persistent Undo.
        composeRule.onAllNodes(hasText("Field Guide to E-Ink Page Turns") and isPlaced).onFirst().performClick()
        composeRule.onNodeWithText("Remove").performClick()
        composeRule.onNodeWithText("Remove this article?").assertIsDisplayed()
        composeRule.onNodeWithText("Keep article").performClick()
        composeRule.onNodeWithText("Remove this article?").assertDoesNotExist()
        composeRule.onNodeWithText("Remove").assertIsDisplayed()

        composeRule.onNodeWithText("Remove").performClick()
        composeRule.onNode(hasText("Remove") and hasAnyAncestor(isDialog())).performClick()
        // Removing selected article returns to list in compact mode and shows persistent Undo bar.
        composeRule.onNodeWithText("Article removed").assertIsDisplayed()
        position("1–", " of 24").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.onNodeWithText("Article removed").assertDoesNotExist()
        // Restoring art-01 above the current art-02 anchor preserves art-02 at index 1.
        position("2–", " of 25").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous page").performClick()
        position("1–", " of 25").assertIsDisplayed()

        // Step 5 (I01): Trigger load failure with data -> keep list usable -> Retry -> static success state.
        composeRule.onNodeWithText("Showcase controls").performClick()
        composeRule.onNodeWithText("Toggle error").performClick()
        composeRule.onNodeWithText("Couldn't sync articles. Check your connection.").assertIsDisplayed()
        position("1–", " of 25").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithText("Couldn't sync articles. Check your connection.").assertDoesNotExist()
        position("1–", " of 25").assertIsDisplayed()

        // Empty source -> error with no data must never imply empty source -> Retry recovers.
        composeRule.onNodeWithText("Clear data").performClick()
        composeRule.onNodeWithText("No articles yet").assertIsDisplayed()
        composeRule.onNodeWithText("Toggle error").performClick()
        composeRule.onNodeWithText("No articles yet").assertDoesNotExist()
        composeRule.onNodeWithText("Couldn't sync articles. Check your connection.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        position("1–", " of 25").assertIsDisplayed()

        // Loading state keeps Back usable.
        composeRule.onNodeWithText("Toggle loading").performClick()
        composeRule.onNodeWithText("Loading articles…").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Example: Collection").assertIsDisplayed()
    }

    // P03: Turn through a paragraph taller than two viewports in both directions and reach a final short page.
    @Test
    @Config(qualifiers = "w360dp-h520dp")
    fun tallParagraphTurnsCleanlyInBothDirectionsAndReachesFinalShortPage() {
        openCollection()
        val search = composeRule.onNode(hasSetTextAction())
        search.performTextInput("Long Passage Without Artificial Breaks")
        search.performImeAction()
        composeRule.onAllNodes(
            hasClickLabel("Read") and hasText("Long Passage Without Artificial Breaks") and isPlaced,
        ).onFirst().performClick()

        val next = composeRule.onNodeWithContentDescription("Next page")
        val prev = composeRule.onNodeWithContentDescription("Previous page")
        var sameRangeTurns = 0
        var totalTurns = 0
        var lastRange = ""
        while (totalTurns < 20) {
            val currentRange = shownPosition(" of 3")
            if (currentRange == "2–2 of 3" && lastRange == "2–2 of 3") sameRangeTurns++
            lastRange = currentRange
            if (!isNodeEnabled(next)) break
            next.performClick()
            totalTurns++
        }
        assertTrue("tall paragraph should span multiple turns with same item range", sameRangeTurns >= 1)
        composeRule.onNodeWithText("Closing note on the final short page after the tall passage.").assertIsDisplayed()
        next.assertIsNotEnabled()

        var backTurns = 0
        while (backTurns < 20 && isNodeEnabled(prev)) {
            prev.performClick()
            backTurns++
        }
        assertEquals(totalTurns, backTurns)
        composeRule.onNodeWithText("Opening summary before the multi-viewport passage.").assertIsDisplayed()
        prev.assertIsNotEnabled()
    }

    // P05: Hardware page and volume keys route to one eligible pager across panes, search focus, modal, and list ends.
    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun twoPaneHardwareKeysRouteToOneActivePagerAndSuspendDuringEditAndDialog() {
        // Volume paging is on, so the checks below that a volume key is left alone can fail. With it off, every volume
        // key is left alone, whatever the screen does.
        openCollectionWithVolumeKeys()
        position("1–", " of 25").assertIsDisplayed()
        composeRule.onNodeWithText("Select an article").assertIsDisplayed()

        // At start of list, VolumeUp is unhandled so system volume works.
        assertFalse(pressWindowKey(KeyEvent.KEYCODE_VOLUME_UP))

        // PageDown / VolumeDown move only the list while no article is selected.
        assertTrue(pressWindowKey(KeyEvent.KEYCODE_PAGE_DOWN))
        val listPage2 = shownPosition(" of 25")
        assertFalse(listPage2.startsWith("1–"))

        // Open an article -> reader becomes the active key target.
        val firstRow = composeRule.onAllNodes(hasClickLabel("Read") and isPlaced).onFirst()
        firstRow.performClick()
        val readerStart = allPositions().single { !it.endsWith(" of 25") }
        assertTrue(pressWindowKey(KeyEvent.KEYCODE_PAGE_DOWN))
        // List stays on page 2 while reader advances.
        assertEquals(listPage2, shownPosition(" of 25"))
        val readerAfter = allPositions().single { !it.endsWith(" of 25") }
        assertFalse("expected reader to advance from $readerStart", readerAfter == readerStart)

        // Focus search field -> hardware paging disabled through both paths.
        val beforeEditPositions = allPositions()
        composeRule.onNode(hasSetTextAction()).requestFocus()
        composeRule.waitForIdle()
        assertFalse(pressWindowKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(beforeEditPositions, allPositions())

        // Open removal dialog -> screen shortcuts suspended; mid-press release never leaks.
        composeRule.onNodeWithText("Remove").performClick()
        composeRule.onNodeWithText("Remove this article?").assertIsDisplayed()
        assertFalse(pressWindowKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        composeRule.onNodeWithText("Keep article").performClick()

        // Exhaust reader to the end -> VolumeDown passes through unhandled and does NOT move the list.
        val listBeforeExhaust = shownPosition(" of 25")
        repeat(15) { pressWindowKey(KeyEvent.KEYCODE_PAGE_DOWN) }
        assertFalse("exhausted reader must pass VolumeDown on", pressWindowKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(listBeforeExhaust, shownPosition(" of 25"))

        // Mid-press release: ACTION_DOWN turns reader backward, then opening dialog disables RisoPageKeys;
        // ACTION_UP is still consumed by the press owner.
        assertTrue(sendWindowKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_UP))
        composeRule.onNodeWithText("Remove").performClick()
        composeRule.waitForIdle()
        assertTrue(sendWindowKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_UP))
        composeRule.onNodeWithText("Keep article").performClick()

        // Clicking a visible pane's own Next page button always moves that pane.
        val nextButtons = composeRule.onAllNodesWithContentDescription("Next page")
        nextButtons.onFirst().performClick()
        assertFalse(shownPosition(" of 25") == listBeforeExhaust)
    }

    // P06: Accessibility paging, scroll-to-index, distinct trailing control activation, and row body activation.
    @Test
    fun accessibilityPagingScrollToIndexAndSeparateRowActions() {
        openCollection()
        val list = composeRule.onNode(hasScrollToIndexAction())

        list.performSemanticsAction(SemanticsActions.PageDown) { assertTrue(it()) }
        assertFalse(shownPosition(" of 25").startsWith("1–"))

        list.performSemanticsAction(SemanticsActions.PageUp) { assertTrue(it()) }
        position("1–", " of 25").assertIsDisplayed()

        list.performScrollToIndex(20)
        position("21–", " of 25").assertIsDisplayed()
        list.performScrollToIndex(0)
        position("1–", " of 25").assertIsDisplayed()

        // Activate trailing control first: toggles saved without opening the article.
        val trailing = composeRule.onNodeWithContentDescription("Save: $THREE_LINE_TITLE (Design Notes · 8 min read)")
        trailing.assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithContentDescription("Saved: $THREE_LINE_TITLE (Design Notes · 8 min read)").assertIsOn()
        composeRule.onNode(hasText("Articles") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()

        // Activate row body: opens the exact article.
        composeRule.onAllNodes(hasText(THREE_LINE_TITLE) and isPlaced).onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.onNode(hasText(THREE_LINE_TITLE) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
    }

    // P08 + short-window IME collapse: boundary transitions preserve selected ID & list position; short height collapses filters.
    @Test
    @Config(qualifiers = "w1000dp-h700dp")
    fun screenBoundariesPreserveStateAndShortWindowCollapsesSecondaryControls() {
        var boxWidth by mutableStateOf(839.dp)
        var boxHeight by mutableStateOf(480.dp)
        val articles = sampleArticles()
        val listPager = RisoPagedListState()
        var uiState by mutableStateOf(
            CollectionUiState(
                articles = articles,
                selectedId = "art-02",
                activePane = RisoPane.Primary,
            ),
        )
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val searchState = rememberTextFieldState()
                RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp), paging = RisoPaging(volumeKeys = true)) {
                    Box(modifier = Modifier.size(width = boxWidth, height = boxHeight)) {
                        CollectionScreen(
                            state = uiState,
                            searchState = searchState,
                            callbacks = noopCallbacks(),
                            listPager = listPager,
                        )
                    }
                }
            }
        }
        composeRule.runOnIdle { listPager.showItem(6) }
        composeRule.runOnIdle { assertEquals(6, listPager.position?.firstIndex) }

        // 839x480 -> SinglePane (secondary pane not shown when activePane is Primary).
        composeRule.onNodeWithText("Remove").assertDoesNotExist()

        // 840x479 -> SinglePane (height below 480dp breakpoint; topBar also takes space so use 600dp total height below).
        composeRule.runOnIdle {
            boxWidth = 840.dp
            boxHeight = 479.dp
        }
        composeRule.onNodeWithText("Remove").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(6, listPager.position?.firstIndex) }

        // Enough height for topBar + 480dp pane area -> TwoPane appears with selected article and list position intact.
        composeRule.runOnIdle { boxHeight = 600.dp }
        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals("art-02", uiState.selectedId)
            assertEquals(6, listPager.position?.firstIndex)
        }

        // Short window (simulating IME open): secondary filter controls collapse behind labeled button while list stays visible.
        composeRule.runOnIdle {
            boxWidth = 400.dp
            boxHeight = 280.dp
        }
        composeRule.onNodeWithText("Filters").assertIsDisplayed()
        composeRule.onNode(hasText("Saved") and isSelectable()).assertDoesNotExist()
        composeRule.onNodeWithText("Filters").performClick()
        composeRule.onNode(hasText("Saved") and isSelectable()).assertIsDisplayed()
    }

    private fun openCollectionWithVolumeKeys() {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RisoTheme(paging = RisoPaging(volumeKeys = true)) { CollectionExample(onClose = {}) }
            }
        }
        composeRule.onNode(hasText("Articles") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
    }

    private fun openCollection() {
        composeRule.onNodeWithText("Example: Collection").performClick()
        composeRule.onNode(hasText("Articles") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
    }

    private fun position(start: String, end: String): SemanticsNodeInteraction =
        composeRule.onNode(hasText(start, substring = true) and hasText(end, substring = true))

    private fun shownPosition(suffix: String): String =
        composeRule.onAllNodes(hasText("–", substring = true) and hasText(suffix, substring = true))
            .onFirst()
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString(separator = "") { it.text }

    private fun allPositions(): List<String> =
        composeRule.onAllNodes(hasText("–", substring = true) and hasText(" of ", substring = true))
            .fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString(separator = "") { it.text } }

    private fun isNodeEnabled(node: SemanticsNodeInteraction): Boolean =
        SemanticsProperties.Disabled !in node.fetchSemanticsNode().config

    private fun pressWindowKey(keyCode: Int): Boolean = composeRule.runOnUiThread {
        val isHandled = sendWindowKey(KeyEvent.ACTION_DOWN, keyCode)
        assertEquals(isHandled, sendWindowKey(KeyEvent.ACTION_UP, keyCode))
        isHandled
    }

    private fun sendWindowKey(action: Int, keyCode: Int): Boolean = composeRule.runOnUiThread {
        composeRule.activity.window.sendHardwareKey(KeyEvent(0L, 0L, action, keyCode, 0, 0))
    }

    private fun noopCallbacks() = CollectionCallbacks(
        onBack = {},
        onSelectArticle = {},
        onCloseReader = {},
        onSearch = {},
        onClearSearch = {},
        onFilterChange = {},
        onClearFilters = {},
        onToggleSaved = {},
        onRequestRemove = {},
        onConfirmRemove = {},
        onCancelRemove = {},
        onUndo = {},
        onDismissUndo = {},
        onRetry = {},
        onLoadSamples = {},
    )

    private companion object {
        val isPlaced = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

        fun hasClickLabel(label: String) = SemanticsMatcher("click label $label") { node ->
            SemanticsActions.OnClick in node.config && node.config[SemanticsActions.OnClick].label == label
        }
    }
}

internal fun Window.sendHardwareKey(event: KeyEvent): Boolean = hasTakenPress(event) || callback.dispatchKeyEvent(event)

private fun Window.hasTakenPress(event: KeyEvent): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    val root = checkNotNull(View::class.java.getMethod("getViewRootImpl").invoke(decorView))
    val manager = root.javaClass.getDeclaredField("mUnhandledKeyManager").apply { isAccessible = true }.get(root)
    manager.javaClass.getDeclaredMethod("preDispatch", KeyEvent::class.java).apply { isAccessible = true }
        .invoke(manager, event)
    val offer = manager.javaClass.getDeclaredMethod("preViewDispatch", KeyEvent::class.java)
    return offer.apply { isAccessible = true }.invoke(manager, event) as Boolean
}
