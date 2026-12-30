package me.haroldmartin.riso

import android.app.Dialog
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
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
class RisoPickerDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compactStackedPickerPreservesBothTouchTargets() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Options",
                    primaryPane = { Box(Modifier.fillMaxSize().testTag("first")) },
                    secondaryPane = { Box(Modifier.fillMaxSize().testTag("second")) },
                    modifier = Modifier.size(260.dp, 140.dp),
                    layoutMode = RisoLayoutMode.Stacked,
                    confirm = RisoPickerAction("Apply", {}),
                )
            }
        }
        listOf("first", "second").forEach { composeRule.onNodeWithTag(it).assertHeightIsAtLeast(48.dp) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun nestedPickerStartsWithBackVisibleAfterScrollingToMore() {
        var nested by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = if (nested) "More sizes" else "Paper size",
                    primaryPane = { Text(if (nested) "More options" else "Options") },
                    modifier = Modifier.size(260.dp, 160.dp),
                    minimumPaneHeight = 144.dp,
                    confirm = RisoPickerAction("Apply", {}),
                    dismiss = RisoPickerAction("Cancel", {}),
                    auxiliary = if (nested) null else RisoPickerAction("More", { nested = true }),
                    onBack = if (nested) { { nested = false } } else null,
                )
            }
        }
        composeRule.onNodeWithText("More").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("More").assertIsDisplayed()
        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun veryNarrowPickerStillHasAVisibleTitle() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Settings",
                    primaryPane = { Text("Pane") },
                    modifier = Modifier.size(88.dp, 340.dp),
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun unequalStackedPanesEachKeepTheirMinimumAndLeaveActionsReachable() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Options",
                    primaryPane = { Box(Modifier.fillMaxSize().testTag("first")) },
                    secondaryPane = { Box(Modifier.fillMaxSize().testTag("second")) },
                    modifier = Modifier.size(260.dp, 220.dp),
                    layoutMode = RisoLayoutMode.Stacked,
                    minimumPaneHeight = 144.dp,
                    primaryPaneFraction = 0.25f,
                    confirm = RisoPickerAction("Apply", {}),
                )
            }
        }
        composeRule.onNodeWithTag("first").assertHeightIsEqualTo(144.dp)
        composeRule.onNodeWithTag("second").assertHeightIsEqualTo(432.dp)
        composeRule.onNodeWithText("Apply").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anUnrepresentableSplitKeepsBothTouchTargets() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Options",
                    primaryPane = { Box(Modifier.fillMaxSize().testTag("first")) },
                    secondaryPane = { Box(Modifier.fillMaxSize().testTag("second")) },
                    modifier = Modifier.size(260.dp, 140.dp),
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPaneFraction = Float.MIN_VALUE,
                )
            }
        }
        listOf("first", "second").forEach { composeRule.onNodeWithTag(it).assertHeightIsAtLeast(48.dp) }
    }

    @Test
    fun intrinsicHeightIncludesBothStackedPanesAndANarrowHeader() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Page",
                    onBack = {},
                    primaryPane = { Box(Modifier.fillMaxSize().testTag("first")) },
                    secondaryPane = { Box(Modifier.fillMaxSize().testTag("second")) },
                    modifier = Modifier.width(88.dp).height(IntrinsicSize.Min),
                    layoutMode = RisoLayoutMode.Stacked,
                )
            }
        }
        composeRule.onNodeWithTag("first").assertHeightIsEqualTo(48.dp)
        composeRule.onNodeWithTag("second").assertHeightIsEqualTo(48.dp)
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
    }

    @Test
    fun autoStackingAlsoReservesBothPanesMinimumHeight() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(stackedPaneBreakpoint = 80.dp, stackedPaneMinimumWidth = 100.dp)) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Options",
                    primaryPane = { Box(Modifier.fillMaxSize().testTag("first")) },
                    secondaryPane = { Box(Modifier.fillMaxSize().testTag("second")) },
                    modifier = Modifier.size(160.dp, 320.dp),
                    minimumPaneHeight = 160.dp,
                )
            }
        }
        composeRule.onNodeWithTag("first").assertHeightIsAtLeast(160.dp)
        composeRule.onNodeWithTag("second").assertHeightIsAtLeast(160.dp)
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
                    title = "Choose item",
                    primaryPane = {},
                    modifier = Modifier.width(width).height(160.dp),
                    confirm = RisoPickerAction(confirm, {}),
                    dismiss = RisoPickerAction(dismiss, {}),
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
                    title = "Choose item",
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
                    confirm = RisoPickerAction("Apply selection", { applied = choice.value }),
                    dismiss = RisoPickerAction("Cancel selection", {}),
                )
            }
        }

        composeRule.onNodeWithTag("pane").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Option B").performScrollTo().performClick()
        composeRule.onNodeWithText("Apply selection").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals("B", applied) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tallButtonLabelIsNotClipped() {
        val label = "Apply\nthe\nselected\nitem"
        showCompactPicker(height = 100.dp, label = label)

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
        var clicks = 0
        showCompactPicker(height = 72.dp, label = "Done") { clicks++ }
        val done = composeRule.onNodeWithText("Done")
            .performScrollTo().assertIsDisplayed().assertHeightIsEqualTo(48.dp)
        repeat(TOUCH_TARGET_DP) { row ->
            done.performTouchInput { click(Offset(x = centerX, y = (row + 0.5f).dp.toPx())) }
        }
        composeRule.runOnIdle { assertEquals("taps that reached the button", TOUCH_TARGET_DP, clicks) }
    }

    private fun showCompactPicker(height: Dp, label: String, clicked: () -> Unit = {}) {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose item",
                    primaryPane = {},
                    modifier = Modifier.size(200.dp, height),
                    confirm = RisoPickerAction(label, clicked),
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
                        title = "Choose item",
                        primaryPane = {},
                        modifier = pickerModifier.testTag("picker"),
                        confirm = RisoPickerAction("Done", {}),
                        dismiss = RisoPickerAction("Cancel", {}),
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
                    title = "Choose item",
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

    @Test
    fun backGoesToOnBackWhileAnOutsideTapStillDismisses() {
        val hasBack = mutableStateOf(true)
        var backs = 0
        var dismissals = 0
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = { dismissals++ },
                    title = "Time zone",
                    primaryPane = { window = (LocalView.current.parent as DialogWindowProvider).window },
                    onBack = if (hasBack.value) {
                        { backs++ }
                    } else {
                        null
                    },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.runOnIdle {
            assertEquals("the button", 1, backs)
            (window.callback as Dialog).onBackPressed()
            assertEquals("the system's Back", 2, backs)
            window.pressEscape()
            assertEquals("Escape", 3, backs)
            assertEquals(0, dismissals)
            window.tap(x = OUTSIDE_TAP, y = OUTSIDE_TAP)
            assertEquals("outside tap", 1, dismissals)
            hasBack.value = false
        }
        // Without it the button goes, and Back and Escape dismiss again.
        composeRule.onNodeWithContentDescription("Back").assertDoesNotExist()
        composeRule.runOnIdle {
            (window.callback as Dialog).onBackPressed()
            window.pressEscape()
            assertEquals(3, backs)
            assertEquals(3, dismissals)
        }
    }

    @Test
    fun escapeStaysWithContentThatHandlesIt() {
        var backs = 0
        var dismissals = 0
        val handled = mutableListOf<KeyEventType>()
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = { dismissals++ },
                    title = "Time zone",
                    primaryPane = {
                        window = (LocalView.current.parent as DialogWindowProvider).window
                        Box(
                            Modifier
                                .testTag("menu")
                                .size(48.dp)
                                .onKeyEvent { event ->
                                    val isEscape = event.key == Key.Escape
                                    if (isEscape) handled += event.type
                                    isEscape
                                }.focusable(),
                        )
                    },
                    onBack = { backs++ },
                )
            }
        }
        composeRule.onNodeWithTag("menu").requestFocus()

        composeRule.runOnIdle {
            window.pressEscape()
            assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), handled)
            assertEquals(0, backs)
            assertEquals(0, dismissals)
        }
    }

    // Content that takes only the press must not have the release go back: the press never began in the dialog.
    @Test
    fun escapeReleaseAloneDoesNotGoBack() {
        var backs = 0
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Time zone",
                    primaryPane = { window = (LocalView.current.parent as DialogWindowProvider).window },
                    onBack = { backs++ },
                )
            }
        }

        composeRule.runOnIdle {
            window.sendEscape(action = KeyEvent.ACTION_UP)
            assertEquals(0, backs)
            window.pressEscape()
            assertEquals(1, backs)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun backButtonComesBeforeTheTitleAndThePanesStartBelowBoth() {
        showPickerWithBack(direction = LayoutDirection.Ltr)
        val back = composeRule.onNodeWithContentDescription("Back").getBoundsInRoot()
        val title = composeRule.onNodeWithText("Time zone").getBoundsInRoot()

        assertEquals(composeRule.onNodeWithTag("picker").getBoundsInRoot().left + 16.dp, back.left)
        assertEquals(back.right + 8.dp, title.left)
        // The button is the taller of the two, so the title is centered on it and the panes start below it.
        assertEquals((back.top + back.bottom).value, (title.top + title.bottom).value, PIXEL * 2)
        assertEquals(back.bottom + 16.dp, composeRule.onNodeWithTag("pane").getBoundsInRoot().top)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun backButtonStartsFromTheRightInRightToLeft() {
        showPickerWithBack(direction = LayoutDirection.Rtl)
        val back = composeRule.onNodeWithContentDescription("Back").getBoundsInRoot()
        val title = composeRule.onNodeWithText("Time zone").getBoundsInRoot()

        assertEquals(composeRule.onNodeWithTag("picker").getBoundsInRoot().right - 16.dp, back.right)
        assertEquals(back.left - 8.dp, title.right)
    }

    private fun showPickerWithBack(direction: LayoutDirection) {
        composeRule.setContent {
            // As in showActionsPicker: a dialog only turns right to left in an app that declares RTL support.
            val applicationInfo = LocalContext.current.applicationInfo
            applicationInfo.flags = applicationInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        title = "Time zone",
                        primaryPane = { Text("Pane", modifier = Modifier.fillMaxSize().testTag("pane")) },
                        modifier = Modifier.testTag("picker"),
                        onBack = {},
                    )
                }
            }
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
                    title = "Choose item",
                    primaryPane = {},
                    confirm = RisoPickerAction("Done", {}),
                    dismiss = RisoPickerAction(
                        label = "Discard every change made in this dialog and return to the previous screen",
                        onClick = {},
                    ),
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
    fun footerUsesCurrentActionsAndLeavesDismissalToTheCaller() {
        val dismiss = mutableStateOf<RisoPickerAction?>(null)
        val confirm = mutableStateOf<RisoPickerAction?>(null)
        val calls = mutableListOf<String>()
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = { calls.add("window") },
                    title = "Calendar",
                    primaryPane = { Text("Choices") },
                    dismiss = dismiss.value,
                    confirm = confirm.value,
                )
            }
        }
        composeRule.onNodeWithText("Choices").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()
        composeRule.onNodeWithText("Done").assertDoesNotExist()
        composeRule.runOnIdle { dismiss.value = RisoPickerAction("Cancel", { calls.add("dismiss") }) }
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { confirm.value = RisoPickerAction("Done", { calls.add("disabled") }, false) }
        composeRule.onNodeWithText("Done").assertIsNotEnabled().performTouchInput { click() }
        composeRule.runOnIdle {
            dismiss.value = null
            confirm.value = RisoPickerAction("Apply", { calls.add("new") })
        }
        composeRule.onNodeWithText("Done").assertDoesNotExist()
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.onNodeWithText("Choices").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(listOf("dismiss", "new"), calls) }
    }

    @Test
    fun paneReceivesFiniteBoundsWithoutIntrinsicQueries() {
        val policy = NoIntrinsicSize()
        val composed = mutableSetOf<Int>()
        var confirmed = false
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Items",
                    primaryPane = {
                        Layout(
                            measurePolicy = policy,
                            content = {
                                BoxWithConstraints {
                                    check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                                    LazyColumn(Modifier.testTag("items")) {
                                        items(500) { index ->
                                            SideEffect { composed.add(index) }
                                            Text("Item $index", Modifier.height(48.dp))
                                        }
                                    }
                                }
                            },
                        )
                    },
                    modifier = Modifier.size(200.dp, 240.dp),
                    confirm = RisoPickerAction("Done", { confirmed = true }),
                )
            }
        }
        composeRule.runOnIdle { assertFalse(499 in composed) }
        composeRule.onNodeWithTag("items").performScrollToIndex(499)
        composeRule.onNodeWithText("Item 499").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertTrue(confirmed)
            assertEquals(0, policy.queries)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun autoUsesTheHeightLeftAfterTheFooter() {
        val confirm = mutableStateOf<RisoPickerAction?>(null)
        composeRule.setContent {
            val layout = RisoLayoutTokens(twoPaneBreakpoint = 150.dp, twoPaneMinimumHeight = 130.dp)
            RisoTheme(layout = layout) {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Pick",
                    primaryPane = { Text("Main") },
                    secondaryPane = { Text("More") },
                    modifier = Modifier.size(200.dp, 240.dp),
                    confirm = confirm.value,
                )
            }
        }
        composeRule.onNodeWithText("More").assertIsDisplayed()
        composeRule.runOnIdle { confirm.value = RisoPickerAction("Done", {}) }
        composeRule.onNodeWithText("More").assertDoesNotExist()
        composeRule.onNodeWithText("Main").assertIsDisplayed()
    }

    @Test
    fun visibleHiddenAndRemovedPanesKeepDistinctState() {
        val mode = mutableStateOf(RisoLayoutMode.TwoPane)
        val present = mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose",
                    primaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoLink("P" + clicks.intValue, onClick = { clicks.intValue++ })
                    },
                    layoutMode = mode.value,
                    secondaryPane = if (present.value) {
                        {
                            val clicks = rememberSaveable { mutableIntStateOf(0) }
                            RisoLink("S" + clicks.intValue, onClick = { clicks.intValue++ })
                        }
                    } else {
                        null
                    },
                )
            }
        }
        composeRule.onNodeWithText("P0").performClick()
        composeRule.onNodeWithText("S0").performClick()
        composeRule.runOnIdle { mode.value = RisoLayoutMode.SinglePane }
        composeRule.onNodeWithText("P1").assertIsDisplayed()
        composeRule.onNodeWithText("S1").assertDoesNotExist()
        composeRule.runOnIdle { mode.value = RisoLayoutMode.TwoPane }
        composeRule.onNodeWithText("P1").assertIsDisplayed()
        composeRule.onNodeWithText("S1").assertIsDisplayed()
        composeRule.runOnIdle { present.value = false }
        composeRule.onNodeWithText("S1").assertDoesNotExist()
        composeRule.runOnIdle { present.value = true }
        composeRule.onNodeWithText("S0").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun localizedLabelsCanGrowAndScrollAtLargeFontScale() {
        val title = "Sélectionner les calendriers à afficher"
        val label = "Appliquer la sélection"
        var applied = false
        composeRule.setContent {
            RisoTheme {
                val large = Density(LocalDensity.current.density, fontScale = 1.6f)
                CompositionLocalProvider(LocalDensity provides large) {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        title = title,
                        primaryPane = { Text("Travail") },
                        modifier = Modifier.size(200.dp, 160.dp),
                        dismiss = RisoPickerAction("Annuler la sélection", {}),
                        confirm = RisoPickerAction(label, { applied = true }),
                    )
                }
            }
        }
        listOf(title, "Annuler la sélection", label).forEach { text ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            assertFalse(layouts.single().didOverflowHeight)
            assertTrue(layouts.single().lineCount > 1)
        }
        composeRule.onNodeWithText("Travail").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue(applied) }
    }

    @Test
    fun keyboardSelectsAndCommits() {
        lateinit var input: InputModeManager
        var committed = false
        composeRule.setContent {
            RisoTheme {
                val selected = remember { mutableStateOf(false) }
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose",
                    primaryPane = {
                        input = LocalInputModeManager.current
                        RisoCheckboxRow(selected.value, { selected.value = it }) { Text("Work") }
                    },
                    confirm = RisoPickerAction("Done", { committed = selected.value }),
                )
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithText("Work").requestFocus().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Tab)
            pressKey(Key.Enter)
        }
        composeRule.runOnIdle { assertTrue(committed) }
    }

    // Intrinsic height accounts for side-by-side actions and the minimum pane height without probing the pane slot.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerDialogIntrinsicHeightKeepsSideBySideActionsWithoutProbingPane() {
        val policy = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose item",
                    primaryPane = {
                        Layout(measurePolicy = policy, content = {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("pane")) {
                                check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                            }
                        })
                    },
                    modifier = Modifier.width(260.dp).height(IntrinsicSize.Min).testTag("picker"),
                    dismiss = RisoPickerAction("Cancel", {}),
                    confirm = RisoPickerAction("Done", {}),
                )
            }
        }

        val cancel = composeRule.onNodeWithText("Cancel").assertIsDisplayed().getBoundsInRoot()
        val done = composeRule.onNodeWithText("Done").assertIsDisplayed().getBoundsInRoot()
        assertEquals("side-by-side tops", cancel.top.value, done.top.value, PIXEL)
        composeRule.onNodeWithTag("pane").assertHeightIsEqualTo(RisoThemeDefaults.layout.minimumTouchTarget)
        assertEquals("pane must not receive intrinsic queries", 0, policy.queries)
    }

    // When the dialog width forces two actions to stack, intrinsic height includes both rows without probing the pane.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerDialogIntrinsicHeightStacksActionsWhenNarrowWithoutProbingPane() {
        val policy = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose item",
                    primaryPane = {
                        Layout(measurePolicy = policy, content = {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("pane")) {
                                check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                            }
                        })
                    },
                    modifier = Modifier.width(120.dp).height(IntrinsicSize.Max).testTag("picker"),
                    dismiss = RisoPickerAction("Cancel", {}),
                    confirm = RisoPickerAction("Done", {}),
                )
            }
        }

        val cancel = composeRule.onNodeWithText("Cancel").assertIsDisplayed().getBoundsInRoot()
        val done = composeRule.onNodeWithText("Done").assertIsDisplayed().getBoundsInRoot()
        assertTrue("confirm below dismiss", done.top >= cancel.bottom)
        composeRule.onNodeWithTag("pane").assertHeightIsEqualTo(RisoThemeDefaults.layout.minimumTouchTarget)
        assertEquals("pane must not receive intrinsic queries", 0, policy.queries)
    }

    // Width intrinsic queries size the dialog from its title and actions without crashing Constraints or probing panes.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerDialogIntrinsicWidthsFitHeaderAndActionsWithoutProbingPane() {
        val intrinsic = mutableStateOf(IntrinsicSize.Max)
        val policy = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose item",
                    primaryPane = {
                        Layout(measurePolicy = policy, content = {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                            }
                        })
                    },
                    modifier = Modifier.width(intrinsic.value).testTag("picker"),
                    dismiss = RisoPickerAction("Cancel", {}),
                    confirm = RisoPickerAction("Done", {}),
                )
            }
        }

        val maxWidth = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.width
        val maxCancel = composeRule.onNodeWithText("Cancel").assertIsDisplayed().getBoundsInRoot()
        val maxDone = composeRule.onNodeWithText("Done").assertIsDisplayed().getBoundsInRoot()
        assertEquals("max width keeps actions on one line", maxCancel.top.value, maxDone.top.value, PIXEL)

        composeRule.runOnIdle { intrinsic.value = IntrinsicSize.Min }
        composeRule.waitForIdle()
        val minWidth = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.width
        assertTrue("min intrinsic width ($minWidth) should be narrower than max ($maxWidth)", minWidth < maxWidth)
        composeRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed()
        assertEquals("pane must not receive intrinsic queries", 0, policy.queries)
    }

    // At unbounded width, intrinsic height keeps actions side-by-side without probing the pane.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerDialogIntrinsicHeightAtUnboundedWidthKeepsActionsSideBySide() {
        val intrinsic = mutableStateOf(IntrinsicSize.Min)
        val policy = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Choose item",
                    primaryPane = {
                        Layout(measurePolicy = policy, content = {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("pane")) {
                                check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                            }
                        })
                    },
                    modifier = Modifier
                        .wrapContentWidth(unbounded = true)
                        .height(intrinsic.value)
                        .testTag("picker"),
                    dismiss = RisoPickerAction("Cancel", {}),
                    confirm = RisoPickerAction("Done", {}),
                )
            }
        }

        listOf(IntrinsicSize.Min, IntrinsicSize.Max).forEach { size ->
            composeRule.runOnIdle { intrinsic.value = size }
            composeRule.waitForIdle()
            val cancel = composeRule.onNodeWithText("Cancel").getBoundsInRoot()
            val done = composeRule.onNodeWithText("Done").getBoundsInRoot()
            assertEquals("side-by-side at unbounded width ($size)", cancel.top.value, done.top.value, PIXEL)
        }
        assertEquals("pane must not receive intrinsic queries", 0, policy.queries)
    }

    // Zero actions and extreme title/action sizes stay monotonic, bounded, and leave room for padding.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerDialogIntrinsicsHandleZeroActionsHugeLabelsAndPadding() {
        val hugeLine = "Longword ".repeat(2_000)
        val hugeAction = "Action ".repeat(1_000)
        val policy = NoIntrinsicSize()
        val mode = mutableStateOf("zeroMin")
        composeRule.setContent {
            RisoTheme {
                val pickerModifier = when (mode.value) {
                    "zeroMin" -> Modifier.width(IntrinsicSize.Min)
                    "zeroMax" -> Modifier.width(IntrinsicSize.Max)
                    "hugeWidthMin" -> Modifier.width(IntrinsicSize.Min).padding(8.dp)
                    "hugeWidthMax" -> Modifier.width(IntrinsicSize.Max).padding(8.dp)
                    "hugeHeight" -> Modifier.width(200.dp).height(IntrinsicSize.Min).padding(8.dp)
                    else -> Modifier.width(IntrinsicSize.Max).height(IntrinsicSize.Max).padding(8.dp)
                }
                val isZero = mode.value.startsWith("zero")
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = if (isZero) "Choose" else hugeLine,
                    primaryPane = {
                        Layout(measurePolicy = policy, content = {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                            }
                        })
                    },
                    modifier = pickerModifier.testTag("picker"),
                    dismiss = if (isZero) null else RisoPickerAction(hugeAction, {}),
                    confirm = if (isZero) null else RisoPickerAction(hugeAction, {}),
                )
            }
        }

        val zeroMin = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.width
        composeRule.runOnIdle { mode.value = "zeroMax" }
        composeRule.waitForIdle()
        val zeroMax = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.width
        assertTrue("zero-action min ($zeroMin) <= max ($zeroMax)", zeroMin <= zeroMax)

        composeRule.runOnIdle { mode.value = "hugeWidthMin" }
        composeRule.waitForIdle()
        val hugeMin = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.width
        composeRule.runOnIdle { mode.value = "hugeWidthMax" }
        composeRule.waitForIdle()
        val hugeMax = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.width
        assertTrue("huge min ($hugeMin) <= max ($hugeMax)", hugeMin <= hugeMax)

        composeRule.runOnIdle { mode.value = "hugeHeight" }
        composeRule.waitForIdle()
        assertTrue(composeRule.onNodeWithTag("picker").fetchSemanticsNode().size.height > 0)

        composeRule.runOnIdle { mode.value = "dualAxis" }
        composeRule.waitForIdle()
        val dualSize = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size
        assertTrue("dual-axis picker size must be positive", dualSize.width > 0 && dualSize.height > 0)
        assertEquals("pane must not receive intrinsic queries", 0, policy.queries)
    }

    // Height-first dual-axis IntrinsicSize passes a bounded height through pagedVerticalScroll; intrinsicLimits keeps
    // the width in the cross-axis tier instead of letting verticalScroll erase height to Infinity.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerDialogHeightFirstDualAxisIntrinsicSizeRespectsCrossAxisHeight() {
        val tallAndWideTitle = "W".repeat(8_000) + "\n" + List(400) { line -> "Line $line" }.joinToString("\n")
        val policy = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = tallAndWideTitle,
                    primaryPane = {
                        Layout(measurePolicy = policy, content = {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                check(constraints.hasBoundedWidth && constraints.hasBoundedHeight)
                            }
                        })
                    },
                    modifier = Modifier
                        .wrapContentSize(unbounded = true)
                        .height(IntrinsicSize.Max)
                        .width(IntrinsicSize.Max)
                        .testTag("picker"),
                    dismiss = RisoPickerAction("Cancel", {}),
                    confirm = RisoPickerAction("Done", {}),
                )
            }
        }

        val size = composeRule.onNodeWithTag("picker").fetchSemanticsNode().size
        assertTrue("title height (${size.height}) must exceed 13-bit tier", size.height > 8_190)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS, size.width)
        assertEquals("pane must not receive intrinsic queries", 0, policy.queries)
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

    // Sends a whole press of Escape through the dialog, as the platform delivers it from a keyboard.
    private fun Window.pressEscape() {
        sendEscape(action = KeyEvent.ACTION_DOWN)
        sendEscape(action = KeyEvent.ACTION_UP)
    }

    private fun Window.sendEscape(action: Int) {
        val time = SystemClock.uptimeMillis()
        callback.dispatchKeyEvent(KeyEvent(time, time, action, KeyEvent.KEYCODE_ESCAPE, 0))
    }

    private companion object {
        // In the window's corner, inside the margin the dialog leaves around itself.
        const val OUTSIDE_TAP = 2f

        // Tolerance, in dp, for comparing edges that are rounded to whole pixels.
        const val PIXEL = 1f

        const val TOUCH_TARGET_DP = 48
    }
}
