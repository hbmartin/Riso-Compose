package me.haroldmartin.riso

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoTextFieldValueTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val field: SemanticsNodeInteraction get() = composeRule.onNode(hasSetTextAction())

    private fun shownText(): String =
        field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun selection(): TextRange? =
        field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.TextSelectionRange)

    @Test
    fun acceptedEditStaysAndIsReportedOnce() {
        var text by mutableStateOf("ab")
        val reports = mutableListOf<String>()
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    value = text,
                    onValueChange = {
                        reports += it
                        text = it
                    },
                    label = "Name",
                )
            }
        }
        assertEquals("ab", shownText())

        field.performTextInput("cd")

        assertEquals(listOf("abcd"), reports)
        assertEquals("abcd", shownText())
        assertEquals("abcd", text)
    }

    @Test
    fun refusedEditIsTakenBack() {
        val reports = mutableListOf<String>()
        composeRule.setContent {
            RisoTheme { RisoTextField(value = "ab", onValueChange = { reports += it }) }
        }

        field.performTextInput("c")
        assertEquals(listOf("abc"), reports)
        assertEquals("ab", shownText())

        // The same edit again is a new one to report, not one the caller has heard of.
        field.performTextInput("c")
        assertEquals(listOf("abc", "abc"), reports)
        assertEquals("ab", shownText())
    }

    @Test
    fun rewrittenEditShowsTheCallersTextWithTheCursorWhereItWas() {
        var text by mutableStateOf("")
        composeRule.setContent {
            RisoTheme { RisoTextField(value = text, onValueChange = { text = it.uppercase() }) }
        }

        field.performTextInput("abc")

        assertEquals("ABC", shownText())
        assertEquals(TextRange(3), selection())
    }

    @Test
    fun valueSetFromOutsideReplacesTheTextWithoutAReport() {
        var text by mutableStateOf("first")
        val reports = mutableListOf<String>()
        composeRule.setContent {
            RisoTheme { RisoTextField(value = text, onValueChange = { reports += it }) }
        }
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(5, 5, true) }

        composeRule.runOnIdle { text = "to" }

        assertEquals("to", shownText())
        assertEquals("the cursor goes no further than the text", TextRange(2), selection())
        assertEquals(emptyList<String>(), reports)
    }

    @Test
    fun movingTheCursorReportsNothing() {
        val reports = mutableListOf<String>()
        composeRule.setContent {
            RisoTheme { RisoTextField(value = "abc", onValueChange = { reports += it }) }
        }

        field.performSemanticsAction(SemanticsActions.SetSelection) { it(1, 2, true) }

        assertEquals(TextRange(1, 2), selection())
        assertEquals(emptyList<String>(), reports)
    }

    // Robolectric types a letter for Ctrl+Z, so the test undoes through the state the public overload keeps to itself.
    @Test
    fun undoIsReportedAndCanBeRefused() {
        var text by mutableStateOf("")
        var isAccepting by mutableStateOf(true)
        val reports = mutableListOf<String>()
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(
                    value = text,
                    onValueChange = {
                        reports += it
                        if (isAccepting) text = it
                    },
                )
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("abc")
        assertEquals("abc", text)

        // Undo changes the field without passing through the transformation that reports edits.
        composeRule.runOnIdle { controlled.field.undoState.undo() }
        composeRule.runOnIdle {
            assertEquals(listOf("abc", ""), reports)
            assertEquals("", text)
        }
        assertEquals("", shownText())

        // A redo the caller refuses is taken back like any other edit.
        composeRule.runOnIdle {
            isAccepting = false
            controlled.field.undoState.redo()
        }
        composeRule.runOnIdle { assertEquals(listOf("abc", "", "abc"), reports) }
        assertEquals("", shownText())
        // The steps that lead to the refused text go, or each undo would bring it up to be refused again.
        composeRule.runOnIdle {
            assertFalse(controlled.field.undoState.canUndo)
            assertFalse(controlled.field.undoState.canRedo)
        }
    }

    // Each letter is rewritten, so each edit's own step shows text the caller never took.
    @Test
    fun undoStepsThroughTheTextsTheCallerTookAfterItRewroteEachEdit() {
        var text by mutableStateOf("")
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(value = text, onValueChange = { text = it.uppercase() })
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("a")
        field.performTextInput("b")
        assertEquals("AB", shownText())
        assertEquals(TextRange(2), selection())

        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("A", shownText())
        composeRule.runOnIdle {
            assertEquals("A", text)
            controlled.field.undoState.undo()
        }
        assertEquals("", shownText())
        composeRule.runOnIdle {
            assertEquals("", text)
            assertFalse(controlled.field.undoState.canUndo)
            controlled.field.undoState.redo()
        }
        assertEquals("A", shownText())
        composeRule.runOnIdle { controlled.field.undoState.redo() }
        assertEquals("AB", shownText())
        composeRule.runOnIdle { assertEquals("AB", text) }
    }

    // Typing joins one undo step, so the refused letter shares a step with the digits before it.
    @Test
    fun undoAfterARefusedEditGoesBackPastTheTextBeforeIt() {
        var text by mutableStateOf("")
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(
                    value = text,
                    onValueChange = { proposed -> if (proposed.all(Char::isDigit)) text = proposed },
                )
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("1")
        field.performTextInput("2")
        field.performTextInput("x")
        assertEquals("12", shownText())
        assertEquals(TextRange(2), selection())

        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("", shownText())
        composeRule.runOnIdle {
            assertEquals("", text)
            controlled.field.undoState.redo()
        }
        assertEquals("12", shownText())
        composeRule.runOnIdle { assertEquals("12", text) }
    }

    // A refused edit that was a step of its own comes out of the history without a write, and stays behind as a redo.
    @Test
    fun redoOfARefusedEditIsRefusedAgainAndEndsTheHistory() {
        var text by mutableStateOf("")
        val reports = mutableListOf<String>()
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(
                    value = text,
                    onValueChange = { proposed ->
                        reports += proposed
                        if (proposed.all(Char::isDigit)) text = proposed
                    },
                )
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("x")
        assertEquals("", shownText())

        composeRule.runOnIdle {
            assertFalse(controlled.field.undoState.canUndo)
            controlled.field.undoState.redo()
        }
        assertEquals("", shownText())
        composeRule.runOnIdle {
            assertEquals(listOf("x", "x"), reports)
            assertFalse(controlled.field.undoState.canUndo)
            assertFalse(controlled.field.undoState.canRedo)
        }
    }

    @Test
    fun callersTransformationRunsBeforeTheReport() {
        var text by mutableStateOf("")
        val reports = mutableListOf<String>()
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    value = text,
                    onValueChange = {
                        reports += it
                        text = it
                    },
                    inputTransformation = InputTransformation.maxLength(2),
                )
            }
        }

        field.performTextInput("abc")
        assertEquals("an edit the transformation refuses is never reported", emptyList<String>(), reports)

        field.performTextInput("ab")
        assertEquals(listOf("ab"), reports)
        assertEquals("ab", shownText())
    }
}
