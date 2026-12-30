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

        // A redo the caller refuses is taken back like any other edit without polluting undo history.
        composeRule.runOnIdle {
            isAccepting = false
            controlled.field.undoState.redo()
        }
        composeRule.runOnIdle { assertEquals(listOf("abc", "", "abc"), reports) }
        assertEquals("", shownText())
        composeRule.runOnIdle {
            assertEquals("a refused redo leaves nothing to undo", false, controlled.field.undoState.canUndo)
            controlled.field.undoState.undo()
        }
        composeRule.runOnIdle { assertEquals(listOf("abc", "", "abc"), reports) }
        assertEquals("", shownText())
    }

    @Test
    fun undoAndRedoOnNormalizedTextMoveBetweenAcceptedValues() {
        var text by mutableStateOf("")
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(value = text, onValueChange = { text = it.uppercase() })
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }

        field.performTextInput("a")
        assertEquals("A", shownText())
        assertEquals("A", text)

        field.performTextInput("b")
        assertEquals("AB", shownText())
        assertEquals("AB", text)

        composeRule.runOnIdle { controlled.field.undoState.undo() }
        composeRule.runOnIdle { assertEquals("A", text) }
        assertEquals("A", shownText())

        composeRule.runOnIdle { controlled.field.undoState.undo() }
        composeRule.runOnIdle { assertEquals("", text) }
        assertEquals("", shownText())

        composeRule.runOnIdle { controlled.field.undoState.redo() }
        composeRule.runOnIdle { assertEquals("A", text) }
        assertEquals("A", shownText())

        composeRule.runOnIdle { controlled.field.undoState.redo() }
        composeRule.runOnIdle { assertEquals("AB", text) }
        assertEquals("AB", shownText())
    }

    @Test
    fun undoAfterRefusedEditRevertsPriorAcceptedTextInsteadOfLooping() {
        var text by mutableStateOf("")
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(
                    value = text,
                    onValueChange = { if (it.all(Char::isDigit)) text = it },
                )
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }

        field.performTextInput("12")
        assertEquals("12", shownText())

        field.performTextInput("x")
        assertEquals("12", shownText())

        composeRule.runOnIdle { controlled.field.undoState.undo() }
        composeRule.runOnIdle { assertEquals("", text) }
        assertEquals("", shownText())
    }

    @Test
    fun refusedMidStringEditKeepsTheCursorWhereItWas() {
        var text by mutableStateOf("1234")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    value = text,
                    onValueChange = { if (it.all(Char::isDigit)) text = it },
                )
            }
        }
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(1, 1, true) }

        field.performTextInput("a")

        assertEquals("1234", shownText())
        assertEquals("a refused insert in the middle must not advance the cursor", TextRange(1), selection())
    }

    @Test
    fun expandingRewriteAtEndAdvancesCursorToEnd() {
        var text by mutableStateOf("123")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    value = text,
                    onValueChange = { proposed ->
                        text = if (proposed.length > 3 && !proposed.contains('-')) {
                            proposed.take(3) + "-" + proposed.drop(3)
                        } else {
                            proposed
                        }
                    },
                )
            }
        }

        field.performTextInput("4")

        assertEquals("123-4", shownText())
        assertEquals(TextRange(5), selection())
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
