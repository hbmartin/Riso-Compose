package me.haroldmartin.riso

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

// What a scaffold does with the soft keyboard of an edge-to-edge window. Robolectric has no keyboard, so the tests
// send the insets one would bring to the Compose view by hand.
@RunWith(AndroidJUnit4::class)
class RisoScaffoldKeyboardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val content get() = composeRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
    private val screenPadding get() = with(composeRule.density) { RisoThemeDefaults.layout.screenPadding.roundToPx() }

    @Test
    fun aPaneEndsAtTheKeyboard() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        repeat(30) { Text("Line $it") }
                        RisoButton(onClick = {}, modifier = Modifier.testTag("save")) { Text("Save") }
                    },
                )
            }
        }
        val keyboardTop = showKeyboard(height = content.height * 3 / 5)

        val save = composeRule.onNodeWithTag("save")
        save.performScrollTo()
        assertFullyVisibleAboveKeyboard(save, keyboardTop)
    }

    // The keyboard's inset is measured from the bottom of the window, so it has the navigation bar's in it.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun theBarsAndTheActionStayAboveTheKeyboardAndItsInsetCountsTheNavigationBarOnce() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { repeat(30) { Text("Line $it") } },
                    topBar = { RisoTopBar(title = "Notes") },
                    floatingActionButton = { RisoFloatingActionButton(onClick = {}) { Text("Add") } },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(20.dp).testTag("bottom")) },
                )
            }
        }
        val withoutKeyboard = showKeyboard(height = 0, navigationBar = 48)
        assertEquals(withoutKeyboard - 48 - screenPadding, bottomOfTag("bottom"))

        val keyboardTop = showKeyboard(height = 300, navigationBar = 48)

        assertEquals(keyboardTop - screenPadding, bottomOfTag("bottom"))
        composeRule.onNodeWithText("Notes").assertIsDisplayed()
        composeRule.onNodeWithText("Add").assertIsDisplayed()
        assertTrue(bottomOf("Add") < bottomOfTag("bottom"))
    }

    // What is left above the keyboard is lower than two panes side by side need, and still they stay: a pane that
    // left would take the field that has the focus with it, and the keyboard would close again.
    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun theKeyboardDoesNotChangeTheArrangement() {
        var arrangement: RisoPaneArrangement? = null
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        arrangement = LocalRisoPaneArrangement.current
                        Text("List")
                    },
                    secondaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("field"),
                        )
                    },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        composeRule.runOnIdle { assertEquals(RisoPaneArrangement.SideBySide, arrangement) }

        val keyboardTop = showKeyboard(height = content.height * 3 / 5)

        composeRule.runOnIdle { assertEquals(RisoPaneArrangement.SideBySide, arrangement) }
        composeRule.onNodeWithText("List").assertIsDisplayed()
        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
    }

    // The way to get a scaffold above the keyboard before it did that itself.
    @Test
    fun aKeyboardInsetAParentTookIsNotTakenAgain() {
        var modifier by mutableStateOf<Modifier>(Modifier)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    modifier = modifier,
                    scrollPanes = false,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("pane")) },
                )
            }
        }
        val keyboardTop = showKeyboard(height = content.height * 3 / 5)
        assertEquals(keyboardTop - screenPadding, bottomOfTag("pane"))

        composeRule.runOnIdle { modifier = Modifier.imePadding() }

        assertEquals(keyboardTop - screenPadding, bottomOfTag("pane"))
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun theFieldWithTheFocusStaysAboveTheKeyboardThatOpensOverIt() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        Spacer(modifier = Modifier.height(480.dp))
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("field"),
                        )
                        Spacer(modifier = Modifier.height(600.dp))
                    },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.assertIsDisplayed().performClick().assertIsFocused()
        val keyboard = content.height * 3 / 5
        assertTrue("the keyboard opens over the field", bottomOfTag("field") > content.height - keyboard)

        val keyboardTop = showKeyboard(height = keyboard)

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun shortWindowKeepsTheFocusedEditorAndBackVisibleAndRestoresDockedControls() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("field"),
                        )
                    },
                    topBar = { RisoTopBar(title = "Notes", onBack = {}) },
                    floatingActionButton = {
                        var marked by remember { mutableStateOf(false) }
                        RisoFloatingActionButton(onClick = { marked = true }, modifier = Modifier.testTag("action")) {
                            Text(if (marked) "Marked" else "Mark")
                        }
                    },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val back = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_back))
        val field = composeRule.onNodeWithTag("field")
        val action = composeRule.onNodeWithTag("action")
        val bottom = composeRule.onNodeWithTag("bottom")
        action.assertIsDisplayed().performClick().assertTextContains("Marked")
        bottom.assertIsDisplayed()
        field.assertIsDisplayed().performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height

        val visibleHeight = with(composeRule.density) { 190.dp.roundToPx() }
        val keyboardTop = showKeyboard(height = content.height - visibleHeight)

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertEquals(fieldHeight, field.fetchSemanticsNode().size.height)
        assertFullyVisibleAboveKeyboard(back, keyboardTop)
        action.assertIsNotDisplayed()
        bottom.assertIsNotDisplayed()
        field.performTextInput("Draft")
        field.assertTextContains("Draft")

        showKeyboard(height = 0)

        action.assertIsDisplayed().assertTextContains("Marked")
        bottom.assertIsDisplayed()
        field.assertIsFocused().assertTextContains("Draft")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun pageButtonsGiveTheirSpaceToTheEditorWhenTheKeyboardLeavesAShortPane() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(primaryPane = {
                    RisoTextField(
                        state = rememberTextFieldState(),
                        label = "Note",
                        modifier = Modifier.testTag("field"),
                    )
                    Spacer(modifier = Modifier.height(400.dp))
                })
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val field = composeRule.onNodeWithTag("field")
        nextPage.assertIsDisplayed()
        field.performClick().assertIsFocused()

        val visibleHeight = with(composeRule.density) { 184.dp.roundToPx() }
        val keyboardTop = showKeyboard(height = content.height - visibleHeight)

        nextPage.assertIsNotDisplayed()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        showKeyboard(height = 0)
        nextPage.assertIsDisplayed()
    }

    // A field docked in a bar is what's being edited, so it's the last thing to give up its room.
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aFieldInTheBottomBarKeepsItsPlaceWhileItHasTheFocus() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Text("List") },
                    topBar = { RisoTopBar(title = "Notes", onBack = {}) },
                    bottomBar = {
                        RisoTextField(state = rememberTextFieldState(), modifier = Modifier.testTag("reply"))
                    },
                )
            }
        }
        val back = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_back))
        val reply = composeRule.onNodeWithTag("reply")
        reply.assertIsDisplayed().performClick().assertIsFocused()
        val replyHeight = reply.fetchSemanticsNode().size.height

        val keyboardTop = showKeyboard(height = content.height - dp(190))

        reply.assertIsFocused()
        assertFullyVisibleAboveKeyboard(reply, keyboardTop)
        assertEquals(replyHeight, reply.fetchSemanticsNode().size.height)
        assertFullyVisibleAboveKeyboard(back, keyboardTop)
        reply.performTextInput("Draft")
        reply.assertTextContains("Draft")
    }

    // Nothing in the pane is being edited, so the pane has no claim on the room of the bars: the field keeps its own
    // however little is left, and the bar below it stays for as long as it fits.
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aFieldInTheTopBarKeepsItsPlaceAndTheOtherBarStaysWhileItFits() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { Text("List") },
                    topBar = {
                        RisoSearchField(
                            state = rememberTextFieldState(),
                            label = "Search",
                            onSearch = {},
                            onClear = {},
                            modifier = Modifier.testTag("search"),
                        )
                    },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val search = composeRule.onNodeWithTag("search")
        val input = composeRule.onNode(hasSetTextAction())
        val bottom = composeRule.onNodeWithTag("bottom")
        input.performClick().assertIsFocused()
        val searchHeight = search.fetchSemanticsNode().size.height

        var keyboardTop = showKeyboard(height = content.height - dp(200))

        input.assertIsFocused()
        assertFullyVisibleAboveKeyboard(search, keyboardTop)
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithText("List"), keyboardTop)

        keyboardTop = showKeyboard(height = content.height - dp(100))

        input.assertIsFocused()
        assertFullyVisibleAboveKeyboard(search, keyboardTop)
        assertEquals(searchHeight, search.fetchSemanticsNode().size.height)
        bottom.assertIsNotDisplayed()
        input.performTextInput("Tea")
        input.assertTextContains("Tea")

        showKeyboard(height = 0)

        bottom.assertIsDisplayed()
        input.assertIsFocused().assertTextContains("Tea")
    }

    // Stacked panes share their height, so the small pane would need a tall reservation to edit in. Only the pane
    // that is being edited gets one.
    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun stackedPanesKeepRoomOnlyForThePaneBeingEdited() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPaneFraction = 0.2f,
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Title",
                            modifier = Modifier.testTag("title"),
                        )
                    },
                    secondaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("note"),
                        )
                    },
                    topBar = { RisoTopBar(title = "Notes", onBack = {}) },
                    floatingActionButton = { RisoFloatingActionButton(onClick = {}) { Text("Add") } },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val back = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_back))
        val title = composeRule.onNodeWithTag("title")
        val note = composeRule.onNodeWithTag("note")
        val bottom = composeRule.onNodeWithTag("bottom")
        note.performClick().assertIsFocused()

        val keyboard = content.height - dp(640)
        val keyboardTop = showKeyboard(height = keyboard)

        note.assertIsFocused()
        assertFullyVisibleAboveKeyboard(note, keyboardTop)
        assertFullyVisibleAboveKeyboard(back, keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithText("Add"), keyboardTop)
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)

        // Robolectric's window can send its own insets again when the focus moves from one field to another, and
        // they have no keyboard in them, so the keyboard's are sent again after each move.
        title.performClick().assertIsFocused()
        showKeyboard(height = keyboard)

        title.assertIsFocused()
        assertFullyVisibleAboveKeyboard(title, keyboardTop)
        assertFullyVisibleAboveKeyboard(back, keyboardTop)
        bottom.assertIsNotDisplayed()

        note.performClick().assertIsFocused()
        showKeyboard(height = keyboard)

        note.assertIsFocused()
        assertFullyVisibleAboveKeyboard(note, keyboardTop)
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
    }

    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun aPaneThatIsNotBeingEditedKeepsItsPageButtons() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { repeat(30) { Text("Line $it") } },
                    secondaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("field"),
                        )
                    },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val field = composeRule.onNodeWithTag("field")
        nextPage.assertIsDisplayed()
        field.performClick().assertIsFocused()

        val keyboardTop = showKeyboard(height = content.height - dp(180))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
    }

    // Nothing is edited in the page buttons, so a pane doesn't give them up for the editing height while they have
    // the focus: the button would go as it took the focus.
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aPageButtonThatTakesTheFocusStays() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            RisoTheme {
                input = LocalInputModeManager.current
                RisoScaffold(
                    primaryPane = { repeat(30) { Text("Line $it") } },
                    bottomBar = {
                        RisoTextField(state = rememberTextFieldState(), modifier = Modifier.testTag("reply"))
                    },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        composeRule.onNodeWithTag("reply").performClick().assertIsFocused()
        val keyboard = content.height - dp(240)
        val keyboardTop = showKeyboard(height = keyboard)
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
        val place = nextPage.fetchSemanticsNode().boundsInRoot

        // A button takes the focus only outside touch mode, as it does from a keyboard or a D-pad.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        nextPage.requestFocus()
        showKeyboard(height = keyboard)

        nextPage.assertIsFocused()
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
        assertEquals(place, nextPage.fetchSemanticsNode().boundsInRoot)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("reply"), keyboardTop)
    }

    // The bottom bar is set aside for the field in the pane. The pane keeps its claim on that height when the focus
    // goes on to its page buttons: if it gave the claim up, the bar would come back and take the buttons' room.
    @Test
    @Config(qualifiers = "w800dp-h480dp")
    fun aPageButtonThatTakesTheFocusFromItsPaneKeepsItsRoom() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            RisoTheme {
                input = LocalInputModeManager.current
                RisoScaffold(
                    primaryPane = {
                        RisoTextField(state = rememberTextFieldState(), modifier = Modifier.testTag("field"))
                        repeat(30) { Text("Line $it") }
                    },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(150.dp).testTag("bottom")) },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        composeRule.onNodeWithTag("field").performClick().assertIsFocused()
        val keyboard = content.height - dp(240)
        val keyboardTop = showKeyboard(height = keyboard)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
        val place = nextPage.fetchSemanticsNode().boundsInRoot

        // A button takes the focus only outside touch mode, as it does from a keyboard or a D-pad.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        nextPage.requestFocus()
        showKeyboard(height = keyboard)

        nextPage.assertIsFocused()
        assertEquals(place, nextPage.fetchSemanticsNode().boundsInRoot)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun aMultilineEditorInTheLargerStackedPaneStaysFullyVisible() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPaneFraction = 0.2f,
                    primaryPane = { Text("List") },
                    secondaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4),
                            modifier = Modifier.testTag("field"),
                        )
                    },
                    topBar = { RisoTopBar(title = "Notes", onBack = {}) },
                    floatingActionButton = { RisoFloatingActionButton(onClick = {}) { Text("Add") } },
                    bottomBar = { RisoButton(onClick = {}) { Text("Save") } },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val naturalHeight = field.fetchSemanticsNode().size.height

        val keyboardTop = showKeyboard(height = content.height - dp(330))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertEquals(naturalHeight, field.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun movingFocusBetweenStackedPanesReclaimsSpaceWithoutANewInset() {
        lateinit var inputMode: InputModeManager
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                RisoScaffold(
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPaneFraction = 0.2f,
                    scrollPanes = false,
                    primaryPane = { Box(Modifier.testTag("small").size(48.dp).focusable()) },
                    secondaryPane = { Box(Modifier.testTag("large").size(48.dp).focusable()) },
                    topBar = { RisoTopBar(title = "Notes", onBack = {}) },
                    floatingActionButton = { RisoFloatingActionButton(onClick = {}) { Text("Add") } },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val small = composeRule.onNodeWithTag("small")
        val large = composeRule.onNodeWithTag("large")
        val bottom = composeRule.onNodeWithTag("bottom")
        large.requestFocus().assertIsFocused()

        val keyboardTop = showKeyboard(height = content.height - dp(640))
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)

        // These nodes do not start a text input session, so focus can move without another inset dispatch.
        small.requestFocus().assertIsFocused()
        bottom.assertIsNotDisplayed()
        large.requestFocus().assertIsFocused()
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
    }

    // The field is as tall as its pane, so its height says nothing about the room it needs. A pane that kept room for
    // that height would take the room of every bar, and go on keeping whatever it had given the field.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldThatFillsAPaneThatDoesNotScrollLeavesTheBarsTheirPlaces() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            modifier = Modifier.fillMaxSize().testTag("field"),
                            lineLimits = TextFieldLineLimits.MultiLine(),
                        )
                    },
                    topBar = { RisoTopBar(title = "Note", onBack = {}) },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val back = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_back))
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        assertTrue("the field fills its pane", field.fetchSemanticsNode().size.height > dp(400))

        val keyboardTop = showKeyboard(height = content.height - dp(400))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(back, keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
    }

    // A pane that scrolls itself measures its field without a height limit, so the height is the field's own.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldInAPaneThatScrollsItselfKeepsItsWholeHeight() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        Column(modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState())) {
                            RisoTextField(
                                state = rememberTextFieldState(),
                                label = "Note",
                                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                                modifier = Modifier.testTag("field"),
                            )
                        }
                    },
                    topBar = { RisoTopBar(title = "Note", onBack = {}) },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height

        // Too little for the field and both bars, and more than the editing height would take.
        val keyboardTop = showKeyboard(height = content.height - fieldHeight - dp(60))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertEquals(fieldHeight, field.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFixedHeightFieldInAPaneThatScrollsItselfKeepsItsWholeHeight() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        Column(modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState())) {
                            RisoTextField(
                                state = rememberTextFieldState(),
                                label = "Note",
                                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                                modifier = Modifier.height(220.dp).testTag("field"),
                            )
                        }
                    },
                    topBar = { RisoTopBar(title = "Note", onBack = {}) },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height

        // Too little for the field and both bars, and more than the editing height would take.
        val keyboardTop = showKeyboard(height = content.height - fieldHeight - dp(60))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertEquals(fieldHeight, field.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFixedHeightLazyFieldWithViewportWidthKeepsItsWholeHeight() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            item {
                                RisoTextField(
                                    state = rememberTextFieldState(),
                                    modifier = Modifier.fillParentMaxWidth().height(220.dp).testTag("field"),
                                    lineLimits = TextFieldLineLimits.MultiLine(),
                                )
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        assertEquals(dp(220), fieldHeight)

        val keyboardTop = showKeyboard(height = content.height - fieldHeight - dp(60))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    // The item is as tall as the list, and the field in it is as tall as it needs to be: the second modifier lifts
    // the limit that the first took from the list.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aLazyFieldThatWrapsItsHeightInAnItemThatFillsTheViewportKeepsItsWholeHeight() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            item {
                                RisoTextField(
                                    state = rememberTextFieldState(),
                                    modifier = Modifier
                                        .fillParentMaxHeight()
                                        .wrapContentHeight(unbounded = true)
                                        .testTag("field"),
                                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                                )
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        // The bar would fit beside the editing height, and the pane would then have less than the field needs.
        assertTrue("the field is taller than the editing height and the bar's room", fieldHeight > dp(132))

        val keyboardTop = showKeyboard(height = content.height - fieldHeight - dp(60))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertEquals(fieldHeight, field.fetchSemanticsNode().size.height)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    // Compose lets a modifier measure what is inside it more than once, and the field's height is still its own.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldThatACallerModifierMeasuresTwiceKeepsItsWholeHeight() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        Column(modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState())) {
                            RisoTextField(
                                state = rememberTextFieldState(),
                                label = "Note",
                                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                                modifier = Modifier
                                    .layout { measurable, constraints ->
                                        measurable.measure(constraints)
                                        val placeable = measurable.measure(constraints)
                                        layout(width = placeable.width, height = placeable.height) {
                                            placeable.place(x = 0, y = 0)
                                        }
                                    }
                                    .testTag("field"),
                            )
                        }
                    },
                    topBar = { RisoTopBar(title = "Note", onBack = {}) },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height

        // Too little for the field and both bars, and more than the editing height would take.
        val keyboardTop = showKeyboard(height = content.height - fieldHeight - dp(60))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertEquals(fieldHeight, field.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w700dp-h800dp")
    fun aPaneDerivedWidthCanStillSizeAnEditorAfterAnUnboundedWrap() {
        setWrappedSquareField()
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val originalHeight = field.fetchSemanticsNode().size.height
        assertTrue(originalHeight > dp(400))

        val keyboardTop = showKeyboard(height = content.height - originalHeight - dp(40))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < originalHeight)
    }

    @Test
    @Config(qualifiers = "w700dp-h800dp")
    fun replacingThePaneDerivedWidthLeavesTheEditorItsOwnHeight() {
        setWrappedSquareField(fixedWidth = 320.dp)
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val originalHeight = field.fetchSemanticsNode().size.height
        assertTrue(originalHeight + dp(120) >= dp(276))

        val keyboardTop = showKeyboard(height = content.height - originalHeight - dp(120))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(originalHeight, field.fetchSemanticsNode().size.height)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    private fun setWrappedSquareField(fixedWidth: Dp? = null) {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            item {
                                val wrap = if (fixedWidth == null) {
                                    Modifier.wrapContentHeight(unbounded = true)
                                } else {
                                    Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true)
                                        .requiredWidth(fixedWidth)
                                }
                                RisoTextField(
                                    state = rememberTextFieldState(),
                                    modifier = Modifier
                                        .fillParentMaxHeight(0.9f)
                                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                        .then(wrap)
                                        .testTag("field"),
                                    lineLimits = TextFieldLineLimits.MultiLine(),
                                    leading = { Box(Modifier.aspectRatio(1f)) },
                                )
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(180.dp).testTag("bottom")) },
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aPaneStateReadUsedOnlyByAProbeLeavesTheFinalEditorItsOwnHeight() {
        val keyboardTop = showKeyboardForStateReadingField(FinalHeight.Literal)
        val field = composeRule.onNodeWithTag("field")

        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(dp(280), field.fetchSemanticsNode().size.height)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun reusingTheProbesPaneHeightLetsTheFinalEditorShrink() {
        assertStateReadingFieldKeepsTheBar(FinalHeight.ReusedRead)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun readingThePaneHeightAgainLetsTheFinalEditorShrink() {
        assertStateReadingFieldKeepsTheBar(FinalHeight.FreshRead)
    }

    private fun assertStateReadingFieldKeepsTheBar(finalHeight: FinalHeight) {
        val keyboardTop = showKeyboardForStateReadingField(finalHeight)
        val field = composeRule.onNodeWithTag("field")
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < dp(280))
    }

    private fun showKeyboardForStateReadingField(finalHeight: FinalHeight): Int {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        val pane = checkNotNull(LocalScaffoldPaneEditing.current).size
                        Column(modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState())) {
                            RisoTextField(
                                state = rememberTextFieldState(),
                                modifier = Modifier.layout { measurable, constraints ->
                                    val shared = pane.measured.height
                                    measurable.measure(constraints.copy(minHeight = shared, maxHeight = shared))
                                    val cap = 280.dp.roundToPx()
                                    val height = when (finalHeight) {
                                        FinalHeight.Literal -> cap
                                        FinalHeight.ReusedRead -> minOf(cap, shared)
                                        FinalHeight.FreshRead -> minOf(cap, pane.measured.height)
                                    }
                                    val result = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                                    layout(result.width, result.height) { result.place(0, 0) }
                                }.testTag("field"),
                                lineLimits = TextFieldLineLimits.MultiLine(),
                            )
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        assertEquals(dp(280), field.fetchSemanticsNode().size.height)
        val keyboardTop = showKeyboard(height = content.height - dp(330))
        settleEditorReservation()
        return keyboardTop
    }

    private enum class FinalHeight { Literal, ReusedRead, FreshRead }

    // No room above the keyboard shows all of this field, whatever is set aside for it, so nothing is: the bars keep
    // their places, and the page buttons that reach the rest of the field keep theirs.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldTallerThanTheRoomAboveTheKeyboardLeavesTheBarsAndThePageButtonsTheirPlaces() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 40),
                            modifier = Modifier.testTag("field"),
                        )
                    },
                    topBar = { RisoTopBar(title = "Note", onBack = {}) },
                    bottomBar = { RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Save") } },
                )
            }
        }
        val back = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_back))
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        assertTrue("the field is taller than the room", field.fetchSemanticsNode().size.height > dp(400))

        val keyboardTop = showKeyboard(height = content.height - dp(400))

        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(back, keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
    }

    // The bottom bar is set aside for a field taller than the editing height. The pane keeps room for that field
    // when the focus goes on to its page buttons: room for the editing height alone would let the bar come back.
    @Test
    @Config(qualifiers = "w800dp-h480dp")
    fun aPageButtonThatTakesTheFocusFromATallFieldKeepsTheRoomOfTheField() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            RisoTheme {
                input = LocalInputModeManager.current
                RisoScaffold(
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                            modifier = Modifier.testTag("field"),
                        )
                        repeat(30) { Text("Line $it") }
                    },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(130.dp).testTag("bottom")) },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        assertTrue("the field is taller than the editing height", fieldHeight > dp(106))

        // The bar fits beside the editing height and not beside the field, which leaves the page buttons their room.
        val keyboard = content.height - fieldHeight - dp(120)
        val keyboardTop = showKeyboard(height = keyboard)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
        val place = nextPage.fetchSemanticsNode().boundsInRoot

        // A button takes the focus only outside touch mode, as it does from a keyboard or a D-pad.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        nextPage.requestFocus()
        showKeyboard(height = keyboard)

        nextPage.assertIsFocused()
        assertEquals(place, nextPage.fetchSemanticsNode().boundsInRoot)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h480dp")
    fun pageButtonStaysPutWhenEditorCollapsesOnBlur() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            RisoTheme {
                input = LocalInputModeManager.current
                RisoScaffold(
                    primaryPane = {
                        var isFocused by remember { mutableStateOf(false) }
                        RisoTextField(
                            state = rememberTextFieldState(),
                            lineLimits = TextFieldLineLimits.MultiLine(),
                            modifier = Modifier.height(if (isFocused) 220.dp else 60.dp)
                                .testTag("field").onFocusChanged { isFocused = it.isFocused },
                        )
                        repeat(30) { Text("Line $it") }
                    },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(130.dp).testTag("bottom")) },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        assertTrue("the field is taller than the editing height", fieldHeight > dp(106))

        // The bar fits beside the editing height and not beside the field, which leaves the page buttons their room.
        val keyboard = content.height - fieldHeight - dp(120)
        val keyboardTop = showKeyboard(height = keyboard)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)
        val place = nextPage.fetchSemanticsNode().boundsInRoot

        // A button takes the focus only outside touch mode, as it does from a keyboard or a D-pad.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        nextPage.requestFocus()
        showKeyboard(height = keyboard + 1)

        nextPage.assertIsFocused()
        assertEquals(dp(60), field.fetchSemanticsNode().size.height)
        showKeyboard(height = keyboard + 2)
        val buttonShift = place.top - nextPage.fetchSemanticsNode().boundsInRoot.top
        assertEquals("button follows only the 2px IME move", 2f, buttonShift, 0.5f)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h480dp")
    fun pageButtonDoesNotKeepRoomAfterFocusPassesThroughAnotherControl() {
        lateinit var input: InputModeManager
        val intermediate = FocusRequester()
        var intermediateHadFocus = false
        composeRule.setContent {
            RisoTheme {
                input = LocalInputModeManager.current
                RisoScaffold(
                    primaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6),
                            modifier = Modifier.testTag("field"),
                        )
                        Box(
                            modifier = Modifier.size(48.dp)
                                .focusRequester(intermediate)
                                .onFocusChanged { if (it.isFocused) intermediateHadFocus = true }
                                .focusable(),
                        )
                        repeat(30) { Text("Line $it") }
                    },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(130.dp).testTag("bottom")) },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        assertTrue("the field is taller than the editing height", fieldHeight > dp(106))

        // The bar fits beside the editing height and not beside the field, which leaves the page buttons their room.
        val keyboard = content.height - fieldHeight - dp(120)
        val keyboardTop = showKeyboard(height = keyboard)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertFullyVisibleAboveKeyboard(nextPage, keyboardTop)

        // A button takes the focus only outside touch mode, as it does from a keyboard or a D-pad.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val requestPageFocus = checkNotNull(nextPage.fetchSemanticsNode().config[SemanticsActions.RequestFocus].action)
        composeRule.runOnIdle {
            assertTrue(intermediate.requestFocus())
            assertTrue(requestPageFocus())
        }
        showKeyboard(height = keyboard)

        nextPage.assertIsFocused()
        assertTrue(intermediateHadFocus)
        composeRule.onNodeWithTag("bottom").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h480dp")
    fun pageButtonReleasesTheReservationWhenItsEditorIsRemoved() {
        lateinit var input: InputModeManager
        var showField by mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                input = LocalInputModeManager.current
                RisoScaffold(
                    primaryPane = {
                        if (showField) {
                            RisoTextField(
                                state = rememberTextFieldState(),
                                modifier = Modifier.height(220.dp).testTag("field"),
                                lineLimits = TextFieldLineLimits.MultiLine(),
                            )
                        }
                        repeat(30) { Text("Line $it") }
                    },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(130.dp).testTag("bottom")) },
                )
            }
        }
        val nextPage = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.riso_next_page))
        val bottom = composeRule.onNodeWithTag("bottom")
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val keyboard = content.height - dp(340)
        showKeyboard(height = keyboard)
        bottom.assertIsNotDisplayed()

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        nextPage.requestFocus()
        showKeyboard(height = keyboard)
        nextPage.assertIsFocused()
        bottom.assertIsNotDisplayed()

        composeRule.runOnIdle { showField = false }
        field.assertDoesNotExist()
        nextPage.assertIsFocused()
        bottom.assertIsDisplayed()
    }

    // Stacked panes share what they get after the gap between them. What the bars leave here is the padding's, and
    // less than gives either pane a touch target: taking it would show a strip of each pane, with no padding.
    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun stackedPanesLeaveThePaddingAloneWhenNeitherWouldGetATouchTarget() {
        setStackedSearchContent()
        val search = composeRule.onNodeWithTag("search")
        composeRule.onNode(hasSetTextAction()).performClick().assertIsFocused()
        val bars = search.fetchSemanticsNode().size.height + dp(48)

        val keyboardTop = showKeyboard(height = content.height - bars - screenPadding * 2)

        assertFullyVisibleAboveKeyboard(search, keyboardTop)
        assertEquals(screenPadding.toFloat(), search.fetchSemanticsNode().positionInRoot.y, 0.5f)
        assertEquals(keyboardTop - screenPadding, bottomOfTag("bottom"))
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun stackedPanesEachShowARowBeforeThePaddingTakesItsRoom() {
        setStackedSearchContent()
        val search = composeRule.onNodeWithTag("search")
        composeRule.onNode(hasSetTextAction()).performClick().assertIsFocused()
        val bars = search.fetchSemanticsNode().size.height + dp(48)
        val panes = with(composeRule.density) { (48.dp * 2 + RisoThemeDefaults.layout.paneGap).roundToPx() }

        val keyboardTop = showKeyboard(height = content.height - bars - panes)

        assertFullyVisibleAboveKeyboard(search, keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("results"), keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("detail"), keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
    }

    // Equal stacked panes with a row each, below a search field and above a bar.
    private fun setStackedSearchContent(primaryPaneFraction: Float = 0.5f) {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPaneFraction = primaryPaneFraction,
                    primaryPane = { Box(modifier = Modifier.fillMaxWidth().height(48.dp).testTag("results")) },
                    secondaryPane = { Box(modifier = Modifier.fillMaxWidth().height(48.dp).testTag("detail")) },
                    topBar = {
                        RisoSearchField(
                            state = rememberTextFieldState(),
                            label = "Search",
                            onSearch = {},
                            onClear = {},
                            modifier = Modifier.testTag("search"),
                        )
                    },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bottom")) },
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun oddSplitGivesTheSecondaryPaneItsExactFitField() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    layoutMode = RisoLayoutMode.Stacked,
                    primaryPane = { Text("Results") },
                    secondaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            modifier = Modifier.height(200.dp).testTag("field"),
                            lineLimits = TextFieldLineLimits.MultiLine(),
                        )
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        val gap = with(composeRule.density) { RisoThemeDefaults.layout.paneGap.roundToPx() }

        val keyboardTop = showKeyboard(height = content.height - (fieldHeight * 2 + gap - 1))

        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp")
    fun oddSplitShowsATouchTargetInTheSecondaryPane() {
        setStackedSearchContent()
        val search = composeRule.onNodeWithTag("search")
        composeRule.onNode(hasSetTextAction()).performClick().assertIsFocused()
        val bars = search.fetchSemanticsNode().size.height + dp(48)
        val gap = with(composeRule.density) { RisoThemeDefaults.layout.paneGap.roundToPx() }

        val keyboardTop = showKeyboard(height = content.height - bars - dp(48) * 2 - gap + 1)

        val detail = composeRule.onNodeWithTag("detail")
        assertFullyVisibleAboveKeyboard(detail, keyboardTop)
        assertEquals(dp(48), detail.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w600dp-h1000dp-mdpi")
    fun aRoundedUnequalSplitShowsATouchTargetInTheLargerPane() {
        setStackedSearchContent(primaryPaneFraction = 0.7f)
        val search = composeRule.onNodeWithTag("search")
        composeRule.onNode(hasSetTextAction()).performClick().assertIsFocused()
        val bars = search.fetchSemanticsNode().size.height + dp(48)
        val gap = with(composeRule.density) { RisoThemeDefaults.layout.paneGap.roundToPx() }

        // The secondary pane rounds its 30% of 68 pixels to 20 and the primary pane gets the other 48.
        val keyboardTop = showKeyboard(height = content.height - bars - dp(68) - gap)

        val results = composeRule.onNodeWithTag("results")
        assertFullyVisibleAboveKeyboard(results, keyboardTop)
        assertEquals(dp(48), results.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aLazyFieldThatFillsTheViewportLeavesRoomForItsBar() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            item {
                                RisoTextField(
                                    state = rememberTextFieldState(),
                                    modifier = Modifier.fillParentMaxHeight().testTag("field"),
                                    lineLimits = TextFieldLineLimits.MultiLine(),
                                )
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        assertTrue(fieldHeight > dp(400))
        val keyboard = content.height - fieldHeight - dp(40)
        assertTrue(keyboard > 0)
        val keyboardTop = showKeyboard(height = keyboard)
        field.assertIsFocused()
        assertFullyVisibleAboveKeyboard(field, keyboardTop)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
    }

    // BoxWithConstraints gives the pane's height to composition, and the field gets it as a fixed height like any
    // other. A pane that kept room for it would keep whatever it last gave the field, which here still fits above
    // the keyboard and leaves the bar no room.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldGivenItsPanesHeightInCompositionLeavesRoomForItsBar() {
        setFieldSizedFromItsPane(margin = 0.dp)
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        assertTrue(fieldHeight > dp(400))
        val keyboard = content.height - fieldHeight - dp(40)
        assertTrue(keyboard > 0)
        val keyboardTop = showKeyboard(height = keyboard)
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
    }

    // A margin makes the field shorter than its pane, so its height is never the pane's own. It is still the pane's
    // to give: it changes when the pane's height does.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldSizedFromItsPaneLeavesRoomForItsBarWhenTheKeyboardGrows() {
        setFieldSizedFromItsPane(margin = 16.dp)
        val field = composeRule.onNodeWithTag("field")
        val bottom = composeRule.onNodeWithTag("bottom")
        field.performClick().assertIsFocused()

        // The field is too tall for the room above this keyboard, and the pane's new height gives it a new one.
        val keyboard = dp(200)
        assertTrue(field.fetchSemanticsNode().size.height > content.height - keyboard)
        assertFullyVisibleAboveKeyboard(bottom, showKeyboard(height = keyboard))

        // The height the field has now fits above this one, and keeping it would take the bar's room.
        val fieldHeight = field.fetchSemanticsNode().size.height
        val taller = keyboard + dp(110)
        assertTrue(fieldHeight <= content.height - taller)
        assertTrue(fieldHeight + dp(96) > content.height - taller)
        assertFullyVisibleAboveKeyboard(bottom, showKeyboard(height = taller))
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aLoosePaneMaximumKeepsTheEditorsNaturalHeight() {
        setLazyField(lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 10)) {
            Modifier.heightIn(max = maxHeight)
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val naturalHeight = field.fetchSemanticsNode().size.height
        assertTrue(naturalHeight > dp(120) && naturalHeight < dp(600))

        val keyboardTop = showKeyboard(height = content.height - naturalHeight - dp(32))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(naturalHeight, field.fetchSemanticsNode().size.height)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aLoosePaneMaximumKeepsTheEditorsFixedMinimum() {
        setLazyField { Modifier.heightIn(min = 280.dp, max = maxHeight + 280.dp) }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        assertEquals(dp(280), field.fetchSemanticsNode().size.height)

        val keyboardTop = showKeyboard(height = content.height - dp(330))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(dp(280), field.fetchSemanticsNode().size.height)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun aWidthSizedFieldKeepsItsFullHeightAfterTheWindowResizes() {
        var wide by mutableStateOf(false)
        composeRule.setContent {
            val width = if (wide) 400.dp else 320.dp
            val height = if (wide) 680.dp else 800.dp
            Box(Modifier.size(width = width, height = height)) {
                LazyEditorScaffold { Modifier.height(if (maxWidth >= 300.dp) 500.dp else 200.dp) }
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val keyboardTop = showKeyboard(height = dp(100))
        assertEquals(dp(200), field.fetchSemanticsNode().size.height)

        composeRule.runOnIdle { wide = true }

        settleEditorReservation()
        assertEquals(dp(500), field.fetchSemanticsNode().size.height)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aMarginSizedFieldKeepsTheBarWhenTheKeyboardTakesJustTheBarAndGap() {
        setFieldSizedFromItsPane(margin = 16.dp)
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val originalHeight = field.fetchSemanticsNode().size.height
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }

        val keyboardTop = showKeyboard(height = dp(96) + gap)

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < originalHeight)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aCappedPaneHeightKeepsTheBarWhenTheEditorCanShrink() {
        setLazyField { Modifier.height(maxHeight.coerceAtMost(560.dp)) }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        assertEquals(dp(560), field.fetchSemanticsNode().size.height)

        val keyboardTop = showKeyboard(height = content.height - dp(620))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < dp(560))
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun anEditorWithThePanesHeightAsItsMinimumKeepsTheBar() {
        setLazyField { Modifier.heightIn(min = maxHeight) }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val initialHeight = field.fetchSemanticsNode().size.height

        val keyboardTop = showKeyboard(height = content.height - initialHeight - dp(40))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < initialHeight)
    }

    @Test
    @Config(qualifiers = "w600dp-h1001dp-mdpi")
    fun aPaneSizedEditorInTheRoundedSecondaryPaneKeepsTheBar() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    layoutMode = RisoLayoutMode.Stacked,
                    scrollPanes = false,
                    primaryPane = { Text("Results") },
                    secondaryPane = {
                        BoxWithConstraints {
                            LazyColumn {
                                item {
                                    RisoTextField(
                                        state = rememberTextFieldState(),
                                        modifier = Modifier.height(maxHeight - 8.dp).testTag("field"),
                                        lineLimits = TextFieldLineLimits.MultiLine(),
                                    )
                                }
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val initialHeight = field.fetchSemanticsNode().size.height
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }

        val keyboardTop = showKeyboard(height = dp(96) + gap)

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < initialHeight)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aSizeCallbackCanGiveTheEditorTheSmallerPaneHeight() {
        composeRule.setContent {
            var paneHeight by remember { mutableStateOf(48.dp) }
            val density = LocalDensity.current
            val paneModifier = Modifier.fillMaxSize().onSizeChanged { size -> paneHeight = with(density) { size.height.toDp() } }
            LazyEditorScaffold(modifier = paneModifier) { Modifier.height(paneHeight - 16.dp) }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val originalHeight = field.fetchSemanticsNode().size.height
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }

        val keyboardTop = showKeyboard(height = dp(96) + gap)

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(composeRule.onNodeWithTag("bottom"), keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < originalHeight)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aPaneSizedEditorCanChangeItsMarginAndLaterUseAFixedHeight() {
        var margin by mutableStateOf(16.dp)
        var fixed by mutableStateOf(false)
        setLazyField { Modifier.height(if (fixed) 608.dp else maxHeight - margin) }
        val field = composeRule.onNodeWithTag("field")
        val bottom = composeRule.onNodeWithTag("bottom")
        field.performClick().assertIsFocused()
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }
        val keyboardTop = showKeyboard(height = dp(96) + gap)
        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
        val paneDerivedHeight = field.fetchSemanticsNode().size.height

        composeRule.runOnIdle { margin = 20.dp }

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
        assertEquals(paneDerivedHeight - dp(4), field.fetchSemanticsNode().size.height)

        composeRule.runOnIdle { fixed = true }

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(dp(608), field.fetchSemanticsNode().size.height)
        bottom.assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun replacingTheFocusedEditorDropsItsPaneHeightCheck() {
        var replace by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        BoxWithConstraints {
                            LazyColumn {
                                item {
                                    key(replace) {
                                        val height = if (replace) 608.dp else maxHeight - 16.dp
                                        RisoTextField(
                                            state = rememberTextFieldState(),
                                            modifier = Modifier.height(height).testTag("field"),
                                            lineLimits = TextFieldLineLimits.MultiLine(),
                                        )
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        val bottom = composeRule.onNodeWithTag("bottom")
        field.performClick().assertIsFocused()
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }
        val keyboardTop = showKeyboard(height = dp(96) + gap)
        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)

        composeRule.runOnIdle { replace = true }
        field.performClick().assertIsFocused()

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(dp(608), field.fetchSemanticsNode().size.height)
        bottom.assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aRoundedPaneHeightKeepsTheBarAcrossAnUnchangedEditorHeight() {
        assertRoundedFieldKeepsBar(intermediateInset = 201)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aRoundedPaneHeightKeepsTheBarWithoutTheIntermediateInset() {
        assertRoundedFieldKeepsBar(intermediateInset = null)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aPaneSizedFieldKeepsItsBarAfterAnUnboundedProbe() {
        assertPaneSizedFieldKeepsItsBarAfterAProbe(probeHeight = null)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aPaneSizedFieldKeepsItsBarAfterABoundedProbe() {
        assertPaneSizedFieldKeepsItsBarAfterAProbe(probeHeight = 100.dp)
    }

    private fun assertPaneSizedFieldKeepsItsBarAfterAProbe(probeHeight: Dp?) {
        setLazyField {
            val finalHeight = maxHeight - 16.dp
            Modifier.layout { measurable, constraints ->
                val probe = probeHeight?.roundToPx()?.let { constraints.copy(minHeight = it, maxHeight = it) }
                measurable.measure(probe ?: constraints)
                val height = finalHeight.roundToPx()
                val result = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(result.width, result.height) { result.place(0, 0) }
            }
        }
        val field = composeRule.onNodeWithTag("field")
        val bottom = composeRule.onNodeWithTag("bottom")
        field.performClick().assertIsFocused()
        assertFullyVisibleAboveKeyboard(bottom, showKeyboard(height = dp(200)))
        settleEditorReservation()
        val originalHeight = field.fetchSemanticsNode().size.height
        assertTrue(originalHeight <= content.height - dp(310))
        assertTrue(originalHeight + dp(96) > content.height - dp(310))

        val keyboardTop = showKeyboard(height = dp(310))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < originalHeight)
    }

    private fun assertRoundedFieldKeepsBar(intermediateInset: Int?) {
        setLazyField { Modifier.height((((maxHeight - 16.dp) / 32.dp).toInt() * 32).dp) }
        val field = composeRule.onNodeWithTag("field")
        val bottom = composeRule.onNodeWithTag("bottom")
        field.performClick().assertIsFocused()
        val firstKeyboardTop = showKeyboard(height = dp(200))
        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(bottom, firstKeyboardTop)
        val roundedHeight = field.fetchSemanticsNode().size.height
        if (intermediateInset != null) {
            val intermediateKeyboardTop = showKeyboard(height = dp(intermediateInset))
            settleEditorReservation()
            assertFullyVisibleAboveKeyboard(bottom, intermediateKeyboardTop)
            assertEquals(roundedHeight, field.fetchSemanticsNode().size.height)
        }

        val keyboardTop = showKeyboard(height = dp(326))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
    }

    // The floor keeps this field taller than the pane that would leave the bar its room, and the pane's height still
    // changes the field's. The pane keeps room for the height the field has now, not for one it had in another pane.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldThatStopsFollowingItsPaneSettlesOnOneLayout() {
        setLazyField { Modifier.height((maxHeight - 120.dp).coerceAtLeast(500.dp)) }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val initialHeight = field.fetchSemanticsNode().size.height
        assertTrue(initialHeight > dp(500) && initialHeight < dp(582))

        // Room for the height the field has, and too little for the bar beside it or beside the floor.
        val keyboardTop = showKeyboard(height = content.height - initialHeight - dp(14))

        settleEditorReservation()
        // What the floor leaves of the room is shared above and below the field.
        val top = (keyboardTop - dp(500)) / 2
        repeat(4) {
            assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
            assertEquals(dp(500), field.fetchSemanticsNode().size.height)
            assertEquals(top.toFloat(), field.fetchSemanticsNode().positionInRoot.y, 0.5f)
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    // The bar stays until the field has been seen in the pane that leaves it room, so it goes once and stays away.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFixedHeightFieldSetsItsBarAsideOnce() {
        setLazyField { Modifier.height(300.dp) }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()

        val shown = barInEachFrameAfter { showKeyboard(height = content.height - dp(350)) }

        assertTrue("the bar stays until the field has been seen in the smaller pane: $shown", shown.first())
        assertEquals("the bar doesn't come back: $shown", shown.sortedDescending(), shown)
        assertEquals("the bar is set aside: $shown", false, shown.last())
        assertEquals(dp(300), field.fetchSemanticsNode().size.height)

        // The field kept its height in two panes, so a taller keyboard is no reason to show it the smaller one again.
        var keyboardTop = 0
        val taller = barInEachFrameAfter { keyboardTop = showKeyboard(height = content.height - dp(330)) }

        assertTrue("the bar stays aside: $taller", taller.none { it })
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(dp(300), field.fetchSemanticsNode().size.height)
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aPaneSizedFieldKeepsItsBarInEveryFrame() {
        setFieldSizedFromItsPane(margin = 16.dp)
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val originalHeight = field.fetchSemanticsNode().size.height
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }

        val shown = barInEachFrameAfter { showKeyboard(height = dp(96) + gap) }

        assertTrue("the bar keeps its place: $shown", shown.all { it })
        assertTrue(field.fetchSemanticsNode().size.height < originalHeight)
    }

    // The bar still fits beside the height the field had, so only the padding and the gap would give way to it.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldAsTallAsItsPaneLeavesThePaddingAndTheGapTheirRoomWhenTheKeyboardGrows() {
        setFieldSizedFromItsPane(margin = 0.dp)
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val gap = with(composeRule.density) { RisoThemeDefaults.spacing.medium.roundToPx() }
        showKeyboard(height = dp(200))
        settleEditorReservation()

        // Less than the padding and the gap together.
        val keyboardTop = showKeyboard(height = dp(224))

        settleEditorReservation()
        assertEquals(keyboardTop - screenPadding, bottomOfTag("bottom"))
        assertEquals(keyboardTop - screenPadding - dp(96) - gap, bottomOfTag("field"))
        assertEquals(screenPadding.toFloat(), field.fetchSemanticsNode().positionInRoot.y, 0.5f)
    }

    // The width comes from the list, so the height might be the pane's too. The field kept it in the smaller pane,
    // and a line more of its own is no reason to show the bar again.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldThatKeptItsHeightGrowsWithoutShowingTheBarAgain() {
        var lines by mutableStateOf(6)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    scrollPanes = false,
                    primaryPane = {
                        LazyColumn {
                            item {
                                RisoTextField(
                                    state = rememberTextFieldState(),
                                    modifier = Modifier.fillParentMaxWidth().testTag("field"),
                                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = lines),
                                )
                            }
                        }
                    },
                    bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val fieldHeight = field.fetchSemanticsNode().size.height
        // Room for a line more, and still too little for the bar.
        val keyboardTop = showKeyboard(height = content.height - fieldHeight - dp(90))
        settleEditorReservation()
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()

        val shown = barInEachFrameAfter { composeRule.runOnIdle { lines = 7 } }

        assertTrue("the bar stays aside: $shown", shown.none { it })
        assertTrue(field.fetchSemanticsNode().size.height > fieldHeight)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
    }

    // The field gets shorter with its pane, down to a floor that is still taller than the pane that would leave the
    // bar its room. Getting shorter isn't fitting: the field keeps the room its whole height needs.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aFieldThatShrinksAndIsStillCutOffKeepsItsWholeHeight() {
        setLazyField { Modifier.height((maxHeight - 16.dp).coerceAtLeast(540.dp)) }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val initialHeight = field.fetchSemanticsNode().size.height
        assertTrue(initialHeight > dp(560) && initialHeight < dp(624))

        // Room for the height the field has, and too little for the bar beside the floor.
        val keyboardTop = showKeyboard(height = content.height - initialHeight - dp(12))

        settleEditorReservation()
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertEquals(dp(540), field.fetchSemanticsNode().size.height)
        composeRule.onNodeWithTag("bottom").assertIsNotDisplayed()
    }

    // The pane is as tall as the field was by itself. Typing makes the field outgrow it: the maximum now holds the
    // field, which can shrink with its pane and leave the bar its room.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aLoosePaneMaximumThatTheFieldOutgrowsLeavesRoomForTheBar() {
        setLazyField(lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 10)) {
            Modifier.heightIn(max = maxHeight)
        }
        val field = composeRule.onNodeWithTag("field")
        val bottom = composeRule.onNodeWithTag("bottom")
        field.performClick().assertIsFocused()
        val naturalHeight = field.fetchSemanticsNode().size.height
        val keyboardTop = showKeyboard(height = content.height - naturalHeight - dp(32))
        settleEditorReservation()
        bottom.assertIsNotDisplayed()
        assertEquals(naturalHeight, field.fetchSemanticsNode().size.height)

        val shown = barInEachFrameAfter { field.performTextInput(List(14) { "line" }.joinToString(separator = "\n")) }

        assertEquals("the bar comes back once: $shown", shown.sorted(), shown)
        assertFullyVisibleAboveKeyboard(bottom, keyboardTop)
        assertFullyVisibleAboveKeyboard(field.assertIsFocused(), keyboardTop)
        assertTrue(field.fetchSemanticsNode().size.height < naturalHeight)
    }

    // The same pane and the same field, which still fits: its height stays its own, and grows when the pane does.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun aLoosePaneMaximumThatTouchesTheFieldLetsItGrowWhenTheKeyboardCloses() {
        var lines by mutableStateOf(10)
        composeRule.setContent {
            LazyEditorScaffold(lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = lines)) {
                Modifier.heightIn(max = maxHeight)
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        val naturalHeight = field.fetchSemanticsNode().size.height
        showKeyboard(height = content.height - naturalHeight - dp(32))
        settleEditorReservation()
        assertEquals(naturalHeight, field.fetchSemanticsNode().size.height)

        showKeyboard(height = 0)
        composeRule.runOnIdle { lines = 12 }

        settleEditorReservation()
        assertTrue(field.fetchSemanticsNode().size.height > naturalHeight)
        composeRule.onNodeWithTag("bottom").assertIsDisplayed()
    }

    // Whether the bar is shown in each frame while the body settles after a change.
    private fun barInEachFrameAfter(change: () -> Unit): List<Boolean> {
        composeRule.mainClock.autoAdvance = false
        try {
            change()
            return List(12) {
                composeRule.mainClock.advanceTimeByFrame()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("bottom").isDisplayed()
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    // A size callback can reach the editor on the next frame, and the body shows the smaller pane before settling.
    private fun settleEditorReservation() {
        repeat(8) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
    }

    private fun setFieldSizedFromItsPane(margin: Dp) {
        setLazyField { Modifier.height(maxHeight - margin) }
    }

    private fun setLazyField(
        lineLimits: TextFieldLineLimits = TextFieldLineLimits.MultiLine(),
        fieldModifier: BoxWithConstraintsScope.() -> Modifier,
    ) {
        composeRule.setContent { LazyEditorScaffold(lineLimits = lineLimits, fieldModifier = fieldModifier) }
    }

    @Composable
    private fun LazyEditorScaffold(
        modifier: Modifier = Modifier,
        lineLimits: TextFieldLineLimits = TextFieldLineLimits.MultiLine(),
        fieldModifier: BoxWithConstraintsScope.() -> Modifier,
    ) {
        RisoTheme {
            RisoScaffold(
                scrollPanes = false,
                primaryPane = {
                    BoxWithConstraints(modifier = modifier) {
                        LazyColumn {
                            item {
                                RisoTextField(
                                    state = rememberTextFieldState(),
                                    modifier = fieldModifier().testTag("field"),
                                    lineLimits = lineLimits,
                                )
                            }
                        }
                    }
                },
                bottomBar = { Box(Modifier.fillMaxWidth().height(96.dp).testTag("bottom")) },
            )
        }
    }

    private fun dp(value: Int): Int = with(composeRule.density) { value.dp.roundToPx() }

    private fun assertFullyVisibleAboveKeyboard(node: SemanticsNodeInteraction, keyboardTop: Int) {
        node.assertIsDisplayed()
        val semantics = node.fetchSemanticsNode()
        val visible = semantics.boundsInRoot
        val top = semantics.positionInRoot.y
        val bottom = top + semantics.size.height
        assertEquals("the top is visible", top, visible.top, 0.5f)
        assertEquals("the bottom is visible", bottom, visible.bottom, 0.5f)
        assertTrue("the bottom is at $bottom and the keyboard starts at $keyboardTop", bottom <= keyboardTop)
    }

    private fun bottomOf(text: String): Int =
        composeRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.bottom.toInt()

    private fun bottomOfTag(tag: String): Int =
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.bottom.toInt()

    // Returns where the keyboard's top edge is, or the window's bottom edge without a keyboard.
    private fun showKeyboard(height: Int, navigationBar: Int = 0): Int {
        val view = content
        composeRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBar))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), height > 0)
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeRule.waitForIdle()
        return view.height - height
    }
}
