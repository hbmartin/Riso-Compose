package me.haroldmartin.riso

import android.content.pm.ApplicationInfo
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class RisoSearchPickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val cities = listOf(
        "Amsterdam", "Athens", "Berlin", "Bern", "Cairo", "Dublin", "Helsinki", "Lisbon", "London", "Madrid",
        "Oslo", "Paris", "Prague", "Rome", "Stockholm", "Vienna", "Warsaw", "Zurich",
    )
    private var city by mutableStateOf<String?>(null)
    private var enabled by mutableStateOf(true)
    private val listState = RisoPagedListState()
    private lateinit var input: InputModeManager

    @Test
    fun foldsAccentsForMatchingButKeepsSpellingAndOffersStrictComparison() {
        var strict by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoSearchPicker(
                    options = listOf("São Paulo", "Sa\u0303o Tomé", "London"),
                    selected = city,
                    onSelectionChange = { city = it },
                    label = "City",
                    matches = if (strict) ({ name, query -> name.contains(query, ignoreCase = true) }) else null,
                ) { it }
            }
        }
        field().performTextInput("  sAo  ")
        option("São Paulo").assertIsDisplayed()
        option("Sa\u0303o Tomé").assertIsDisplayed()
        option("London").assertDoesNotExist()
        composeRule.runOnIdle { strict = true }
        option("São Paulo").assertDoesNotExist()
        option("No matches").assertIsDisplayed()
    }

    // The picker that keeps its own query.
    private fun setPicker(emptyMessage: String? = null) {
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 320.dp)) {
                    if (emptyMessage == null) {
                        RisoSearchPicker(
                            options = cities,
                            selected = city,
                            onSelectionChange = { city = it },
                            label = "City",
                            enabled = enabled,
                        ) { it }
                    } else {
                        RisoSearchPicker(
                            options = cities,
                            selected = city,
                            onSelectionChange = { city = it },
                            label = "City",
                            emptyMessage = emptyMessage,
                        ) { it }
                    }
                }
            }
        }
    }

    // The picker whose caller holds the query and the list's place, and filters by the first letters.
    @Composable
    private fun CallerFiltered(query: TextFieldState) {
        RisoTheme {
            Box(modifier = Modifier.size(width = 320.dp, height = 320.dp)) {
                RisoSearchPicker(
                    state = query,
                    options = cities.filter { it.startsWith(prefix = query.text.toString(), ignoreCase = true) },
                    selected = city,
                    onSelectionChange = { city = it },
                    label = "City",
                    listState = listState,
                ) { it }
            }
        }
    }

    private fun field(): SemanticsNodeInteraction = composeRule.onNode(hasSetTextAction())

    private fun option(name: String): SemanticsNodeInteraction = composeRule.onNodeWithText(name)

    // The options on the page. The list also holds rows that aren't on it, so being in the tree isn't enough.
    private fun shown(): List<String> = cities.filter { name ->
        composeRule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() && option(name).isDisplayed()
    }

    @Test
    fun theQueryShowsTheOptionsWhoseLabelContainsItIgnoringCaseAndSpaces() {
        setPicker()

        field().performTextInput(" BER ")

        assertEquals(listOf("Berlin", "Bern"), shown())
        field().performTextReplacement("on")
        assertEquals(listOf("Lisbon", "London"), shown())
    }

    @Test
    fun aClickReportsTheOptionAndOnlyTheSelectedOneIsMarked() {
        setPicker()

        option("Athens").assertIsNotSelected().performClick()

        composeRule.runOnIdle { assertEquals("Athens", city) }
        option("Athens").assertIsSelected()
        option("Amsterdam").assertIsNotSelected()
        // The query and the list stay as they were.
        composeRule.runOnIdle { assertEquals("", field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text) }
    }

    // Options needn't be unique, and one choice has one mark.
    @Test
    fun onlyTheFirstOfEqualOptionsIsMarked() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 320.dp)) {
                    RisoSearchPicker(
                        options = listOf("Oslo", "Bern", "Bern"),
                        selected = "Bern",
                        onSelectionChange = {},
                        label = "City",
                    ) { it }
                }
            }
        }

        val marks = composeRule.onAllNodesWithText("Bern").fetchSemanticsNodes().map { row ->
            row.config[SemanticsProperties.Selected]
        }
        assertEquals(listOf(true, false), marks)
    }

    @Test
    fun aNullSelectionMarksNothingEvenWhenOptionsContainNull() {
        val query = TextFieldState()
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 320.dp)) {
                    RisoSearchPicker(
                        state = query,
                        options = listOf(null, "Bern"),
                        selected = null,
                        onSelectionChange = {},
                        label = "City",
                    ) { it ?: "None" }
                }
            }
        }

        option("None").assertIsNotSelected()
        option("Bern").assertIsNotSelected()
    }

    @Test
    fun aNullSelectionInSelfFilteringOverloadMarksNothingEvenWhenOptionsContainNull() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 320.dp)) {
                    RisoSearchPicker(
                        options = listOf(null, "Bern"),
                        selected = null,
                        onSelectionChange = {},
                        label = "City",
                    ) { it ?: "None" }
                }
            }
        }

        option("None").assertIsNotSelected()
        option("Bern").assertIsNotSelected()
    }

    @Test
    fun aQueryWithoutAMatchSaysSoAndTheClearButtonBringsTheOptionsBack() {
        setPicker()
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }

        field().performTextInput("xyz")

        composeRule.onNodeWithText("No matches").assertIsDisplayed()
        assertEquals(emptyList<String>(), shown())
        composeRule.onNodeWithContentDescription("Clear search").requestFocus().performKeyInput { pressKey(Key.Enter) }

        option("Amsterdam").assertIsDisplayed()
        composeRule.onNodeWithText("No matches").assertDoesNotExist()
        field().assertIsFocused()
    }

    @Test
    fun theEmptyMessageCanBeTheCallers() {
        setPicker(emptyMessage = "No city by that name")

        field().performTextInput("xyz")

        composeRule.onNodeWithText("No city by that name").assertIsDisplayed()
    }

    // A matcher can leave options out before anything is typed, so the selected one's place is among those shown.
    @Test
    fun theListOpensOnTheSelectedOptionAmongTheOnesAMatcherShows() {
        composeRule.setContent {
            RisoTheme {
                RisoSearchPicker(
                    options = cities,
                    selected = "Madrid",
                    onSelectionChange = {},
                    label = "City",
                    modifier = Modifier.size(width = 320.dp, height = 300.dp),
                    matches = { label, _ -> label >= "M" },
                ) { it }
            }
        }

        option("Madrid").assertIsDisplayed().assertIsSelected()
        option("Zurich").assertIsNotDisplayed()
    }

    @Test
    fun theListOpensOnThePageOfTheSelectedOption() {
        city = "Madrid"
        setPicker()

        option("Madrid").assertIsDisplayed().assertIsSelected()
        option("Amsterdam").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Previous page").assertIsDisplayed()

        // A query starts the list over, and so does clearing it.
        field().performTextInput("a")
        option("Amsterdam").assertIsDisplayed()
        field().performTextReplacement("")
        option("Amsterdam").assertIsDisplayed()
    }

    @Test
    fun aNewQueryReturnsTheCallersListToItsFirstPage() {
        val query = TextFieldState()
        composeRule.setContent { CallerFiltered(query = query) }

        composeRule.onNodeWithContentDescription("Next page").performClick()
        composeRule.runOnIdle { assertTrue(checkNotNull(listState.position).firstIndex > 0) }
        field().performTextInput("l")

        composeRule.runOnIdle { assertEquals(0, listState.position?.firstIndex) }
        assertEquals(listOf("Lisbon", "London"), shown())
        // The caller's filter decides: this one looks at the first letters only.
        option("Berlin").assertDoesNotExist()
    }

    @Test
    fun pageKeysTurnThePageFromTheListAndNotFromTheField() {
        val query = TextFieldState()
        composeRule.setContent {
            input = LocalInputModeManager.current
            CallerFiltered(query = query)
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }

        field().requestFocus()
        field().performKeyInput {
            pressKey(Key.PageDown)
            pressKey(Key.VolumeDown)
        }
        composeRule.runOnIdle { assertEquals(0, listState.position?.firstIndex) }

        option("Amsterdam").requestFocus()
        option("Amsterdam").performKeyInput { pressKey(Key.PageDown) }
        composeRule.runOnIdle { assertTrue(checkNotNull(listState.position).firstIndex > 0) }
        option("Amsterdam").assertIsNotDisplayed()
    }

    @Test
    fun withoutPageKeysTheCallersListLeavesThemAlone() = assertPageKeysPassOn {
        RisoSearchPicker(
            state = rememberTextFieldState(),
            options = cities,
            selected = city,
            onSelectionChange = { city = it },
            label = "City",
            keys = false,
        ) { it }
    }

    @Test
    fun withoutPageKeysThePickersOwnListLeavesThemAlone() = assertPageKeysPassOn {
        RisoSearchPicker(
            options = cities,
            selected = city,
            onSelectionChange = { city = it },
            label = "City",
            keys = false,
        ) { it }
    }

    private fun assertPageKeysPassOn(picker: @Composable () -> Unit) {
        val passed = mutableListOf<Pair<Key, KeyEventType>>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Box(
                    modifier = Modifier.size(width = 320.dp, height = 320.dp).onKeyEvent { event ->
                        passed += event.key to event.type
                        false
                    },
                ) { picker() }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        option("Amsterdam").requestFocus()

        option("Amsterdam").performKeyInput { pressKey(Key.VolumeDown) }

        option("Amsterdam").assertIsDisplayed().assertIsFocused()
        composeRule.runOnIdle {
            assertEquals(
                listOf(Key.VolumeDown to KeyEventType.KeyDown, Key.VolumeDown to KeyEventType.KeyUp),
                passed,
            )
        }

        // Compose moves focus down on a Page Down that nothing takes, and the page stays.
        option("Amsterdam").performKeyInput { pressKey(Key.PageDown) }
        option("Amsterdam").assertIsDisplayed()
        option("Athens").assertIsFocused()

        // The list's own buttons still turn its pages.
        composeRule.onNodeWithContentDescription("Next page").performClick()
        option("Amsterdam").assertIsNotDisplayed()
    }

    @Test
    fun arrowKeysCrossPagesWhenThePickersOwnListIsTooShortForButtons() {
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoSearchPicker(
                    options = cities,
                    selected = null,
                    onSelectionChange = {},
                    label = "City",
                    modifier = Modifier.size(width = 320.dp, height = 150.dp),
                ) { it }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
        val firstPage = shown()
        val last = option(firstPage.last()).requestFocus()
        last.performKeyInput { pressKey(Key.DirectionDown) }

        val firstOnNextPage = option(cities[firstPage.size])
        firstOnNextPage.assertIsDisplayed().assertIsFocused()
        firstOnNextPage.performKeyInput { pressKey(Key.DirectionUp) }
        assertEquals(firstPage, shown())
        last.assertIsFocused()

        last.performKeyInput { pressKey(Key.PageDown) }
        firstOnNextPage.assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun arrowKeysCrossPagesInTheCallersNarrowListUntilTheButtonsFit() {
        var width by mutableStateOf(96.dp)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoSearchPicker(
                    state = rememberTextFieldState(),
                    options = cities,
                    selected = null,
                    onSelectionChange = {},
                    label = "City",
                    modifier = Modifier.size(width = width, height = 320.dp),
                    listState = listState,
                    keys = false,
                ) { it }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
        val firstPage = shown()
        assertTrue(firstPage.size > 1)
        val first = option(firstPage.first()).requestFocus()
        first.performKeyInput { pressKey(Key.DirectionUp) }
        field().assertIsFocused()
        assertEquals(firstPage, shown())

        first.requestFocus().performKeyInput { pressKey(Key.DirectionDown) }
        option(firstPage[1]).assertIsFocused()
        assertEquals(firstPage, shown())

        val last = option(firstPage.last()).requestFocus()
        last.performKeyInput {
            pressKey(Key.PageDown)
            pressKey(Key.VolumeDown)
        }
        assertEquals(firstPage, shown())
        last.performKeyInput { pressKey(Key.DirectionDown) }
        val firstOnNextPage = option(cities[firstPage.size])
        firstOnNextPage.assertIsFocused()
        firstOnNextPage.performKeyInput { pressKey(Key.DirectionUp) }
        assertEquals(firstPage, shown())
        last.assertIsFocused()

        composeRule.runOnIdle { listState.showItem(cities.lastIndex) }
        val lastPage = shown()
        option(cities.last()).requestFocus().performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(lastPage, shown())

        composeRule.runOnIdle { listState.showItem(0) }
        composeRule.runOnIdle { width = 320.dp }
        composeRule.onNodeWithContentDescription("Next page").assertExists()
        val widePage = shown()
        option(widePage.last()).requestFocus().performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(widePage, shown())
    }

    @Test
    fun arrowKeysKeepFocusOnAResultThatTakesMoreThanOnePage() {
        val tall = List(9) { "Line $it" }.joinToString(separator = "\n")
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoSearchPicker(
                    options = listOf(tall, "Next result"),
                    selected = null,
                    onSelectionChange = {},
                    label = "City",
                    modifier = Modifier.size(width = 320.dp, height = 150.dp),
                    keys = false,
                ) { it }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val row = option(tall).requestFocus()
        val top = row.getUnclippedBoundsInRoot().top

        row.performKeyInput { pressKey(Key.DirectionDown) }
        row.assertIsFocused()
        assertTrue(row.getUnclippedBoundsInRoot().top < top)

        row.performKeyInput { pressKey(Key.DirectionUp) }
        row.assertIsFocused()
        assertEquals(top, row.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun upFromAnInitiallySelectedResultFocusesItsPredecessorOnAnOverlappingPage() {
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoSearchPicker(
                    options = cities,
                    selected = "Athens",
                    onSelectionChange = {},
                    label = "City",
                    modifier = Modifier.size(width = 96.dp, height = 320.dp),
                    keys = false,
                ) { it }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        assertEquals("Athens", shown().first())
        option("Athens").requestFocus().performKeyInput { pressKey(Key.DirectionUp) }

        option("Athens").assertIsDisplayed()
        option("Amsterdam").assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun sideArrowsLetFocusLeaveAMiddlePageInBothDirections() = assertSideArrowsLeaveMiddlePage(LayoutDirection.Ltr)

    @Test
    fun sideArrowsSwapDirectionsWhenLeavingAMiddlePageInRtl() = assertSideArrowsLeaveMiddlePage(LayoutDirection.Rtl)

    // Focus looks for what is beside, above or below the whole of a row, and a row taller than the list reaches past
    // the field above it and the buttons below it.
    @Test
    fun sideArrowsLeaveAResultTallerThanTheList() = assertSideArrowsLeaveATallResult(LayoutDirection.Ltr)

    @Test
    fun sideArrowsLeaveAResultTallerThanTheListRightToLeft() = assertSideArrowsLeaveATallResult(LayoutDirection.Rtl)

    @Test
    fun sideArrowsLeaveATallResultAtBothListEdges() = assertTallResultExitsAtListEdges(LayoutDirection.Ltr)

    @Test
    fun sideArrowsLeaveATallResultAtBothListEdgesRightToLeft() = assertTallResultExitsAtListEdges(LayoutDirection.Rtl)

    private fun assertTallResultExitsAtListEdges(direction: LayoutDirection) {
        val tall = List(40) { "Line $it" }.joinToString(separator = "\n")
        showTallResults(direction, options = listOf(tall), state = listState)
        val towardStart = if (direction == LayoutDirection.Ltr) Key.DirectionLeft else Key.DirectionRight
        val towardEnd = if (direction == LayoutDirection.Ltr) Key.DirectionRight else Key.DirectionLeft
        val row = option(tall).requestFocus()

        composeRule.runOnIdle { assertTrue(!listState.hasPrevious && listState.hasNext) }
        row.performKeyInput { pressKey(towardStart) }
        field().assertIsFocused()
        composeRule.runOnIdle { assertTrue(!listState.hasPrevious) }

        // Request an item after the single result to show its final slice.
        composeRule.runOnIdle { listState.showItem(index = 1) }
        composeRule.runOnIdle { assertTrue(listState.hasPrevious && !listState.hasNext) }
        row.requestFocus().performKeyInput { pressKey(towardEnd) }
        composeRule.onNodeWithText("Cancel").assertIsFocused()
    }

    private fun assertSideArrowsLeaveATallResult(direction: LayoutDirection) {
        val tall = List(40) { "Line $it" }.joinToString(separator = "\n")
        val middle = RisoPagedListState(initialIndex = 1)
        showTallResults(direction, options = listOf("First result", tall, "Last result"), state = middle)
        val row = option(tall).requestFocus()
        repeat(4) { row.performKeyInput { pressKey(Key.DirectionDown) } }
        row.assertIsFocused()
        composeRule.runOnIdle { assertEquals(1 to 1, middle.position?.firstIndex to middle.position?.lastIndex) }
        val top = row.getUnclippedBoundsInRoot().top
        val towardStart = if (direction == LayoutDirection.Ltr) Key.DirectionLeft else Key.DirectionRight
        val towardEnd = if (direction == LayoutDirection.Ltr) Key.DirectionRight else Key.DirectionLeft

        row.performKeyInput { pressKey(towardStart) }
        field().assertIsFocused()
        assertEquals(top, row.getUnclippedBoundsInRoot().top)

        row.requestFocus().performKeyInput { pressKey(towardEnd) }
        composeRule.onNodeWithText("Cancel").assertIsFocused()
        assertEquals(top, row.getUnclippedBoundsInRoot().top)
    }

    private fun showTallResults(direction: LayoutDirection, options: List<String>, state: RisoPagedListState) {
        composeRule.setContent {
            val applicationInfo = LocalContext.current.applicationInfo
            applicationInfo.flags = applicationInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        title = "Choose city",
                        modifier = Modifier.size(width = 320.dp, height = 256.dp),
                        paging = RisoPaging(keys = false),
                        dismiss = RisoPickerAction("Cancel", {}),
                        primaryPane = {
                            input = LocalInputModeManager.current
                            RisoSearchPicker(
                                state = rememberTextFieldState(),
                                options = options,
                                selected = null,
                                onSelectionChange = {},
                                label = "City",
                                listState = state,
                                keys = false,
                            ) { it }
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
    }

    private fun assertSideArrowsLeaveMiddlePage(direction: LayoutDirection) {
        val middle = RisoPagedListState(initialIndex = 4)
        composeRule.setContent {
            val applicationInfo = LocalContext.current.applicationInfo
            applicationInfo.flags = applicationInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        title = "Choose city",
                        modifier = Modifier.size(width = 320.dp, height = 256.dp),
                        paging = RisoPaging(keys = false),
                        dismiss = RisoPickerAction("Cancel", {}),
                        primaryPane = {
                            input = LocalInputModeManager.current
                            RisoSearchPicker(
                                state = rememberTextFieldState(),
                                options = cities,
                                selected = null,
                                onSelectionChange = {},
                                label = "City",
                                listState = middle,
                                keys = false,
                            ) { it }
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(middle.hasPrevious && middle.hasNext) }
        val page = shown()
        val towardStart = if (direction == LayoutDirection.Ltr) Key.DirectionLeft else Key.DirectionRight
        val towardEnd = if (direction == LayoutDirection.Ltr) Key.DirectionRight else Key.DirectionLeft

        option(page.first()).requestFocus().performKeyInput { pressKey(towardStart) }
        field().assertIsFocused()
        assertEquals(page, shown())

        option(page.last()).requestFocus().performKeyInput { pressKey(towardEnd) }
        composeRule.onNodeWithText("Cancel").assertIsFocused()
        assertEquals(page, shown())
    }

    @Test
    fun arrowsPressedBeforeThePageIsLaidOutOnlyTurnOnePage() {
        lateinit var view: View
        composeRule.setContent {
            input = LocalInputModeManager.current
            view = LocalView.current
            RisoTheme {
                RisoSearchPicker(
                    state = rememberTextFieldState(),
                    options = cities,
                    selected = null,
                    onSelectionChange = {},
                    label = "City",
                    modifier = Modifier.size(width = 320.dp, height = 150.dp),
                    listState = listState,
                    keys = false,
                ) { it }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val firstPage = shown()
        option(firstPage.last()).requestFocus()

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnUiThread {
                repeat(2) {
                    val down = AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_DOWN)
                    assertTrue(view.dispatchKeyEvent(down))
                    view.dispatchKeyEvent(AndroidKeyEvent.changeAction(down, AndroidKeyEvent.ACTION_UP))
                }
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        val next = option(cities[firstPage.size])
        next.assertIsDisplayed().assertIsFocused()
        next.performKeyInput { pressKey(Key.DirectionUp) }
        option(firstPage.last()).assertIsFocused()
    }

    @Test
    fun theSearchButtonKeepsTheQueryAndTheMatches() {
        setPicker()

        field().performTextInput("ber")
        field().performImeAction()
        field().performKeyInput { pressKey(Key.Enter) }

        assertEquals(listOf("Berlin", "Bern"), shown())
        composeRule.runOnIdle { assertEquals(null, city) }
    }

    // The picker has no dialog of its own. Escape and Back go on to whatever holds it, and undo is the query's, so
    // the matches follow it.
    @Test
    fun escapeAndBackGoOnAndUndoBringsBackTheQueryWithItsMatches() {
        val query = TextFieldState()
        val parentKeys = mutableListOf<Int>()
        composeRule.setContent {
            Box(
                modifier = Modifier.onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) parentKeys += event.nativeKeyEvent.keyCode
                    false
                },
            ) { CallerFiltered(query = query) }
        }

        field().performTextInput("be")
        field().performKeyInput {
            pressKey(Key.Escape)
            pressKey(Key.Back)
        }
        composeRule.runOnIdle {
            assertEquals(listOf(AndroidKeyEvent.KEYCODE_ESCAPE, AndroidKeyEvent.KEYCODE_BACK), parentKeys)
            assertEquals("be", query.text.toString())
        }
        assertEquals(listOf("Berlin", "Bern"), shown())

        composeRule.onNodeWithContentDescription("Clear search").performClick()
        composeRule.runOnIdle {
            assertEquals("", query.text.toString())
            query.undoState.undo()
        }
        composeRule.runOnIdle { assertEquals("be", query.text.toString()) }
        assertEquals(listOf("Berlin", "Bern"), shown())
    }

    @Test
    fun aScreenThatComesBackKeepsItsQueryAndItsPage() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var restored: RisoPagedListState
        restoration.setContent {
            val query = rememberTextFieldState()
            val list = rememberRisoPagedListState()
            restored = list
            RisoTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 320.dp)) {
                    RisoSearchPicker(
                        state = query,
                        options = cities.filter { it.contains(other = query.text, ignoreCase = true) },
                        selected = city,
                        onSelectionChange = { city = it },
                        label = "City",
                        listState = list,
                    ) { it }
                }
            }
        }
        field().performTextInput("a")
        composeRule.onNodeWithContentDescription("Next page").performClick()
        val page = composeRule.runOnIdle { checkNotNull(restored.position).firstIndex }
        assertTrue(page > 0)

        restoration.emulateSavedInstanceStateRestore()

        composeRule.runOnIdle { assertEquals(page, restored.position?.firstIndex) }
        assertEquals("a", field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun aDisabledPickerTakesNoTextAndNoClicks() {
        enabled = false
        setPicker()

        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)).assertIsNotEnabled()
        option("Athens").assertIsNotEnabled().performClick()

        composeRule.runOnIdle { assertEquals(null, city) }
    }

    @Test
    fun theFieldStandsAboveTheListAndTheListFillsTheRest() {
        setPicker()

        val field = field().getUnclippedBoundsInRoot()
        val first = option("Amsterdam").getUnclippedBoundsInRoot()
        val next = composeRule.onNodeWithContentDescription("Next page").getUnclippedBoundsInRoot()
        assertTrue("$first is below $field", first.top >= field.bottom)
        assertEquals(0.dp, first.left)
        assertEquals(320.dp, first.right)
        assertEquals(320.dp, next.bottom)
    }

    @Test
    @Config(qualifiers = "de")
    fun theEmptyMessageIsInTheDevicesLanguage() {
        setPicker()

        field().performTextInput("xyz")

        composeRule.onNodeWithText("Keine Treffer").assertIsDisplayed()
    }
}
