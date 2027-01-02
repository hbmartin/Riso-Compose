package me.haroldmartin.riso

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Where a scaffold's focus is, which decides what keeps its room above the soft keyboard.
@RunWith(AndroidJUnit4::class)
class ScaffoldFocusTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun thePartWithTheFocusInsideItIsTheOneReported() {
        val focus = ScaffoldFocus()
        var focusManager: FocusManager? = null
        composeRule.setContent {
            focusManager = LocalFocusManager.current
            Column {
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.TopBar)) {
                    Box(modifier = Modifier.testTag("bar").size(48.dp).focusable())
                }
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.PrimaryPane)) {
                    Box(modifier = Modifier.testTag("pane").size(48.dp).focusable())
                }
            }
        }
        composeRule.runOnIdle { assertNull(focus.area) }

        composeRule.onNodeWithTag("bar").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.TopBar, focus.area) }

        composeRule.onNodeWithTag("pane").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.PrimaryPane, focus.area) }

        composeRule.runOnIdle { focusManager?.clearFocus() }
        composeRule.runOnIdle { assertNull(focus.area) }
    }

    @Test
    fun aPartThatLeavesWithTheFocusInsideItNoLongerHasIt() {
        val focus = ScaffoldFocus()
        var isShown by mutableStateOf(true)
        composeRule.setContent {
            if (isShown) {
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.BottomBar)) {
                    Box(modifier = Modifier.testTag("bar").size(48.dp).focusable())
                }
            }
        }
        composeRule.onNodeWithTag("bar").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.BottomBar, focus.area) }

        composeRule.runOnIdle { isShown = false }

        composeRule.runOnIdle { assertNull(focus.area) }
    }

    @Test
    fun aPartThatBecomesAnotherOneTakesItsFocusAlong() {
        val focus = ScaffoldFocus()
        var area by mutableStateOf(ScaffoldArea.PrimaryPane)
        composeRule.setContent {
            Box(modifier = Modifier.scaffoldFocus(focus, area)) {
                Box(modifier = Modifier.testTag("pane").size(48.dp).focusable())
            }
        }
        composeRule.onNodeWithTag("pane").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(ScaffoldArea.PrimaryPane, focus.area) }

        composeRule.runOnIdle { area = ScaffoldArea.SecondaryPane }

        composeRule.runOnIdle { assertEquals(ScaffoldArea.SecondaryPane, focus.area) }
    }

    @Test
    fun aPartThatLostTheFocusDoesNotTakeItFromThePartThatGotIt() {
        val focus = ScaffoldFocus()

        focus.enter(ScaffoldArea.Action)
        focus.leave(ScaffoldArea.TopBar)
        assertEquals(ScaffoldArea.Action, focus.area)

        focus.leave(ScaffoldArea.Action)
        assertNull(focus.area)
    }

    @Test
    fun redirectingDuringFocusLossClearsThePreviouslyFocusedArea() {
        val tracked = ScaffoldFocus()
        val requestSecond = FocusRequester()
        val requestOutside = FocusRequester()
        var redirectArmed = false
        composeRule.setContent {
            Column {
                Box(modifier = Modifier.scaffoldFocus(tracked, ScaffoldArea.PrimaryPane)) {
                    Box(
                        modifier = Modifier
                            .testTag("first")
                            .size(48.dp)
                            .onFocusChanged {
                                if (!it.isFocused && redirectArmed) requestOutside.requestFocus()
                            }
                            .focusable(),
                    )
                }
                Box(modifier = Modifier.scaffoldFocus(tracked, ScaffoldArea.SecondaryPane)) {
                    Box(
                        modifier = Modifier.size(48.dp).focusRequester(requestSecond).focusable(),
                    )
                }
                Box(
                    modifier = Modifier.testTag("outside").size(48.dp).focusRequester(requestOutside).focusable(),
                )
            }
        }
        composeRule.onNodeWithTag("first").requestFocus().assertIsFocused()
        composeRule.runOnIdle {
            assertEquals(ScaffoldArea.PrimaryPane, tracked.area)
            redirectArmed = true
            requestSecond.requestFocus()
        }
        composeRule.onNodeWithTag("outside").assertIsFocused()
        composeRule.runOnIdle { assertNull(tracked.area) }
    }

    @Test
    fun pageButtonsKeepTheRoomOfTheFieldTheFocusCameFrom() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        field.updateHeight(220)
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.recordBodyMeasure(hasKeyboard = true, field = field, height = 220)

        val claim = focus.claimOnEntry(ScaffoldArea.PrimaryPageButtons)
        assertEquals(0, focus.pageButtonHeight)

        // The field and the two parts report the move in any order.
        focus.leave(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = false)
        field.updateHeight(60)
        focus.enter(ScaffoldArea.PrimaryPageButtons, claim)

        assertEquals(220, focus.pageButtonHeight)
        focus.enter(ScaffoldArea.PrimaryPageButtons)
        assertEquals(220, focus.pageButtonHeight)
        assertEquals(0, focus.editorHeight(ScaffoldArea.PrimaryPane))
    }

    @Test
    fun removingAnEditorInvalidatesItsPendingPageButtonClaim() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.recordBodyMeasure(hasKeyboard = true, field = field, height = 220)

        val claim = focus.claimOnEntry(ScaffoldArea.PrimaryPageButtons)
        assertNotNull(claim)
        focus.removeEditor(field)
        focus.enter(ScaffoldArea.PrimaryPageButtons, claim)

        assertEquals(ScaffoldArea.PrimaryPageButtons, focus.area)
        assertEquals(0, focus.pageButtonHeight)
    }

    @Test
    fun pageButtonsRememberTheFieldHeightBeforeTheKeyboardOpens() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        field.updateHeight(220)
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.recordBodyMeasure(hasKeyboard = false)

        val claim = focus.claimOnEntry(ScaffoldArea.PrimaryPageButtons)
        focus.enter(ScaffoldArea.PrimaryPageButtons, claim)
        focus.editorFocusChanged(field, isFocused = false)

        assertEquals(220, focus.pageButtonHeight)
    }

    @Test
    fun pageButtonsInheritOnlyTheHeightTheBodyWasAbleToReserve() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        field.updateHeight(220)
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.recordBodyMeasure(hasKeyboard = true)

        assertNull(focus.claimOnEntry(ScaffoldArea.PrimaryPageButtons))
    }

    @Test
    fun pageButtonsKeepNoRoomForAFieldTheFocusLeftForSomethingElse() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.recordBodyMeasure(hasKeyboard = true, field = field, height = 220)

        // To something else in the pane, which the pane's part doesn't report.
        focus.editorFocusChanged(field, isFocused = false)
        assertNull(focus.claimOnEntry(ScaffoldArea.PrimaryPageButtons))
        focus.leave(ScaffoldArea.PrimaryPane)
        focus.enter(ScaffoldArea.PrimaryPageButtons)
        assertEquals(0, focus.pageButtonHeight)

        // By way of a bar.
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.enter(ScaffoldArea.TopBar)
        assertNull(focus.claimOnEntry(ScaffoldArea.PrimaryPageButtons))
    }

    @Test
    fun theOtherPanesPageButtonsKeepNoRoomForAField() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        focus.enter(ScaffoldArea.PrimaryPane)
        focus.editorFocusChanged(field, isFocused = true)
        focus.recordBodyMeasure(hasKeyboard = true, field = field, height = 220)

        assertNull(focus.claimOnEntry(ScaffoldArea.SecondaryPageButtons))
    }

    @Test
    fun aRedirectedPageButtonEntryLeavesNoClaim() {
        val focus = ScaffoldFocus()
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        val requestButtons = FocusRequester()
        val requestOutside = FocusRequester()
        var redirectArmed = false
        composeRule.setContent {
            Column {
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.PrimaryPane)) {
                    Box(
                        modifier = Modifier.testTag("field").size(48.dp)
                            .onFocusChanged {
                                focus.editorFocusChanged(field, it.isFocused)
                                if (!it.isFocused && redirectArmed) requestOutside.requestFocus()
                            }
                            .focusable(),
                    )
                }
                Box(modifier = Modifier.scaffoldFocus(focus, ScaffoldArea.PrimaryPageButtons)) {
                    Box(
                        modifier = Modifier.testTag("buttons").size(48.dp).focusRequester(requestButtons).focusable(),
                    )
                }
                Box(
                    modifier = Modifier.testTag("outside").size(48.dp).focusRequester(requestOutside).focusable(),
                )
            }
        }
        composeRule.onNodeWithTag("field").requestFocus().assertIsFocused()
        composeRule.runOnIdle {
            focus.recordBodyMeasure(hasKeyboard = true, field = field, height = 220)
            redirectArmed = true
            requestButtons.requestFocus()
        }
        composeRule.onNodeWithTag("outside").assertIsFocused()
        composeRule.runOnIdle { assertEquals(0, focus.pageButtonHeight) }

        composeRule.onNodeWithTag("buttons").requestFocus().assertIsFocused()
        composeRule.runOnIdle { assertEquals(0, focus.pageButtonHeight) }
    }

    // The pane's height has no part in a height the caller fixed. That holds at the field's own height too, which is
    // what the pane has when it keeps room for the field and for nothing else.
    @Test
    fun aHeightTheCallerFixedIsTheFieldsOwnWhateverThePanesHeight() {
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        var paneHeight by mutableStateOf(400.dp)
        setFieldIn(field = field, paneHeight = { paneHeight }) { height(220.dp) }
        composeRule.runOnIdle { assertEquals(px(220), field.height) }

        composeRule.runOnIdle { paneHeight = 220.dp }
        composeRule.runOnIdle { assertEquals(px(220), field.height) }

        composeRule.runOnIdle { paneHeight = 100.dp }
        composeRule.runOnIdle { assertEquals(px(220), field.height) }
    }

    @Test
    fun aHeightThatIsThePanesIsNotTheFieldsOwn() {
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        var paneHeight by mutableStateOf(400.dp)
        setFieldIn(field = field, paneHeight = { paneHeight }) { pane -> height(pane) }
        composeRule.runOnIdle { assertEquals(0, field.height) }

        composeRule.runOnIdle { paneHeight = 300.dp }
        composeRule.runOnIdle { assertEquals(0, field.height) }
    }

    // A field that is at least as tall as its pane and grows with what is in it has no greatest height.
    @Test
    fun aLeastHeightThatIsThePanesIsNotTheFieldsOwn() {
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        setFieldIn(field = field, paneHeight = { 400.dp }) { pane -> heightIn(min = pane) }
        composeRule.runOnIdle { assertEquals(0, field.height) }
    }

    // Less a margin, the height is never the pane's, and nothing tells it from one the caller fixed until the pane's
    // height changes and it changes too.
    @Test
    fun aHeightThatChangesWithThePanesIsNotTheFieldsOwn() {
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        var paneHeight by mutableStateOf(400.dp)
        setFieldIn(field = field, paneHeight = { paneHeight }) { pane -> height(pane - 16.dp) }
        composeRule.runOnIdle { assertEquals(px(384), field.height) }

        composeRule.runOnIdle { paneHeight = 300.dp }
        composeRule.runOnIdle { assertEquals(0, field.height) }

        composeRule.runOnIdle { paneHeight = 350.dp }
        composeRule.runOnIdle { assertEquals(0, field.height) }
    }

    // A size callback gives composition the pane's height a frame after the pane has it, so the field is measured in
    // the pane's new height with its old limit first.
    @Test
    fun aHeightThatFollowsThePanesAFrameLaterIsNotTheFieldsOwn() {
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        var paneHeight by mutableStateOf(400.dp)
        setFieldIn(field = field, paneHeight = { paneHeight }, isLate = true) { pane -> height(pane - 16.dp) }
        composeRule.runOnIdle { assertEquals(px(384), field.height) }

        composeRule.runOnIdle { paneHeight = 300.dp }
        composeRule.runOnIdle { assertEquals(0, field.height) }
    }

    // A height the caller fixed can be the pane's by chance: the second of two fields of one height is composed at
    // it while the pane keeps room for just the first. The pane's next height shows whose it is.
    @Test
    fun aFixedHeightThatWasThePanesIsTheFieldsOwnOnceThePanesHeightChanges() {
        val field = ScaffoldEditor(ScaffoldArea.PrimaryPane)
        var paneHeight by mutableStateOf(220.dp)
        setFieldIn(field = field, paneHeight = { paneHeight }) { height(220.dp) }
        composeRule.runOnIdle { assertEquals(0, field.height) }

        composeRule.runOnIdle { paneHeight = 300.dp }
        composeRule.runOnIdle { assertEquals(px(220), field.height) }
    }

    // A field in a pane the scaffold doesn't scroll, in something of the caller's that does. Its item has no limit,
    // and the caller gives the field one. The pane's height reaches composition as BoxWithConstraints hands it on,
    // in the pass that measures the pane, or late, from a size callback.
    private fun setFieldIn(
        field: ScaffoldEditor,
        paneHeight: () -> Dp,
        isLate: Boolean = false,
        limit: Modifier.(pane: Dp) -> Modifier,
    ) {
        composeRule.setContent {
            val pane = remember { ScaffoldPaneHeight() }
            val caller = remember { ScaffoldCallerConstraints(paneHeight = pane) }
            var laidOut by remember { mutableStateOf(16.dp) }
            val density = LocalDensity.current
            PaneHeightEffect(height = pane)
            Box(
                modifier = Modifier.height(paneHeight())
                    .scaffoldPaneHeight(pane)
                    .onSizeChanged { laidOut = with(density) { it.height.toDp() } },
            ) {
                BoxWithConstraints {
                    val fromPane = Modifier.limit(if (isLate) laidOut else maxHeight)
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Box(
                            modifier = fromPane.scaffoldCallerConstraints(caller)
                                .scaffoldEditorHeight(field = field, caller = caller),
                        )
                    }
                }
            }
        }
    }

    private fun px(dp: Int): Int = with(composeRule.density) { dp.dp.roundToPx() }

    // A dialog opened from a pane is another window. Its field would take the place of the pane's as the one the pane
    // keeps room for, and give it to nobody when the dialog closed: the pane's field has had the focus all along.
    @Test
    fun aFieldInADialogIsNotOneThatThePaneBehindItKeepsRoomFor() {
        val focus = ScaffoldFocus()
        var isDialogShown by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                val view = LocalView.current
                val pane = remember(view) {
                    ScaffoldPaneEditing(
                        focus = focus,
                        area = ScaffoldArea.PrimaryPane,
                        view = view,
                        height = ScaffoldPaneHeight(),
                        isScrolled = true,
                    )
                }
                CompositionLocalProvider(LocalScaffoldPaneEditing provides pane) {
                    RisoTextField(
                        state = rememberTextFieldState(),
                        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4),
                        modifier = Modifier.testTag("note"),
                    )
                    if (isDialogShown) {
                        RisoDialog(onDismissRequest = {}) {
                            RisoTextField(state = rememberTextFieldState(), modifier = Modifier.testTag("search"))
                        }
                    }
                }
            }
        }
        val note = composeRule.onNodeWithTag("note")
        note.performClick().assertIsFocused()
        val noteHeight = note.fetchSemanticsNode().size.height
        composeRule.runOnIdle { assertEquals(noteHeight, focus.editorHeight(ScaffoldArea.PrimaryPane)) }

        composeRule.runOnIdle { isDialogShown = true }
        val search = composeRule.onNodeWithTag("search")
        search.performClick().assertIsFocused()
        assertNotEquals(noteHeight, search.fetchSemanticsNode().size.height)
        composeRule.runOnIdle { assertEquals(noteHeight, focus.editorHeight(ScaffoldArea.PrimaryPane)) }

        composeRule.runOnIdle { isDialogShown = false }
        search.assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(noteHeight, focus.editorHeight(ScaffoldArea.PrimaryPane)) }
    }
}
