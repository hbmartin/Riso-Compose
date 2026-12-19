package me.haroldmartin.riso

import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Window
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoTemplatesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hiddenPaneRestoresSaveableStateWhenShownAgain() {
        val layoutMode = mutableStateOf(RisoLayoutMode.TwoPane)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = layoutMode.value,
                        primaryPane = { Text("Primary") },
                        secondaryPane = {
                            val clicks = rememberSaveable { mutableIntStateOf(0) }
                            RisoButton(onClick = { clicks.intValue++ }) { Text("Secondary ${clicks.intValue}") }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Secondary 0").performClick()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.SinglePane }
        composeRule.onNodeWithText("Secondary 1").assertDoesNotExist()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.TwoPane }

        composeRule.onNodeWithText("Secondary 1").assertIsDisplayed()
    }

    @Test
    fun removedSecondaryPaneForgetsItsSavedState() {
        val hasSecondary = mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = RisoLayoutMode.TwoPane,
                        primaryPane = { Text("Primary") },
                        secondaryPane = if (hasSecondary.value) {
                            {
                                val clicks = rememberSaveable { mutableIntStateOf(0) }
                                RisoButton(onClick = { clicks.intValue++ }) { Text("Secondary ${clicks.intValue}") }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Secondary 0").performClick()
        composeRule.onNodeWithText("Secondary 1").assertIsDisplayed()
        composeRule.runOnIdle { hasSecondary.value = false }
        composeRule.onNodeWithText("Secondary 1").assertDoesNotExist()
        composeRule.runOnIdle { hasSecondary.value = true }

        composeRule.onNodeWithText("Secondary 0").assertIsDisplayed()
    }

    @Test
    fun visiblePaneKeepsRememberedStateWhenLayoutChanges() {
        val layoutMode = mutableStateOf(RisoLayoutMode.TwoPane)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = layoutMode.value,
                        activePane = RisoPane.Secondary,
                        primaryPane = { Text("Primary") },
                        secondaryPane = {
                            val clicks = remember { mutableIntStateOf(0) }
                            RisoButton(onClick = { clicks.intValue++ }) { Text("Secondary ${clicks.intValue}") }
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Secondary 0").performClick()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.SinglePane }

        composeRule.onNodeWithText("Secondary 1").assertIsDisplayed()
        composeRule.onNodeWithText("Primary").assertDoesNotExist()
    }

    @Test
    fun singlePaneHonorsMaxWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 120.dp)) {
                Box(modifier = Modifier.size(300.dp, 400.dp)) {
                    RisoAdaptivePaneLayout(
                        primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(10.dp).testTag("pane")) },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pane").assertWidthIsEqualTo(120.dp)
    }

    @Test
    fun scaffoldHonorsMaxWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                Box(modifier = Modifier.size(600.dp, 400.dp)) {
                    RisoScaffold(
                        primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(10.dp).testTag("pane")) },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pane").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun pickerDialogCapsItsWidth() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.testTag("picker"),
                )
            }
        }

        composeRule.onNodeWithTag("picker").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun pickerDialogLeavesAnOutsideMargin() {
        var windowWidth = 0.dp
        composeRule.setContent {
            windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.testTag("picker"),
                )
            }
        }

        val pickerWidth = composeRule.onNodeWithTag("picker").getBoundsInRoot().let { it.right - it.left }
        assertTrue(
            "$pickerWidth fills the window",
            pickerWidth <= windowWidth * RisoThemeDefaults.layout.dialogWidthFraction + 1.dp,
        )
    }

    @Test
    fun pickerDialogCapsACallerFillMaxSize() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.fillMaxSize().testTag("picker"),
                )
            }
        }

        composeRule.onNodeWithTag("picker").assertWidthIsEqualTo(200.dp)
    }

    @Test
    fun pickerDialogTakesASmallerSizeFromTheCaller() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(dialogMaxWidth = 200.dp)) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.width(120.dp).height(160.dp).testTag("picker"),
                )
            }
        }

        composeRule.onNodeWithTag("picker")
            .assertWidthIsEqualTo(120.dp)
            .assertHeightIsEqualTo(160.dp)
    }

    // Text measurement needs native graphics, since whether the actions wrap depends on their real widths.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun compactPickerKeepsBothActionsReachable() {
        assertCompactPickerActionsReachable(width = 120.dp, dismiss = "Cancel", confirm = "Done")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun compactPickerKeepsLongActionsReachable() {
        assertCompactPickerActionsReachable(width = 200.dp, dismiss = "Cancel selection", confirm = "Apply selection")
    }

    private fun assertCompactPickerActionsReachable(width: Dp, dismiss: String, confirm: String) {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.width(width).height(160.dp),
                    confirmButton = { RisoButton(onClick = {}) { Text(confirm) } },
                    dismissButton = { RisoButton(onClick = {}) { Text(dismiss) } },
                )
            }
        }

        listOf(dismiss, confirm).forEach { action ->
            composeRule.onNodeWithText(action).performScrollTo().assertIsDisplayed()
        }
    }

    // The actions must not crowd out the pane: the user has to be able to choose before applying.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun compactPickerKeepsItsPaneUsable() {
        var applied: String? = null
        composeRule.setContent {
            RisoTheme {
                val choice = remember { mutableStateOf("A") }
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("pane")
                                .verticalScroll(rememberScrollState()),
                        ) {
                            listOf("A", "B").forEach { option ->
                                RisoRadioRow(selected = choice.value == option, onClick = { choice.value = option }) {
                                    Text("Option $option")
                                }
                            }
                        }
                    },
                    modifier = Modifier.width(200.dp).height(160.dp),
                    confirmButton = { RisoButton(onClick = { applied = choice.value }) { Text("Apply selection") } },
                    dismissButton = { RisoButton(onClick = {}) { Text("Cancel selection") } },
                )
            }
        }

        composeRule.onNodeWithTag("pane").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Option B").performScrollTo().performClick()
        composeRule.onNodeWithText("Apply selection").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals("B", applied) }
    }

    // A scroll container can't measure with an unbounded height, so an action slot must never get one.
    @Test
    fun scrollInsideAnActionWorksInADefaultSizePicker() {
        assertScrollingActionShows(pickerModifier = Modifier)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun scrollInsideAnActionWorksInACompactPicker() {
        assertScrollingActionShows(pickerModifier = Modifier.width(200.dp).height(160.dp))
    }

    private fun assertScrollingActionShows(pickerModifier: Modifier) {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = pickerModifier,
                    confirmButton = {
                        Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            RisoButton(onClick = {}) { Text("Done") }
                        }
                    },
                    dismissButton = { RisoButton(onClick = {}) { Text("Cancel selection") } },
                )
            }
        }

        // performScrollTo only scrolls the closest scroll container, so scroll the dialog to the action's own.
        composeRule.onNodeWithText("Done").onParent().performScrollTo()
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    // An action that fills the height it's given gets at most the dialog's, so it can't push the other action out.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun heightFillingActionLeavesTheOtherReachable() {
        var confirmed = false
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.width(200.dp).height(280.dp),
                    confirmButton = { RisoButton(onClick = { confirmed = true }) { Text("Done") } },
                    dismissButton = {
                        RisoButton(
                            onClick = {},
                            modifier = Modifier.fillMaxWidth().fillMaxHeight().testTag("dismiss"),
                        ) {
                            Text("Cancel")
                        }
                    },
                )
            }
        }

        val dismissHeight = with(composeRule.density) {
            composeRule.onNodeWithTag("dismiss").fetchSemanticsNode().size.height.toDp()
        }
        // The height that shows: the dialog's 280dp. The padding scrolls with the content, so it doesn't count.
        assertTrue("dismiss action is $dismissHeight tall", dismissHeight <= 280.dp)
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("confirm action wasn't clicked", confirmed) }
    }

    // An action taller than the dialog keeps its full height, and the dialog scrolls to the rest of it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tallActionScrollsInsteadOfClipping() {
        var confirmed = false
        showCompactPicker(height = 160.dp) {
            Column {
                Text("One\nTwo\nThree\nFour\nFive\nSix")
                RisoButton(onClick = { confirmed = true }, modifier = Modifier.testTag("done")) { Text("Done") }
            }
        }

        composeRule.onNodeWithTag("done").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("confirm action wasn't clicked", confirmed) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tallButtonLabelIsNotClipped() {
        val label = "Apply\nthe\nselected\nitem"
        showCompactPicker(height = 100.dp) { RisoButton(onClick = {}) { Text(label) } }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("the label has no text layout", getLayout(layouts))
            }
        assertFalse("the label overflows its button", layouts.single().didOverflowHeight)
    }

    // The dialog's padding scrolls with its content, so even a 72dp dialog can show a whole 48dp button. A tap at the
    // button's center on every dp of its height has to reach it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionKeepsItsTouchTargetInAShortPicker() {
        assertWholeTouchTargetInAShortPicker { button -> button() }
    }

    // BoxWithConstraints can't report its height in advance, so it gets the whole height that shows, not the height
    // inside the padding, and the button in it keeps its touch target.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun boxWithConstraintsActionKeepsItsTouchTargetInAShortPicker() {
        assertWholeTouchTargetInAShortPicker { button ->
            BoxWithConstraints {
                val buttonWidth = maxWidth
                Box(modifier = Modifier.widthIn(max = buttonWidth)) { button() }
            }
        }
    }

    // A lazy list is its button's nearest scroll, so the test scrolls the dialog to the list.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun lazyListActionKeepsItsTouchTargetInAShortPicker() {
        assertWholeTouchTargetInAShortPicker(scrollTarget = "list") { button ->
            LazyColumn(modifier = Modifier.testTag("list")) { item { button() } }
        }
    }

    private fun assertWholeTouchTargetInAShortPicker(
        scrollTarget: String = "done",
        action: @Composable (button: @Composable () -> Unit) -> Unit,
    ) {
        var clicks = 0
        showCompactPicker(height = 72.dp) {
            action { RisoButton(onClick = { clicks++ }, modifier = Modifier.testTag("done")) { Text("Done") } }
        }

        composeRule.onNodeWithTag(scrollTarget).performScrollTo()
        val done = composeRule.onNodeWithTag("done").assertIsDisplayed().assertHeightIsEqualTo(48.dp)
        repeat(TOUCH_TARGET_DP) { row ->
            done.performTouchInput { click(Offset(x = centerX, y = (row + 0.5f).dp.toPx())) }
        }
        composeRule.runOnIdle { assertEquals("taps that reached the button", TOUCH_TARGET_DP, clicks) }
    }

    // Constraints can't hold a height of 288,000px alongside the dialog's width, so the action gets the visible height.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionTooTallForConstraintsStillOpens() {
        assertOtherActionReachable {
            Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Layout(content = {}) { _, _ -> layout(width = 48, height = 288_000) {} }
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionReportingAnInfiniteHeightStillOpens() {
        assertOtherActionReachable {
            Layout(
                content = { Box(modifier = Modifier.verticalScroll(rememberScrollState())) { Text("Scrolling") } },
                measurePolicy = ReportedIntrinsicHeight(height = Constraints.Infinity),
            )
        }
    }

    // An action that reports an infinite height, or one too tall for Constraints, gets the tallest height they can
    // hold, so its rows and its button take their real height and the button can be scrolled to.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionReportingAnInfiniteHeightKeepsItsButton() {
        assertButtonBelowRowsReachable(reportedHeight = Constraints.Infinity)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionReportingAHeightTooTallForConstraintsKeepsItsButton() {
        assertButtonBelowRowsReachable(reportedHeight = 288_000)
    }

    // An action that reports an infinite maximum height but fills a short one gets the visible height, not the tallest
    // height Constraints can hold, so it can't push the other action out of reach.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun heightFillingActionReportingAnInfiniteHeightLeavesTheOtherReachable() {
        var dismissed = false
        showCompactPicker(
            height = 160.dp,
            dismissButton = { RisoButton(onClick = { dismissed = true }) { Text("Cancel") } },
        ) {
            Layout(
                content = {
                    RisoButton(onClick = {}, modifier = Modifier.fillMaxHeight().testTag("confirm")) { Text("Done") }
                },
                measurePolicy = ReportedIntrinsicHeight(height = Constraints.Infinity),
            )
        }

        val confirmHeight = with(composeRule.density) {
            composeRule.onNodeWithTag("confirm").fetchSemanticsNode().size.height.toDp()
        }
        assertTrue("confirm action is $confirmHeight tall", confirmHeight <= 160.dp)
        composeRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("dismiss action wasn't clicked", dismissed) }
    }

    // Padding taller than the dialog leaves no height inside it, but the height that shows is still the dialog's.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionGetsTheDialogHeightWhenPaddingFillsIt() {
        var actionHeight = Dp.Unspecified
        showCompactPicker(height = 72.dp, spacing = RisoSpacing(medium = 40.dp)) {
            BoxWithConstraints {
                val height = maxHeight
                SideEffect { actionHeight = height }
                RisoButton(onClick = {}) { Text("Done") }
            }
        }

        composeRule.runOnIdle { assertEquals(72f, actionHeight.value, PIXEL) }
    }

    // An action that reports an infinite height and can't report its minimum height either, since BoxWithConstraints
    // throws when asked, gets four screens of the visible height, enough for its eight rows and button.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionReportingAnInfiniteHeightAroundBoxWithConstraintsKeepsItsButton() {
        assertButtonBelowRowsReachable(reportedHeight = Constraints.Infinity, inBoxWithConstraints = true)
    }

    // An action that reports no finite height gets a few screens of the visible height, so a button that fills it stays
    // within them, and the other action stays reachable.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun heightFillingActionWithNoFiniteHeightStaysWithinAFewScreens() {
        var dismissed = false
        showCompactPicker(
            height = 160.dp,
            dismissButton = { RisoButton(onClick = { dismissed = true }) { Text("Cancel") } },
        ) {
            Layout(
                content = {
                    BoxWithConstraints {
                        val buttonWidth = maxWidth
                        RisoButton(
                            onClick = {},
                            modifier = Modifier.widthIn(max = buttonWidth).fillMaxHeight().testTag("confirm"),
                        ) {
                            Text("Done")
                        }
                    }
                },
                measurePolicy = ReportedIntrinsicHeight(height = Constraints.Infinity),
            )
        }

        val confirmHeight = with(composeRule.density) {
            composeRule.onNodeWithTag("confirm").fetchSemanticsNode().size.height.toDp()
        }
        assertTrue("confirm action is $confirmHeight tall", confirmHeight <= 160.dp * UNKNOWN_HEIGHT_SCREENS)
        composeRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("dismiss action wasn't clicked", dismissed) }
    }

    // A lazy list behind a layout that reports no finite height composes only the rows a few screens hold.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun lazyListWithNoFiniteHeightComposesAFewScreensOfRows() {
        val composed = mutableSetOf<Int>()
        showCompactPicker(height = 160.dp) {
            Layout(
                content = {
                    LazyColumn {
                        items(count = LAZY_ROW_COUNT) { row ->
                            SideEffect { composed += row }
                            Text("Row $row", modifier = Modifier.height(48.dp))
                        }
                    }
                },
                measurePolicy = ReportedIntrinsicHeight(height = Constraints.Infinity),
            )
        }

        // Four screens of 160dp hold about 14 rows of 48dp, and the list may compose a few more ahead.
        composeRule.runOnIdle { assertTrue("composed ${composed.size} rows", composed.size <= MAXIMUM_COMPOSED_ROWS) }
    }

    private fun assertButtonBelowRowsReachable(reportedHeight: Int, inBoxWithConstraints: Boolean = false) {
        var confirmed = false
        val rowsAndButton: @Composable () -> Unit = {
            Column {
                repeat(FILLING_ROW_COUNT) { row -> Text("Row $row", modifier = Modifier.height(48.dp)) }
                RisoButton(onClick = { confirmed = true }, modifier = Modifier.testTag("confirm")) { Text("Confirm") }
            }
        }
        showCompactPicker(height = 160.dp) {
            Layout(
                content = {
                    if (inBoxWithConstraints) {
                        BoxWithConstraints {
                            val rowsWidth = maxWidth
                            Box(modifier = Modifier.widthIn(max = rowsWidth)) { rowsAndButton() }
                        }
                    } else {
                        rowsAndButton()
                    }
                },
                measurePolicy = ReportedIntrinsicHeight(height = reportedHeight),
            )
        }

        composeRule.onNodeWithTag("confirm")
            .performScrollTo()
            .assertHeightIsEqualTo(48.dp)
            .assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertTrue("confirm action wasn't clicked", confirmed) }
    }

    private fun assertOtherActionReachable(confirmButton: @Composable () -> Unit) {
        var dismissed = false
        showCompactPicker(
            height = 160.dp,
            dismissButton = { RisoButton(onClick = { dismissed = true }) { Text("Cancel") } },
            confirmButton = confirmButton,
        )

        composeRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("dismiss action wasn't clicked", dismissed) }
    }

    // A scroll inside an action is as tall as its content, so the dialog scrolls it instead, and the next action
    // follows it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun scrollingActionTallerThanTheDialogScrollsWithIt() {
        val rows = ScrollState(initial = 0)
        var confirmed = false
        showCompactPicker(
            height = 160.dp,
            dismissButton = {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rows).testTag("rows")) {
                    repeat(ROW_COUNT) { row -> Text("Row $row", modifier = Modifier.height(48.dp)) }
                }
            },
        ) {
            RisoButton(onClick = { confirmed = true }) { Text("Done") }
        }

        composeRule.onNodeWithTag("rows").assertHeightIsEqualTo(48.dp * ROW_COUNT)
        composeRule.runOnIdle { assertEquals("the action's own scroll range", 0, rows.maxValue) }
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("confirm action wasn't clicked", confirmed) }
    }

    // A height-filling action with more content than the dialog shows all of it, and the dialog scrolls to the rest.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun heightFillingActionTallerThanTheDialogKeepsAllItsContent() {
        showCompactPicker(height = 160.dp) {
            Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().testTag("rows")) {
                repeat(FILLING_ROW_COUNT) { row -> Text("Row $row", modifier = Modifier.height(48.dp)) }
            }
        }

        composeRule.onNodeWithTag("rows").assertHeightIsEqualTo(48.dp * FILLING_ROW_COUNT)
        composeRule.onNodeWithText("Row ${FILLING_ROW_COUNT - 1}").performScrollTo().assertIsDisplayed()
    }

    // Lazy lists and BoxWithConstraints can't report their height in advance, so they get the dialog's visible height.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionThatCantReportItsHeightStillShows() {
        var confirmed = false
        showCompactPicker(
            height = 160.dp,
            dismissButton = { RisoButton(onClick = {}) { Text("Cancel") } },
        ) {
            BoxWithConstraints {
                val labelWidth = maxWidth
                RisoButton(onClick = { confirmed = true }) {
                    Text("Done", modifier = Modifier.widthIn(max = labelWidth))
                }
            }
        }

        composeRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue("confirm action wasn't clicked", confirmed) }
    }

    private fun showCompactPicker(
        height: Dp,
        spacing: RisoSpacing = RisoSpacing(),
        dismissButton: @Composable () -> Unit = {},
        confirmButton: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            RisoTheme(spacing = spacing) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    modifier = Modifier.width(200.dp).height(height),
                    confirmButton = confirmButton,
                    dismissButton = dismissButton,
                )
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionsShareALineAtTheEnd() {
        assertActionsShareALineAtTheEnd(LayoutDirection.Ltr)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun actionsShareALineAtTheEndRightToLeft() {
        assertActionsShareALineAtTheEnd(LayoutDirection.Rtl)
    }

    private fun assertActionsShareALineAtTheEnd(direction: LayoutDirection) {
        showActionsPicker(pickerModifier = Modifier, direction = direction)
        val content = pickerContentBounds()
        val cancel = composeRule.onNodeWithText("Cancel").getBoundsInRoot()
        val done = composeRule.onNodeWithText("Done").getBoundsInRoot()

        assertEquals("tops", cancel.top.value, done.top.value, PIXEL)
        if (direction == LayoutDirection.Ltr) {
            assertEquals("confirm at the end", content.right.value, done.right.value, PIXEL)
            assertTrue("dismiss before confirm", cancel.right < done.left)
        } else {
            assertEquals("confirm at the end", content.left.value, done.left.value, PIXEL)
            assertTrue("dismiss before confirm", done.right < cancel.left)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun confirmWrapsBelowDismissWhenTheyDontFitSideBySide() {
        showActionsPicker(pickerModifier = Modifier.width(120.dp).height(400.dp), direction = LayoutDirection.Ltr)
        val content = pickerContentBounds()
        val cancel = composeRule.onNodeWithText("Cancel").getBoundsInRoot()
        val done = composeRule.onNodeWithText("Done").getBoundsInRoot()

        assertTrue("confirm below dismiss", done.top >= cancel.bottom)
        assertEquals("dismiss at the end", content.right.value, cancel.right.value, PIXEL)
        assertEquals("confirm at the end", content.right.value, done.right.value, PIXEL)
    }

    private fun showActionsPicker(pickerModifier: Modifier, direction: LayoutDirection) {
        composeRule.setContent {
            // The dialog hands the layout direction to its own window's view, which only resolves a right-to-left
            // direction in an app that declares RTL support.
            val applicationInfo = LocalContext.current.applicationInfo
            applicationInfo.flags = applicationInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        title = { Text("Choose item") },
                        primaryPane = {},
                        modifier = pickerModifier.testTag("picker"),
                        confirmButton = { RisoButton(onClick = {}) { Text("Done") } },
                        dismissButton = { RisoButton(onClick = {}) { Text("Cancel") } },
                    )
                }
            }
        }
    }

    // The picker's bounds less its 16dp padding.
    private fun pickerContentBounds(): DpRect {
        val picker = composeRule.onNodeWithTag("picker").getBoundsInRoot()
        return DpRect(
            left = picker.left + 16.dp,
            top = picker.top + 16.dp,
            right = picker.right - 16.dp,
            bottom = picker.bottom - 16.dp,
        )
    }

    @Test
    fun pickerDialogDismissesOnAnOutsideTapEvenWhenTheCallerFillsMaxSize() {
        val fillsMaxSize = mutableStateOf(false)
        var dismissals = 0
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = { dismissals++ },
                    title = { Text("Choose item") },
                    primaryPane = { window = (LocalView.current.parent as DialogWindowProvider).window },
                    modifier = if (fillsMaxSize.value) Modifier.fillMaxSize() else Modifier,
                )
            }
        }

        composeRule.runOnIdle {
            window.tap(x = OUTSIDE_TAP, y = OUTSIDE_TAP)
            assertEquals("outside tap", 1, dismissals)
            window.tap(x = window.decorView.width / 2f, y = window.decorView.height / 2f)
            assertEquals("inside tap", 1, dismissals)
            fillsMaxSize.value = true
        }
        composeRule.runOnIdle {
            window.tap(x = OUTSIDE_TAP, y = OUTSIDE_TAP)
            assertEquals("outside tap with fillMaxSize", 2, dismissals)
        }
    }

    // Text measurement needs native graphics; legacy graphics measures every label a few pixels wide.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerActionsWrapInsteadOfSqueezingConfirm() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = {},
                    confirmButton = { RisoButton(onClick = {}) { Text("Done") } },
                    dismissButton = {
                        RisoButton(onClick = {}) {
                            Text("Discard every change made in this dialog and return to the previous screen")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Done").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        val getLayout = composeRule.onNodeWithText("Done", useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
        assertTrue("Confirm's label has no layout", getLayout?.invoke(layouts) == true)
        val doneLabel = layouts.single()
        assertEquals("Confirm's label wrapped", 1, doneLabel.lineCount)
        assertTrue(
            "Confirm's label was squeezed",
            doneLabel.size.width >= doneLabel.multiParagraph.intrinsics.maxIntrinsicWidth,
        )
    }

    @Test
    fun scaffoldLetsPanesScrollThemselves() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            items(count = 100) { index -> Text("Item $index") }
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Item 0").assertIsDisplayed()
    }

    @Test
    fun scaffoldActionNeverCoversPaneContent() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    floatingActionButton = {
                        RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("action")) { Text("Add") }
                    },
                    primaryPane = {
                        repeat(times = 30) { index -> Text("Row $index") }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            RisoButton(onClick = {}, modifier = Modifier.testTag("last")) { Text("Last") }
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag("last").performScrollTo().assertIsDisplayed()
        val last = composeRule.onNodeWithTag("last").getBoundsInRoot()
        val action = composeRule.onNodeWithTag("action").getBoundsInRoot()
        assertTrue("$last overlaps $action", last.bottom <= action.top)
    }

    @Test
    fun shortScaffoldKeepsTheActionAtFullSize() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 300.dp, height = 50.dp)) {
                    RisoScaffold(
                        floatingActionButton = {
                            RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("action")) {
                                Text("Add")
                            }
                        },
                        primaryPane = { Text("Pane") },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("action").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scaffoldGapsTheActionOnlyWhenItShows() {
        val action = mutableStateOf<(@Composable () -> Unit)?>(null)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    floatingActionButton = action.value,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("pane")) },
                )
            }
        }
        val withoutAction = composeRule.onNodeWithTag("pane").getBoundsInRoot()

        composeRule.runOnIdle { action.value = {} }
        assertEquals(withoutAction, composeRule.onNodeWithTag("pane").getBoundsInRoot())

        composeRule.runOnIdle {
            action.value = {
                RisoFloatingActionButton(onClick = {}, modifier = Modifier.testTag("action")) { Text("Add") }
            }
        }
        val pane = composeRule.onNodeWithTag("pane").getBoundsInRoot()
        val shown = composeRule.onNodeWithTag("action").getBoundsInRoot()
        assertEquals(RisoThemeDefaults.spacing.medium, shown.top - pane.bottom)
    }

    @Test
    fun surfacesProvideTheirContentColor() {
        val inverse = RisoColors(
            background = Color.Black,
            surface = Color.Black,
            content = Color.White,
            outline = Color.White,
        )
        var cardContent = Color.Unspecified
        var surfaceContent = Color.Unspecified
        var pickerContent = Color.Unspecified
        composeRule.setContent {
            RisoTheme(colors = inverse) {
                // A surrounding provider must not leak into the card, which draws its own background.
                CompositionLocalProvider(LocalContentColor provides Color.Red) {
                    RisoCard { cardContent = LocalContentColor.current }
                }
                RisoSurface(backgroundColor = Color.White, contentColor = Color.Black) {
                    surfaceContent = LocalContentColor.current
                }
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = {},
                    primaryPane = { pickerContent = LocalContentColor.current },
                )
            }
        }

        composeRule.runOnIdle {
            assertEquals(Color.White, cardContent)
            assertEquals(Color.Black, surfaceContent)
            assertEquals(Color.White, pickerContent)
        }
    }

    // Sends a whole tap through the dialog, as the platform delivers it, so the dialog's outside-tap handling runs.
    private fun Window.tap(x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val event = MotionEvent.obtain(time, time, action, x, y, 0)
            callback.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    private companion object {
        // In the window's corner, inside the margin the dialog leaves around itself.
        const val OUTSIDE_TAP = 2f

        // Tolerance, in dp, for comparing edges that are rounded to whole pixels.
        const val PIXEL = 1f

        const val TOUCH_TARGET_DP = 48
        const val ROW_COUNT = 20
        const val FILLING_ROW_COUNT = 8
        const val LAZY_ROW_COUNT = 500
        const val MAXIMUM_COMPOSED_ROWS = 20

        // As in RisoPickerDialog: how many visible heights an action that reports no finite height gets.
        const val UNKNOWN_HEIGHT_SCREENS = 4
    }

    // A layout that reports the given intrinsic height, and otherwise passes its constraints on.
    private class ReportedIntrinsicHeight(private val height: Int) : MeasurePolicy {
        override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
            val placeables = measurables.map { measurable -> measurable.measure(constraints) }
            return layout(
                width = placeables.maxOfOrNull { placeable -> placeable.width } ?: 0,
                height = placeables.maxOfOrNull { placeable -> placeable.height } ?: 0,
            ) {
                placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            }
        }

        override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
            height
    }
}
