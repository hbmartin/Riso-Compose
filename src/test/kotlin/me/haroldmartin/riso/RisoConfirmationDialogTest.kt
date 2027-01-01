package me.haroldmartin.riso

import android.app.Dialog
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(AndroidJUnit4::class)
class RisoConfirmationDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    // C01: Cancel with dismiss button, Back, and outside tap; pressing Enter immediately on open never confirms.
    @Test
    fun cancelsWithoutConfirmingOnDismissBackOutsideTapAndImmediateEnter() {
        var dismissCount = 0
        var confirmCount = 0
        var isOpen by mutableStateOf(false)
        lateinit var inputMode: InputModeManager

        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                RisoButton(onClick = { isOpen = true }, modifier = Modifier.testTag("launch")) { Text("Open") }
                if (isOpen) {
                    RisoConfirmationDialog(
                        title = "Remove this article?",
                        message = "Removing this article clears its saved copy from this device.",
                        confirm = RisoPickerAction(label = "Remove", onClick = { confirmCount++ }),
                        dismissLabel = "Keep article",
                        onDismissRequest = { dismissCount++ },
                        modifier = Modifier.testTag("confirm-dialog"),
                    )
                }
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("launch").requestFocus().assertIsFocused()
        composeRule.runOnIdle { isOpen = true }
        composeRule.waitForIdle()
        assertEquals(0, confirmCount)
        assertEquals(0, dismissCount)

        // Title appears once as heading and dialog pane title.
        composeRule.onAllNodesWithText("Remove this article?").assertCountEquals(1)
        composeRule.onNode(
            hasText("Remove this article?") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        ).assertIsDisplayed()
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Remove this article?"),
        ).assertExists()

        // In keyboard mode, initial focus starts on dismiss, never confirm.
        val dismiss = composeRule.onNodeWithText("Keep article")
        val confirm = composeRule.onNodeWithText("Remove")
        dismiss.assertIsFocused()
        confirm.assertIsNotFocused()

        // Immediate Enter triggers dismissal, never confirmation, and component does not self-hide.
        dismiss.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, dismissCount)
        assertEquals(0, confirmCount)
        composeRule.onNodeWithText("Remove this article?").assertIsDisplayed()

        // Dismiss button click triggers only onDismissRequest once.
        dismiss.performClick()
        assertEquals(2, dismissCount)
        assertEquals(0, confirmCount)

        // Touch mode does not steal focus onto confirm.
        composeRule.runOnIdle {
            isOpen = false
            inputMode.requestInputMode(InputMode.Touch)
        }
        composeRule.runOnIdle { isOpen = true }
        confirm.assertIsNotFocused()
        assertEquals(0, confirmCount)
    }

    @Test
    fun backAndOutsideTapRequestDismissalOnceEachAndNeverConfirm() {
        var dismissCount = 0
        var confirmCount = 0
        lateinit var dialogWindow: Window

        composeRule.setContent {
            RisoTheme {
                RisoDialog(onDismissRequest = { dismissCount++ }) {
                    dialogWindow = (LocalView.current.parent as DialogWindowProvider).window
                    ConfirmationDialogContent(
                        title = "Delete draft?",
                        message = "This cannot be undone.",
                        confirm = RisoPickerAction(label = "Delete", onClick = { confirmCount++ }),
                        dismissLabel = "Keep draft",
                        onDismissRequest = { dismissCount++ },
                    )
                }
            }
        }

        composeRule.runOnIdle {
            // Inside tap neither dismisses nor confirms.
            dialogWindow.tap(dialogWindow.decorView.width / 2f, dialogWindow.decorView.height / 2f)
            assertEquals(0, dismissCount)
            assertEquals(0, confirmCount)

            // Outside tap requests dismissal once.
            dialogWindow.tap(2f, 2f)
            assertEquals(1, dismissCount)
            assertEquals(0, confirmCount)

            // Back button requests dismissal once.
            @Suppress("DEPRECATION")
            (dialogWindow.callback as Dialog).onBackPressed()
            assertEquals(2, dismissCount)
            assertEquals(0, confirmCount)
        }
    }

    // C02: Confirm reports intended ID once when enabled, disabled/removed target cannot mutate, and recreation replays nothing.
    @Test
    fun confirmsOnceWhenEnabledGuardsDisabledAndTargetChangesAndNeverReplaysOnRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        val removedIds = mutableListOf<String>()
        var dismissCount = 0
        var isConfirmEnabled by mutableStateOf(true)
        var targetId by mutableStateOf<String?>(null)
        lateinit var inputMode: InputModeManager

        restorationTester.setContent {
            inputMode = LocalInputModeManager.current
            var savedStep by rememberSaveable { mutableStateOf("ready") }
            RisoTheme {
                val activeTarget = targetId
                if (activeTarget != null) {
                    RisoConfirmationDialog(
                        title = "Remove $activeTarget?",
                        message = "Confirm removal for $activeTarget ($savedStep).",
                        confirm = RisoPickerAction(
                            label = "Remove",
                            onClick = {
                                removedIds += activeTarget
                                savedStep = "confirmed"
                            },
                            enabled = isConfirmEnabled,
                        ),
                        dismissLabel = "Keep",
                        onDismissRequest = { dismissCount++ },
                    )
                }
            }
        }

        // Open in keyboard mode so keyboard focus starts on dismiss, then move focus to confirm.
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        composeRule.runOnIdle { targetId = "art-1" }

        // Enabled activation reports intended ID once and never calls dismiss.
        composeRule.onNodeWithText("Remove").requestFocus().assertIsFocused()
        composeRule.onNodeWithText("Remove").performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf("art-1"), removedIds)
        assertEquals(0, dismissCount)

        // Disable focused confirm -> focus shifts safely back to dismiss and clicks are ignored.
        composeRule.runOnIdle { isConfirmEnabled = false }
        composeRule.onNodeWithText("Remove").assertIsNotEnabled()
        composeRule.onNodeWithText("Keep").assertIsFocused()
        composeRule.onNodeWithText("Remove").performClick()
        assertEquals(listOf("art-1"), removedIds)

        // Recreation (rotation) never replays confirm or dismiss.
        restorationTester.emulateSavedInstanceStateRestore()
        assertEquals(listOf("art-1"), removedIds)
        assertEquals(0, dismissCount)

        // Switching target updates callback target; removing target externally dismisses without mutating.
        composeRule.runOnIdle {
            targetId = "art-2"
            isConfirmEnabled = true
        }
        composeRule.onNodeWithText("Remove art-2?").assertIsDisplayed()
        composeRule.onNodeWithText("Remove").performClick()
        assertEquals(listOf("art-1", "art-2"), removedIds)

        composeRule.runOnIdle { targetId = null }
        composeRule.onNodeWithText("Remove art-2?").assertDoesNotExist()
        assertEquals(listOf("art-1", "art-2"), removedIds)
        assertEquals(0, dismissCount)
    }

    // C03: Short copy wraps tightly; long title, multi-page message, and long labels on a short window stay reachable
    // and dismissing returns focus to the launcher.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h720dp")
    fun shortCopyWrapsTightlyWithoutWastingBlankPanelSpace() {
        composeRule.setContent {
            RisoTheme {
                RisoConfirmationDialog(
                    title = "Remove note?",
                    message = "You can undo this from the bottom bar.",
                    confirm = RisoPickerAction(label = "Remove", onClick = {}),
                    dismissLabel = "Keep",
                    onDismissRequest = {},
                    modifier = Modifier.testTag("short-confirm"),
                )
            }
        }
        val bounds = composeRule.onNodeWithTag("short-confirm").getBoundsInRoot()
        val height = bounds.bottom - bounds.top
        assertTrue("short dialog height ($height) should wrap tightly instead of filling 720dp", height < 300.dp)
        composeRule.onNodeWithText("Keep").assertIsDisplayed()
        composeRule.onNodeWithText("Remove").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp")
    fun longTitleMessageAndStackedButtonsStayReachableOnShortWindowAndReturnFocusToLauncher() {
        var isOpen by mutableStateOf(false)
        var confirmed = 0
        lateinit var inputMode: InputModeManager
        val longMessage = buildString {
            repeat(18) { index ->
                append("Paragraph ${index + 1}: removing this archive clears offline chapters and notes. ")
            }
            append("FINAL_CONSEQUENCE_SENTENCE.")
        }

        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                Column {
                    RisoButton(onClick = { isOpen = true }, modifier = Modifier.testTag("launcher")) {
                        Text("Remove archive")
                    }
                    if (isOpen) {
                        RisoConfirmationDialog(
                            title = "Permanently remove this entire offline technical reading archive?",
                            message = longMessage,
                            confirm = RisoPickerAction(
                                label = "Permanently remove archive",
                                onClick = {
                                    confirmed++
                                    isOpen = false
                                },
                            ),
                            dismissLabel = "Keep archive on device",
                            onDismissRequest = { isOpen = false },
                            modifier = Modifier.width(200.dp).height(160.dp),
                        )
                    }
                }
            }
        }

        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("launcher").requestFocus().assertIsFocused()
        composeRule.onNodeWithTag("launcher").performClick()

        val dismiss = composeRule.onNode(hasText("Keep archive on device") and hasAnyAncestor(isDialog()))
        val confirm = composeRule.onNode(hasText("Permanently remove archive") and hasAnyAncestor(isDialog()))

        // Message end and both stacked actions are reachable.
        composeRule.onNode(hasText("FINAL_CONSEQUENCE_SENTENCE.", substring = true)).performScrollTo().assertIsDisplayed()
        dismiss.performScrollTo().assertIsDisplayed()
        confirm.performScrollTo().assertIsDisplayed()

        // Stacked buttons keep cancel-then-confirm order and full touch targets.
        val dismissBounds = dismiss.getUnclippedBoundsInRoot()
        val confirmBounds = confirm.getUnclippedBoundsInRoot()
        assertTrue(
            "expected confirm ($confirmBounds) stacked below dismiss ($dismissBounds)",
            confirmBounds.top >= dismissBounds.bottom,
        )
        assertTrue(dismissBounds.bottom - dismissBounds.top >= 48.dp)
        assertTrue(confirmBounds.bottom - confirmBounds.top >= 48.dp)

        // Closing returns focus to the launcher when it still exists.
        dismiss.performClick()
        composeRule.onNodeWithText("Permanently remove archive").assertDoesNotExist()
        assertEquals(0, confirmed)
        composeRule.onNodeWithTag("launcher").assertIsFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun rtlAndLargeFontKeepCancelThenConfirmOrderAndTouchTargets() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            val applicationInfo = LocalContext.current.applicationInfo
            applicationInfo.flags = applicationInfo.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale),
            ) {
                RisoTheme {
                    RisoConfirmationDialog(
                        title = "حذف المقالة؟",
                        message = "سيتم حذف هذه المقالة من قائمة القراءة ويمكنك التراجع فورًا.",
                        confirm = RisoPickerAction(label = "حذف", onClick = {}),
                        dismissLabel = "إبقاء",
                        onDismissRequest = {},
                    )
                }
            }
        }

        val dismissBounds = composeRule.onNodeWithText("إبقاء").assertIsDisplayed().getUnclippedBoundsInRoot()
        val confirmBounds = composeRule.onNodeWithText("حذف").assertIsDisplayed().getUnclippedBoundsInRoot()
        // In RTL, cancel (start) sits to the right of confirm (end).
        assertTrue("expected RTL dismiss ($dismissBounds) right of confirm ($confirmBounds)", dismissBounds.left >= confirmBounds.right)

        composeRule.runOnIdle { fontScale = 2f }
        composeRule.onNodeWithText("إبقاء").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("حذف").performScrollTo().assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun overflowingMessageShowsWhereFocusIsAndStaysInLineWithTheTitle() {
        lateinit var inputMode: InputModeManager
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                Box(modifier = Modifier.size(300.dp).background(Color.White).testTag("dialog")) {
                    ConfirmationDialogContent(
                        title = "Remove archive?",
                        message = "This clears offline chapters and notes. ".repeat(40),
                        confirm = RisoPickerAction(label = "Remove", onClick = {}),
                        dismissLabel = "Keep",
                        onDismissRequest = {},
                    )
                }
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val text = composeRule.onNodeWithText("This clears", substring = true).getUnclippedBoundsInRoot()
        assertEquals(composeRule.onNodeWithText("Remove archive?").getUnclippedBoundsInRoot().left, text.left)

        val message = composeRule.onNode(
            hasAnyChild(hasText("This clears", substring = true)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused),
        )
        message.assertIsNotFocused()
        assertEquals("before focus", Color.White, pixel(x = text.left - 2.dp, y = text.top + 24.dp))
        message.requestFocus().assertIsFocused()
        assertEquals("the ring", Color.Black, pixel(x = text.left - 2.dp, y = text.top + 24.dp))
        assertEquals("text after focus", text, composeRule.onNodeWithText("This clears", substring = true).getUnclippedBoundsInRoot())
    }

    // A dialog has nothing around it to pass a swipe to, and no page buttons to reach the rest with.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun anOverflowingDialogTurnsItsPageForASwipeWhenTheThemePassesSwipesOn() {
        composeRule.setContent {
            RisoTheme(paging = RisoPaging(swipeMode = RisoPageSwipeMode.PassThrough)) {
                RisoConfirmationDialog(
                    title = "Remove archive?",
                    message = "This clears offline chapters and notes. ".repeat(60),
                    confirm = RisoPickerAction(label = "Remove", onClick = {}),
                    dismissLabel = "Keep",
                    onDismissRequest = {},
                )
            }
        }
        val message = composeRule.onNodeWithText("This clears", substring = true)
        val top = message.getUnclippedBoundsInRoot().top

        message.performTouchInput { swipeUp(startY = visibleSize.height * 0.8f, endY = visibleSize.height * 0.2f) }
        composeRule.waitForIdle()

        assertTrue(message.getUnclippedBoundsInRoot().top < top)
    }

    @Test
    fun arrowKeysReadAnOverflowingMessageAtLargeTextWithPagingOff() {
        checkKeyboardScrolling(460.dp)
    }

    @Test
    fun arrowKeysReadTheWholeDialogInAShortWindowWithPagingOff() {
        checkKeyboardScrolling(120.dp)
    }

    private fun checkKeyboardScrolling(height: Dp) {
        lateinit var input: InputModeManager
        val copy = (1..18).joinToString("\n") { "Line $it" }
        var clicks = 0
        composeRule.setContent {
            input = LocalInputModeManager.current
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                RisoTheme(paging = RisoPaging(keys = false)) {
                    Box(Modifier.size(300.dp, height)) {
                        ConfirmationDialogContent(
                            title = "Remove?",
                            message = copy,
                            confirm = RisoPickerAction("Yes", { clicks++ }),
                            dismissLabel = "No",
                            onDismissRequest = { clicks++ },
                            isWindowBehaviorEnabled = false,
                        )
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val message = composeRule.onNode(
            hasAnyChild(hasText(copy)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused),
        )
        message.requestFocus().assertIsFocused()
        val axis = SemanticsProperties.VerticalScrollAxisRange
        val range = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(axis), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[axis] }.single { it.maxValue() > 0 }
        assertTrue(range.value() < range.maxValue())
        while (range.value() < range.maxValue()) {
            val before = range.value()
            message.performKeyInput { pressKey(Key.DirectionDown) }
            composeRule.waitForIdle()
            assertTrue("Arrow down should advance toward the final line", range.value() > before)
        }
        assertEquals(range.maxValue(), range.value(), 0.1f)
        message.assertIsFocused().performKeyInput { pressKey(Key.Tab) }
        composeRule.onNodeWithText("No").assertIsFocused().performKeyInput { pressKey(Key.Tab) }
        composeRule.onNodeWithText("Yes").assertIsFocused()
        assertEquals(0, clicks)
    }

    // The dialog's own paging decides what its keys do, whatever the theme's paging is. The keys go to the dialog's
    // window with nothing in it focused, as a hardware button's do after a tap.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun aDialogsOwnPagingLeavesThePageAndVolumeKeysAlone() {
        val window = showLongConfirmation(
            theme = RisoPaging(volumeKeys = true),
            dialog = RisoPaging(keys = false, volumeKeys = true),
        )
        val scroll = messageScroll()

        assertFalse(window.press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFalse(window.press(KeyEvent.KEYCODE_VOLUME_DOWN))

        assertEquals(0f, scroll.value())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun aDialogsOwnPagingTurnsItsPagesWhenTheThemeHasTheKeysOff() {
        val window = showLongConfirmation(theme = RisoPaging(keys = false), dialog = RisoPaging(volumeKeys = true))
        val scroll = messageScroll()

        assertTrue(window.press(KeyEvent.KEYCODE_PAGE_DOWN))
        val firstTurn = scroll.value()
        assertTrue(firstTurn > 0f)
        assertTrue(window.press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue(scroll.value() > firstTurn)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun aDialogsOwnPagingLeavesTheVolumeKeysAloneUnlessItAsksForThem() {
        val window = showLongConfirmation(theme = RisoPaging(volumeKeys = true), dialog = RisoPaging())
        val scroll = messageScroll()

        assertFalse(window.press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(0f, scroll.value())
        assertTrue(window.press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertTrue(scroll.value() > 0f)
    }

    // With the keys off, Page Down moves nothing, and the arrow keys are how a keyboard reads the message.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w400dp-h640dp")
    fun aDialogsOwnPagingLetsTheArrowKeysReadItsMessage() {
        lateinit var inputMode: InputModeManager
        var isOpen by mutableStateOf(false)
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                RisoButton(onClick = { isOpen = true }, modifier = Modifier.testTag("launch")) { Text("Open") }
                if (isOpen) LongConfirmation(paging = RisoPaging(keys = false))
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("launch").requestFocus().assertIsFocused()
        composeRule.runOnIdle { isOpen = true }
        val message = composeRule.onNode(
            hasAnyChild(hasText("This clears", substring = true)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused),
        )
        message.requestFocus().assertIsFocused()
        val scroll = messageScroll()

        message.performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()
        assertEquals(0f, scroll.value())

        message.performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.waitForIdle()
        assertTrue(scroll.value() > 0f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w280dp-h144dp")
    fun aDialogsOwnOverlapControlsTheWholeDialogPageStep() {
        val overlap = 12.dp
        val window = showShortConfirmation(theme = RisoPaging(overlap = 32.dp), dialog = RisoPaging(overlap = overlap))
        val node = overflowingScroll().fetchSemanticsNode()
        val scroll = node.config[SemanticsProperties.VerticalScrollAxisRange]
        val expectedStep = node.size.height - with(composeRule.density) { overlap.roundToPx() }
        val title = composeRule.onNodeWithText("Remove this entire offline archive?")
        val initialTitleTop = title.fetchSemanticsNode().positionInRoot.y
        assertTrue("there is room for an unclamped page turn", scroll.maxValue() > node.size.height)

        assertTrue(window.press(KeyEvent.KEYCODE_PAGE_DOWN))

        assertEquals(expectedStep.toFloat(), scroll.value())
        assertEquals(initialTitleTop - expectedStep, title.fetchSemanticsNode().positionInRoot.y, 0.5f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w280dp-h144dp")
    fun aDialogsOwnSwipeModeMovesTheWholeDialogBeforeRelease() {
        showShortConfirmation(
            theme = RisoPaging(swipeMode = RisoPageSwipeMode.OnRelease),
            dialog = RisoPaging(swipeMode = RisoPageSwipeMode.FollowFinger),
        )
        val viewport = overflowingScroll()
        val scroll = viewport.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

        viewport.performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(x = 0f, y = -visibleSize.height * 0.12f)) }
        }
        try {
            composeRule.runOnIdle { assertTrue("the dialog follows the finger mid-swipe", scroll.value() > 0f) }
        } finally {
            viewport.performTouchInput { up() }
        }
    }

    // The title and stacked actions need more than this window can give them and a message viewport.
    private fun showShortConfirmation(theme: RisoPaging, dialog: RisoPaging): Window {
        composeRule.setContent {
            RisoTheme(paging = theme) {
                RisoConfirmationDialog(
                    title = "Remove this entire offline archive?",
                    message = "This clears offline chapters and notes. ".repeat(12),
                    confirm = RisoPickerAction(label = "Remove offline chapters", onClick = {}),
                    dismissLabel = "Keep the offline archive",
                    onDismissRequest = {},
                    paging = dialog,
                )
            }
        }
        composeRule.waitForIdle()
        return checkNotNull(ShadowDialog.getLatestDialog().window)
    }

    private fun showLongConfirmation(theme: RisoPaging, dialog: RisoPaging): Window {
        composeRule.setContent { RisoTheme(paging = theme) { LongConfirmation(paging = dialog) } }
        composeRule.waitForIdle()
        return checkNotNull(ShadowDialog.getLatestDialog().window)
    }

    @Composable
    private fun LongConfirmation(paging: RisoPaging) {
        RisoConfirmationDialog(
            title = "Remove archive?",
            message = "This clears offline chapters and notes. ".repeat(60),
            confirm = RisoPickerAction(label = "Remove", onClick = {}),
            dismissLabel = "Keep",
            onDismissRequest = {},
            paging = paging,
        )
    }

    // Only the message overflows in the tall fixture. In the short one, the dialog scrolls around the full message.
    private fun overflowingScroll(): SemanticsNodeInteraction = composeRule.onNode(
        SemanticsMatcher("an overflowing vertical scroll") {
            (it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f) > 0f
        },
        useUnmergedTree = true,
    )

    private fun messageScroll(): ScrollAxisRange =
        overflowingScroll().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

    private fun Window.press(keyCode: Int): Boolean {
        val isHandled = composeRule.runOnUiThread {
            val isPressHandled = sendKey(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            assertEquals(
                "the release goes where the press went",
                isPressHandled,
                sendKey(KeyEvent(KeyEvent.ACTION_UP, keyCode)),
            )
            isPressHandled
        }
        composeRule.waitForIdle()
        return isHandled
    }

    @Test
    fun messageExtendByDoesNotOverflowConstraintsAtMaximumWidth() {
        composeRule.setContent {
            RisoTheme {
                val maxDp = with(LocalDensity.current) { MAX_CONSTRAINTS_DIMENSION.toDp() }
                Column(modifier = Modifier.width(maxDp).height(IntrinsicSize.Max)) {
                    ConfirmationDialogContent(
                        title = "Remove archive?",
                        message = "This clears offline chapters and notes.",
                        confirm = RisoPickerAction(label = "Remove", onClick = {}),
                        dismissLabel = "Keep",
                        onDismissRequest = {},
                        isWindowBehaviorEnabled = false,
                    )
                }
            }
        }
        composeRule.onNodeWithText("Remove archive?").assertExists()
    }

    private fun pixel(x: Dp, y: Dp): Color {
        val pixels = composeRule.onNodeWithTag("dialog").captureToImage().toPixelMap()
        return with(composeRule.density) { pixels[x.roundToPx(), y.roundToPx()] }
    }

    private fun Window.tap(x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val event = MotionEvent.obtain(time, time, action, x, y, 0)
            callback.dispatchTouchEvent(event)
            event.recycle()
        }
    }
}
