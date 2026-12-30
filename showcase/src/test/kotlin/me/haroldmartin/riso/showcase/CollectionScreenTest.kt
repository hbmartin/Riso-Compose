package me.haroldmartin.riso.showcase

import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.riso.RisoLayoutMode
import me.haroldmartin.riso.RisoLayoutTokens
import me.haroldmartin.riso.RisoPagedListState
import me.haroldmartin.riso.RisoPane
import me.haroldmartin.riso.RisoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp")
class CollectionScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ShowcaseActivity>()

    private val searchField get() = composeRule.onNode(hasSetTextAction())
    private val heading get() = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun backFromAReaderReturnsToTheListAfterTheScreenIsRecreated() {
        openCollection()
        composeRule.onAllNodes(isRow).onFirst().performClick()
        composeRule.onNodeWithText("Remove").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()

        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNode(hasText("Articles") and heading).assertIsDisplayed()
        composeRule.onAllNodes(isRow).onFirst().assertIsDisplayed()
    }

    // The keyboard takes its height from the screen as soon as the field has the focus.
    @Test
    fun theSearchFieldStaysWhileTheKeyboardShortensTheScreen() {
        var size by mutableStateOf(DpSize(width = 400.dp, height = 500.dp))
        showScreen(size = { size })

        searchField.performClick().assertIsFocused()
        composeRule.runOnIdle { size = size.copy(height = 200.dp) }

        searchField.assertIsFocused().assertIsDisplayed().performTextInput("ink")
        searchField.assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Search and filters").assertDoesNotExist()
    }

    @Test
    fun pageKeysTurnPagesAgainAfterASearch() {
        openCollection()
        searchField.performClick()
        searchField.performTextInput("e")
        searchField.assertIsFocused().performImeAction()

        searchField.assertIsNotFocused()
        val position = shownPosition()
        pressPageDown()
        assertNotEquals(position, shownPosition())
    }

    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun pageKeysTurnTheReadersPagesWhenAnArticleOpensWhileSearching() {
        openCollection()
        val list = shownPosition()
        searchField.performClick()
        composeRule.onAllNodes(isRow).onFirst().performClick()

        searchField.assertIsNotFocused()
        val reader = shownPositions().last()
        pressPageDown()
        assertEquals(list, shownPositions().first())
        assertNotEquals(reader, shownPositions().last())
    }

    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun pageKeysTurnTheResultsPagesAfterASearchBesideAnOpenArticle() {
        openCollection()
        composeRule.onAllNodes(isRow).onFirst().performClick()
        searchField.performClick()
        searchField.performTextInput("e")
        searchField.performImeAction()

        val (list, reader) = shownPositions()
        pressPageDown()
        assertNotEquals("the results", list, shownPositions().first())
        assertEquals("the article", reader, shownPositions().last())
    }

    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun pageKeysTurnTheListPagesAfterFilteringOrClearingSearchBesideAnOpenArticle() {
        openCollection()
        composeRule.onAllNodes(isRow).onFirst().performClick()
        // Focus the reader so pagingTarget starts on Secondary, then switch filter to Unread.
        composeRule.onNode(hasText("Unread") and isSelectable()).performClick()

        val (filteredList, readerBefore) = shownPositions()
        pressPageDown()
        assertNotEquals("filtered results", filteredList, shownPositions().first())
        assertEquals("article stays put", readerBefore, shownPositions().last())

        // Re-focus the article, type in search, then click Clear search -> page keys target the list again.
        composeRule.onNode(hasText("All") and isSelectable()).performClick()
        composeRule.onAllNodes(isRow).onFirst().performClick()
        searchField.performClick()
        searchField.performTextInput("e")
        searchField.performImeAction()
        composeRule.onAllNodes(isRow).onFirst().performClick()
        composeRule.onNodeWithContentDescription("Clear search").performClick()

        val (clearedList, readerAfter) = shownPositions()
        pressPageDown()
        assertNotEquals("cleared results", clearedList, shownPositions().first())
        assertEquals("article stays put after clear", readerAfter, shownPositions().last())
    }

    @Test
    fun undoKeepsWhatChangedAfterTheRemoval() {
        val viewModel = CollectionViewModel()
        val ids = viewModel.uiState.articles.map { it.id }
        val removed = ids[2]
        val saved = viewModel.uiState.articles.last { !it.isSaved }.id

        viewModel.setPendingRemoval(removed)
        viewModel.confirmRemove(removed)
        viewModel.toggleSaved(saved)
        viewModel.applyLabAction(CollectionLabAction.InsertAbove)
        viewModel.applyLabAction(CollectionLabAction.RemoveAnchor(ids[3]))
        viewModel.resolveUndo(isApply = true)

        val articles = viewModel.uiState.articles
        assertEquals(ids - ids[3], articles.drop(1).map { it.id })
        assertTrue("the article must still be saved", articles.single { it.id == saved }.isSaved)
        assertEquals(null, viewModel.uiState.undo)
    }

    @Test
    fun undoRestoresTheLastArticleAtTheEndAndNeverRepeatsAnArticle() {
        val viewModel = CollectionViewModel()
        val articles = viewModel.uiState.articles
        val ids = articles.map { it.id }

        viewModel.setPendingRemoval(ids.last())
        viewModel.confirmRemove(ids.last())
        viewModel.resolveUndo(isApply = true)
        assertEquals(ids, viewModel.uiState.articles.map { it.id })

        // Restoring an undo whose article is already present must not duplicate it.
        val duplicateUndo = ArticleUndo(
            message = "Article removed",
            article = articles.first(),
            followingIds = ids.drop(1),
        )
        assertEquals(ids, articles.restore(duplicateUndo).map { it.id })

        // Loading clears undo and brings all articles back cleanly.
        viewModel.setPendingRemoval(ids.first())
        viewModel.confirmRemove(ids.first())
        repeat(2) { viewModel.applyLabAction(CollectionLabAction.ToggleLoading) }
        viewModel.resolveUndo(isApply = true)
        assertEquals(ids, viewModel.uiState.articles.map { it.id })
    }

    // The position's line must not take the list's last room and then give it back, over and over.
    @Test
    fun theListSettlesAtEveryHeight() {
        val pager = RisoPagedListState()
        var size by mutableStateOf(DpSize(width = 400.dp, height = 200.dp))
        showScreen(size = { size }, pager = pager, errorMessage = "Couldn't sync articles. Check your connection.")

        composeRule.mainClock.autoAdvance = false
        val counts = mutableSetOf<Int>()
        val unsettled = (200..420 step 5).filter { height ->
            composeRule.runOnIdle { size = size.copy(height = height.dp) }
            repeat(6) { nextFrame() }
            val positions = List(6) {
                nextFrame()
                pager.position
            }
            counts += positions.map { it?.itemCount ?: 0 }
            positions.toSet().size > 1
        }
        composeRule.mainClock.autoAdvance = true
        assertEquals("heights where the list never settles", emptyList<Int>(), unsettled)
        assertEquals("the heights must leave the list no room, and then some", setOf(0, 25), counts)
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun searchAndFiltersAreUsableOnALandscapePhone() {
        openCollection()
        composeRule.onNodeWithText("Search and filters").performClick()

        val saved = composeRule.onNode(hasText("Saved") and isSelectable())
        saved.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        saved.assertIsSelected()
        composeRule.onNode(hasText("All") and isSelectable()).performClick()
        searchField.assertIsDisplayed().performTextInput("Field Guide")
        searchField.performImeAction()

        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNodeWithText("Field Guide to E-Ink Page Turns").assertIsDisplayed()

        // Typing a query in the dialog and tapping Done also applies it.
        composeRule.onNodeWithText("Search and filters").performClick()
        composeRule.onNodeWithContentDescription("Clear search").performClick()
        searchField.performTextInput("Long Passage")
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNodeWithText("Long Passage Without Artificial Breaks").assertIsDisplayed()
    }

    @Test
    fun controlsDialogClosesWhenWindowGrowsTallEnoughForInlineControls() {
        var size by mutableStateOf(DpSize(width = 400.dp, height = 200.dp))
        showScreen(size = { size })

        composeRule.onNodeWithText("Search and filters").performClick()
        composeRule.onNode(isDialog()).assertIsDisplayed()

        composeRule.runOnIdle { size = DpSize(width = 400.dp, height = 500.dp) }
        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNode(hasText("Saved") and isSelectable()).assertIsDisplayed()
    }

    // Opening the dialog hides the keyboard, which makes the pane taller again.
    @Test
    fun controlsDialogStaysOpenWhenTheKeyboardThatShortenedTheScreenHides() {
        var size by mutableStateOf(DpSize(width = 400.dp, height = 500.dp))
        showScreen(size = { size })
        searchField.performClick().assertIsFocused()
        composeRule.runOnIdle { size = size.copy(height = 300.dp) }

        composeRule.onNodeWithText("Filters").performClick()
        searchField.assertIsNotFocused()
        composeRule.runOnIdle { size = size.copy(height = 500.dp) }

        composeRule.onNode(isDialog()).assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNode(isDialog()).assertDoesNotExist()
    }

    // A search takes the focus from the field at once, but the keyboard needs a moment to go.
    @Test
    fun controlsDialogStaysOpenWhenItOpensWhileTheKeyboardIsStillHiding() {
        var size by mutableStateOf(DpSize(width = 400.dp, height = 300.dp))
        showScreen(size = { size })
        showKeyboard(height = 200)
        searchField.assertIsNotFocused()

        composeRule.onNodeWithText("Filters").performClick()
        showKeyboard(height = 0)
        composeRule.runOnIdle { size = size.copy(height = 500.dp) }

        composeRule.onNode(isDialog()).assertIsDisplayed()
    }

    @Test
    fun controlsDialogOpenedOverTheKeyboardClosesWhenTheWindowGrows() {
        var size by mutableStateOf(DpSize(width = 400.dp, height = 300.dp))
        var windowSize by mutableStateOf(IntSize(width = 400, height = 500))
        showScreen(size = { size }, windowSize = { windowSize })
        searchField.performClick().assertIsFocused()
        composeRule.onNodeWithText("Filters").performClick()
        composeRule.runOnIdle { size = size.copy(height = 500.dp) }
        composeRule.onNode(isDialog()).assertIsDisplayed()

        composeRule.runOnIdle {
            windowSize = IntSize(width = 400, height = 700)
            size = size.copy(height = 700.dp)
        }
        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNode(hasText("Saved") and isSelectable()).assertIsDisplayed()
    }

    // When "Search and filters" opens while the keyboard is still hiding on a very short pane, the pane growing back
    // must not remove the search field from the open dialog or discard what the user typed in it.
    @Test
    fun controlsDialogOpenedOverHidingKeyboardKeepsItsSearchFieldWhenPaneGrows() {
        var size by mutableStateOf(DpSize(width = 400.dp, height = 200.dp))
        var searchedQuery: String? = null
        showScreen(size = { size }, onSearch = { searchedQuery = it })
        showKeyboard(height = 200)

        composeRule.onNodeWithText("Search and filters").performClick()
        showKeyboard(height = 0)
        composeRule.runOnIdle { size = size.copy(height = 500.dp) }

        composeRule.onNode(isDialog()).assertIsDisplayed()
        composeRule.onNode(hasText("Search and filters") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
            .performTextInput("Long Passage")
        composeRule.onNodeWithText("Done").performClick()

        composeRule.onNode(isDialog()).assertDoesNotExist()
        assertEquals("Long Passage", searchedQuery)
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun controlsDialogAndItsQuerySurviveARecreation() {
        openCollection()
        composeRule.onNodeWithText("Search and filters").performClick()
        searchField.performTextInput("Long Passage")

        composeRule.activityRule.scenario.recreate()

        composeRule.onNode(isDialog()).assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNodeWithText("Long Passage Without Artificial Breaks").assertIsDisplayed()
    }

    // The dialog must not wait behind the reader, where it would keep the page keys off, nor come back with the list.
    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun controlsDialogClosesWhenTheReaderTakesTheListsPlace() {
        var layoutMode by mutableStateOf(RisoLayoutMode.TwoPane)
        showScreen(
            size = { DpSize(width = 1000.dp, height = 300.dp) },
            selectedId = sampleArticles().first().id,
            layoutMode = { layoutMode },
        )
        composeRule.onNodeWithText("Filters").performClick()
        composeRule.onNode(isDialog()).assertIsDisplayed()

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.SinglePane }
        composeRule.onNode(isDialog()).assertDoesNotExist()
        val position = shownPosition()
        pressPageDown()
        assertNotEquals("the reader's page", position, shownPosition())

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.TwoPane }
        composeRule.onNodeWithText("Filters").assertIsDisplayed()
        composeRule.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w720dp-h1160dp-port-mdpi")
    fun stackedReaderSearchSurvivesKeyboard() {
        openCollection()
        composeRule.onAllNodes(isRow).onFirst().performClick()
        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        searchField.performClick().assertIsFocused()
        showKeyboard(height = 400)
        searchField.assertIsFocused().assertIsDisplayed().performTextInput("ink")
    }

    @Test
    @Config(qualifiers = "w720dp-h1160dp-port-mdpi")
    fun stackedReaderSearchSurvivesKeyboardResize() {
        var size by mutableStateOf(DpSize(width = 700.dp, height = 1000.dp))
        showScreen(size = { size }, selectedId = sampleArticles().first().id)
        searchField.performClick().assertIsFocused()
        composeRule.runOnIdle { size = size.copy(height = 700.dp) }
        searchField.assertIsFocused().assertIsDisplayed().performTextInput("ink")
    }

    private fun showKeyboard(height: Int) {
        composeRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .build()
            ViewCompat.dispatchApplyWindowInsets(composeRule.activity.window.decorView, insets)
        }
        composeRule.waitForIdle()
    }

    private fun nextFrame() {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun openCollection() {
        composeRule.onNodeWithText("Example: Collection").performClick()
        composeRule.onNode(hasText("Articles") and heading).assertIsDisplayed()
    }

    private fun showScreen(
        size: () -> DpSize,
        pager: RisoPagedListState = RisoPagedListState(),
        errorMessage: String? = null,
        selectedId: String? = null,
        layoutMode: () -> RisoLayoutMode = { RisoLayoutMode.Auto },
        windowSize: () -> IntSize = { IntSize.Zero },
        onSearch: (String) -> Unit = {},
    ) {
        val window = object : WindowInfo {
            override val isWindowFocused = true
            override val containerSize get() = windowSize()
        }
        val state = CollectionUiState(
            articles = sampleArticles(),
            selectedId = selectedId,
            activePane = if (selectedId == null) RisoPane.Primary else RisoPane.Secondary,
            errorMessage = errorMessage,
        )
        val callbacks = noCallbacks.copy(onSearch = onSearch)
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                    CompositionLocalProvider(LocalWindowInfo provides window) {
                        Box(modifier = Modifier.size(size())) {
                            CollectionScreen(
                                state = state,
                                searchState = rememberTextFieldState(),
                                callbacks = callbacks,
                                listPager = pager,
                                layoutMode = layoutMode(),
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun shownPosition(): String = shownPositions().first()

    private fun shownPositions(): List<String> =
        composeRule.onAllNodes(hasText("–", substring = true) and hasText(" of ", substring = true))
            .fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString(separator = "") { it.text } }

    private fun pressPageDown() {
        composeRule.runOnUiThread {
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                composeRule.activity.window.sendHardwareKey(KeyEvent(action, KeyEvent.KEYCODE_PAGE_DOWN))
            }
        }
        composeRule.waitForIdle()
    }

    private companion object {
        val isRow = SemanticsMatcher("is a row") { node ->
            val isOpening = SemanticsActions.OnClick in node.config && node.config[SemanticsActions.OnClick].label == "Read"
            isOpening && node.layoutInfo.isPlaced
        }
        val noCallbacks = CollectionCallbacks(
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
    }
}
