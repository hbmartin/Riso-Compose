package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                        title = { Text("Calendars") },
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
                        dismissButton = { RisoButton(onClick = cancel) { Text("Cancel") } },
                        confirmButton = {
                            RisoButton(onClick = {
                                committed = draft
                                open = false
                            }) { Text("Done") }
                        },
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
                            title = { Text("Patterns") },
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
                            dismissButton = { RisoButton(onClick = cancel) { Text("Cancel") } },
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
}
