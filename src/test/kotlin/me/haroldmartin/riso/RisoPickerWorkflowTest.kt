package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// Two consumers of the public API. The caller owns the draft, validation and dismissal.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoPickerWorkflowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compactCalendarCommitsTheLastChoice() = chooseCalendar(compact, confirm = true)

    @Test
    fun cancellingCalendarDiscardsTheDraft() = chooseCalendar(Modifier, confirm = false)

    private fun chooseCalendar(size: Modifier, confirm: Boolean) {
        var committed = emptySet<Int>()
        composeRule.setContent {
            RisoTheme {
                var open by remember { mutableStateOf(true) }
                var draft by remember { mutableStateOf(committed) }
                val cancel = { open = false }
                if (open) {
                    RisoPickerDialog(
                        onDismissRequest = cancel,
                        modifier = size,
                        title = "Calendars",
                        primaryPane = {
                            LazyColumn(modifier = Modifier.testTag("calendars")) {
                                items(count = 50, key = { it }) { index ->
                                    RisoCheckboxRow(
                                        checked = index in draft,
                                        onCheckedChange = { checked ->
                                            draft = if (checked) draft + index else draft - index
                                        },
                                    ) {
                                        Column {
                                            Text("Calendar $index")
                                            Text("Account $index")
                                        }
                                    }
                                }
                            }
                        },
                        dismiss = RisoPickerAction("Cancel", cancel),
                        confirm = RisoPickerAction(
                            label = "Done",
                            onClick = {
                                committed = draft
                                open = false
                            },
                        ),
                    )
                }
            }
        }
        composeRule.onNodeWithTag("calendars").performScrollTo().performScrollToIndex(49)
        composeRule.onNodeWithText("Calendar 49").assertIsDisplayed().performClick().assertIsOn()
        composeRule.onNodeWithText(if (confirm) "Done" else "Cancel").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("calendars").assertDoesNotExist()
        assertEquals(if (confirm) setOf(49) else emptySet(), committed)
    }

    @Test
    fun compactPatternFormAllowsCorrection() = editPattern(compact)

    @Test
    fun patternFormAllowsCorrection() = editPattern(Modifier)

    private fun editPattern(size: Modifier) {
        var applied: String? = null
        composeRule.setContent {
            RisoTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    var open by remember { mutableStateOf(false) }
                    RisoButton(onClick = { open = true }) { Text("Choose pattern") }
                    if (open) {
                        val state = rememberTextFieldState()
                        var rejected by remember { mutableStateOf<String?>(null) }
                        val error = rejected == state.text.toString()
                        val cancel = { open = false }
                        RisoPickerDialog(
                            onDismissRequest = cancel,
                            modifier = size,
                            title = "Patterns",
                            primaryPane = {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                    repeat(30) { Text("Preset $it") }
                                    RisoTextField(
                                        state = state,
                                        label = "Custom",
                                        isError = error,
                                        supportingText = if (error) "Invalid pattern" else null,
                                        modifier = Modifier.testTag("input"),
                                    )
                                    RisoButton(onClick = {
                                        val value = state.text.toString()
                                        if (value == "valid") {
                                            applied = value
                                            open = false
                                        } else {
                                            rejected = value
                                        }
                                    }) { Text("Apply") }
                                }
                            },
                            dismiss = RisoPickerAction("Cancel", cancel),
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("Choose pattern").performClick()
        val input = composeRule.onNodeWithTag("input")
        input.performScrollTo().assertIsDisplayed().performTextReplacement("bad")
        composeRule.onNodeWithText("Apply").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("Invalid pattern", input.fetchSemanticsNode().config[SemanticsProperties.Error])
        input.performScrollTo().performTextReplacement("valid")
        assertFalse(SemanticsProperties.Error in input.fetchSemanticsNode().config)
        composeRule.onNodeWithText("Apply").performScrollTo().assertIsDisplayed().performClick()
        input.assertDoesNotExist()
        assertEquals("valid", applied)
    }

    private val compact = Modifier.size(200.dp, 160.dp)

    @Test
    fun clearingAPagedCalendarCommitsTheEmptyDraft() = clearPagedCalendar(confirm = true)

    @Test
    fun cancellingAPagedCalendarDiscardsTheClearedDraft() = clearPagedCalendar(confirm = false)

    private fun clearPagedCalendar(confirm: Boolean) {
        var committed = setOf(0)
        val list = RisoPagedListState()
        composeRule.setContent {
            RisoTheme {
                var open by remember { mutableStateOf(true) }
                var draft by remember { mutableStateOf(committed) }
                val cancel = { open = false }
                if (open) {
                    RisoPickerDialog(
                        onDismissRequest = cancel,
                        modifier = compact,
                        title = "Calendars",
                        primaryPane = {
                            RisoPagedColumn(
                                items = (0..49).toList(),
                                itemKey = { it },
                                modifier = Modifier.testTag("pagedCalendars"),
                                state = list,
                            ) { index ->
                                RisoCheckboxRow(
                                    checked = index in draft,
                                    onCheckedChange = { checked -> draft = if (checked) draft + index else draft - index },
                                    modifier = Modifier.height(60.dp),
                                ) {
                                    Text("Calendar $index")
                                }
                            }
                        },
                        auxiliary = RisoPickerAction(
                            label = "Clear selection",
                            onClick = { draft = emptySet() },
                            enabled = draft.isNotEmpty(),
                        ),
                        dismiss = RisoPickerAction("Cancel", cancel),
                        confirm = RisoPickerAction("Done", {
                            committed = draft
                            open = false
                        }),
                        minimumPaneHeight = 124.dp,
                    )
                }
            }
        }
        composeRule.onNodeWithText("Calendar 0").performScrollTo().assertIsOn()
        composeRule.onNodeWithContentDescription("Next page").performScrollTo().performClick()
        composeRule.onNodeWithText("Calendar 1").performScrollTo().performClick().assertIsOn()
        val clear = composeRule.onNodeWithText("Clear selection").performScrollTo()
        val clearBounds = clear.fetchSemanticsNode().boundsInRoot
        val position = list.position

        clear.performClick().assertIsNotEnabled()

        assertEquals("a disabled action keeps its place", clearBounds, clear.fetchSemanticsNode().boundsInRoot)
        assertEquals(position, list.position)
        composeRule.onNodeWithText(if (confirm) "Done" else "Cancel").performScrollTo().performClick()
        composeRule.onNodeWithTag("pagedCalendars").assertDoesNotExist()
        assertEquals(if (confirm) emptySet<Int>() else setOf(0), committed)
    }

    @Test
    fun threeLongActionsStayReachableAtLargeTextSize() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
                RisoTheme {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        modifier = compact,
                        title = "Kalender auswählen",
                        primaryPane = {
                            RisoPagedColumn(items = listOf(0, 1, 2), itemKey = { it }) { index ->
                                Text(text = "Kalender $index", modifier = Modifier.height(80.dp))
                            }
                        },
                        auxiliary = RisoPickerAction("Auswahl zurücksetzen", {}, enabled = false),
                        dismiss = RisoPickerAction("Abbrechen", {}),
                        confirm = RisoPickerAction("Auswahl übernehmen", {}),
                        minimumPaneHeight = 160.dp,
                    )
                }
            }
        }
        composeRule.onNodeWithText("Kalender 0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next page").performScrollTo().performClick()
        composeRule.onNodeWithText("Kalender 1").performScrollTo().assertIsDisplayed()
        for (label in listOf("Auswahl zurücksetzen", "Abbrechen", "Auswahl übernehmen")) {
            composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }
    }

    // Disabling the focused button would leave keyboard focus nowhere.
    @Test
    fun clearHandsFocusToTheNextActionWhenItDisablesItself() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            RisoTheme {
                var isCleared by remember { mutableStateOf(false) }
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Due date",
                    primaryPane = { input = LocalInputModeManager.current },
                    auxiliary = RisoPickerAction("Clear", { isCleared = true }, enabled = !isCleared),
                    dismiss = RisoPickerAction("Cancel", {}),
                )
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }

        composeRule.onNodeWithText("Clear").requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }

        composeRule.onNodeWithText("Cancel").assertIsFocused()
    }

    @Test
    fun aPaneHeightHasToBeARealSize() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            composeRule.setContent {
                RisoTheme {
                    RisoPickerDialog(
                        onDismissRequest = {},
                        title = "Due date",
                        primaryPane = {},
                        minimumPaneHeight = Dp.Infinity,
                    )
                }
            }
        }
        assertTrue(error.message.orEmpty().contains("minimumPaneHeight"))
    }
}
