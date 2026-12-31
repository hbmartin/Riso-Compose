package me.haroldmartin.riso

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    // Undoing the edit brings the selection back with the letter, and the caller's text is the same as that.
    @Test
    fun typingOverASelectionTheCallerPutsBackLeavesTheCursorAfterIt() {
        var text by mutableStateOf("A")
        composeRule.setContent {
            RisoTheme { RisoTextField(value = text, onValueChange = { text = it.uppercase() }) }
        }
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(0, 1, true) }

        field.performTextInput("a")

        assertEquals("A", shownText())
        assertEquals(TextRange(1), selection())
    }

    @Test
    fun refusedEditInTheMiddleLeavesTheCursorWhereItWas() {
        composeRule.setContent {
            RisoTheme { RisoTextField(value = "1234", onValueChange = {}) }
        }
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(2, 2, true) }

        field.performTextInput("x")

        assertEquals("1234", shownText())
        assertEquals(TextRange(2), selection())
    }

    // The refused letter shares an undo step with the digit before it, so the caller's whole text is written again.
    @Test
    fun refusedEditAfterAnAcceptedOneLeavesTheCursorAfterTheAcceptedOne() {
        var text by mutableStateOf("ab")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(value = text, onValueChange = { proposed -> if ('x' !in proposed) text = proposed })
            }
        }
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(1, 1, true) }

        field.performTextInput("1")
        field.performTextInput("x")

        assertEquals("a1b", shownText())
        assertEquals(TextRange(2), selection())
    }

    @Test
    fun textTheCallerAddsBeforeTheCursorMovesTheCursorWithIt() {
        var text by mutableStateOf("123")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    value = text,
                    onValueChange = { proposed ->
                        val digits = proposed.filter(Char::isDigit)
                        text = if (digits.length > 3) "${digits.take(3)}-${digits.drop(3)}" else digits
                    },
                )
            }
        }

        field.performTextInput("4")

        assertEquals("123-4", shownText())
        assertEquals(TextRange(5), selection())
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

        // A redo the caller refuses isn't taken, and is still there to ask for again.
        composeRule.runOnIdle {
            isAccepting = false
            controlled.field.undoState.redo()
        }
        composeRule.runOnIdle { assertEquals(listOf("abc", "", "abc"), reports) }
        assertEquals("", shownText())
        composeRule.runOnIdle {
            assertFalse(controlled.field.undoState.canUndo)
            assertTrue(controlled.field.undoState.canRedo)
            isAccepting = true
            controlled.field.undoState.redo()
        }
        assertEquals("abc", shownText())
        composeRule.runOnIdle { assertEquals("abc", text) }
    }

    // The two letters go in at different places, so each is an undo step of its own.
    @Test
    fun undoTheCallerRefusesIsNotTakenAndKeepsTheHistory() {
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
        field.performTextInput("a")
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(0, 0, true) }
        field.performTextInput("b")
        assertEquals("ba", shownText())

        composeRule.runOnIdle {
            isAccepting = false
            controlled.field.undoState.undo()
        }
        assertEquals("ba", shownText())
        composeRule.runOnIdle {
            assertEquals(listOf("a", "ba", "a"), reports)
            assertTrue(controlled.field.undoState.canUndo)
            assertFalse(controlled.field.undoState.canRedo)
            isAccepting = true
            controlled.field.undoState.undo()
        }
        assertEquals("a", shownText())
        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("", shownText())
        composeRule.runOnIdle { assertEquals("", text) }
    }

    // Going back to the text before the step would bring up the text the caller changed, for it to change again.
    @Test
    fun undoTheCallerAnswersWithAnotherTextEndsTheHistory() {
        var text by mutableStateOf("")
        var isShouting by mutableStateOf(false)
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(
                    value = text,
                    onValueChange = { text = if (isShouting) it.uppercase() else it },
                )
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("a")
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(0, 0, true) }
        field.performTextInput("b")

        composeRule.runOnIdle {
            isShouting = true
            controlled.field.undoState.undo()
        }
        assertEquals("A", shownText())
        composeRule.runOnIdle {
            assertEquals("A", text)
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

    // "a", "ab" and "a" again. The texts on both sides of the refused one are the same, so the text alone doesn't
    // say which way to step back. The first of them has nothing to undo, and the last has.
    @Test
    fun redoTheCallerRefusesGoesBackToTheStartWhenTheNextStepHoldsTheSameText() {
        var text by mutableStateOf("a")
        var isAccepting by mutableStateOf(true)
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(value = text, onValueChange = { if (isAccepting) text = it })
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("b")
        assertEquals("ab", shownText())
        field.performTextReplacement("a")
        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("ab", shownText())
        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("a", shownText())

        composeRule.runOnIdle {
            assertFalse(controlled.field.undoState.canUndo)
            isAccepting = false
            controlled.field.undoState.redo()
        }
        assertEquals("a", shownText())
        composeRule.runOnIdle {
            assertFalse("it is back at the first text", controlled.field.undoState.canUndo)
            assertTrue(controlled.field.undoState.canRedo)
            isAccepting = true
            controlled.field.undoState.redo()
        }
        assertEquals("ab", shownText())
        composeRule.runOnIdle { controlled.field.undoState.redo() }
        assertEquals("a", shownText())
        composeRule.runOnIdle { assertFalse(controlled.field.undoState.canRedo) }
    }

    // "", "a", "ba" and "a" again. The first "a" has steps on both sides of it, and the last has none after it.
    @Test
    fun redoTheCallerRefusesGoesBackToTheMiddleWhenTheLastStepHoldsTheSameText() {
        var text by mutableStateOf("")
        var isAccepting by mutableStateOf(true)
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(value = text, onValueChange = { if (isAccepting) text = it })
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("a")
        // Not where the first letter ended, so the second is a step of its own.
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(0, 0, true) }
        field.performTextInput("b")
        assertEquals("ba", shownText())
        field.performTextReplacement("a")
        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("ba", shownText())
        composeRule.runOnIdle { controlled.field.undoState.undo() }
        assertEquals("a", shownText())

        composeRule.runOnIdle {
            isAccepting = false
            controlled.field.undoState.redo()
        }
        assertEquals("a", shownText())
        composeRule.runOnIdle {
            isAccepting = true
            controlled.field.undoState.undo()
        }
        assertEquals("the step before the first \"a\"", "", shownText())
    }

    // Taking a step back brings the selection of the edit it reverses: here the "A" that the refused "a" replaced.
    // A step that isn't taken leaves the cursor where the user has put it since.
    @Test
    fun redoTheCallerRefusesLeavesTheCursorWhereTheUserPutIt() {
        var text by mutableStateOf("AB")
        lateinit var controlled: ControlledText
        composeRule.setContent {
            RisoTheme {
                controlled = rememberControlledText(value = text, onValueChange = { text = it.uppercase() })
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(0, 1, true) }
        field.performTextInput("a")
        assertEquals("AB", shownText())
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(2, 2, true) }

        composeRule.runOnIdle { controlled.field.undoState.redo() }
        assertEquals("AB", shownText())
        assertEquals(TextRange(2), selection())
        composeRule.runOnIdle { assertTrue(controlled.field.undoState.canRedo) }
        field.performTextInput("c")
        assertEquals("ABC", shownText())
    }

    // A refused edit that was a step of its own comes out of the history without a write, and stays behind as a redo.
    @Test
    fun redoOfARefusedEditIsRefusedAgainAndKeepsTheHistory() {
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
        field.performTextInput("1")
        // Not where the digit ended, so the letter doesn't join the digit's step.
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(0, 0, true) }
        field.performTextInput("x")
        assertEquals("1", shownText())
        assertEquals(TextRange(0), selection())

        composeRule.runOnIdle { controlled.field.undoState.redo() }
        assertEquals("1", shownText())
        composeRule.runOnIdle {
            assertEquals(listOf("1", "x1", "x1"), reports)
            assertTrue(controlled.field.undoState.canUndo)
            controlled.field.undoState.undo()
        }
        assertEquals("", shownText())
        composeRule.runOnIdle { assertEquals("", text) }
    }

    @Test
    fun cursorSelectionAndUndoComeBackWithSavedState() {
        var text by mutableStateOf("")
        lateinit var controlled: ControlledText
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            RisoTheme {
                controlled = rememberControlledText(value = text, onValueChange = { text = it })
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("abcd")
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(1, 3, true) }
        val before = composeRule.runOnIdle { controlled }

        restoration.emulateSavedInstanceStateRestore()

        assertEquals("abcd", shownText())
        assertEquals(TextRange(1, 3), selection())
        composeRule.runOnIdle {
            assertTrue("the state is a new one, made from what was saved", controlled !== before)
            assertTrue(controlled.field.undoState.canUndo)
            controlled.field.undoState.undo()
        }
        assertEquals("", shownText())
        composeRule.runOnIdle { assertEquals("", text) }
    }

    // A caller that only remembers its text comes back with the first one, and the field resets to it before the first
    // read so stale text never flashes and old undo history cannot resurrect it.
    @Test
    fun savedTextGivesWayToTheValueTheCallerComesBackWith() {
        val reports = mutableListOf<String>()
        val seenAfterRestore = mutableListOf<String>()
        var before: ControlledText? = null
        lateinit var controlled: ControlledText
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            RisoTheme {
                var text by remember { mutableStateOf("") }
                controlled = rememberControlledText(
                    value = text,
                    onValueChange = {
                        reports += it
                        text = it
                    },
                )
                if (before != null && controlled !== before) seenAfterRestore += controlled.field.text.toString()
                RisoTextField(state = controlled.field, inputTransformation = controlled.report)
            }
        }
        field.performTextInput("abc")
        before = composeRule.runOnIdle { controlled }

        restoration.emulateSavedInstanceStateRestore()

        assertEquals("", shownText())
        assertEquals(listOf("abc"), reports)
        assertTrue("restoration did not compose a new state", seenAfterRestore.isNotEmpty())
        assertTrue("stale text flashed during restoration: $seenAfterRestore", seenAfterRestore.all { it.isEmpty() })
        composeRule.runOnIdle {
            assertFalse(controlled.field.undoState.canUndo)
            assertFalse(controlled.field.undoState.canRedo)
            controlled.field.undoState.undo()
        }
        assertEquals("", shownText())
        assertEquals(listOf("abc"), reports)
    }

    // A custom InputTransformation that leaves a range selected must not end up inverted when the caller shortens the
    // text before the matching suffix.
    @Test
    fun nonCollapsedSelectionDoesNotInvertWhenCallerShortensPrefix() {
        var text by mutableStateOf("")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    value = text,
                    onValueChange = { proposed -> text = if (proposed.startsWith("ab")) "Xef" else proposed },
                    inputTransformation = InputTransformation {
                        replace(start = 0, end = length, text = "abcdef")
                        selection = TextRange(start = 2, end = 4)
                    },
                )
            }
        }

        field.performTextInput("z")

        assertEquals("Xef", shownText())
        val moved = checkNotNull(selection())
        assertFalse("selection inverted: $moved", moved.reversed)
        assertEquals(TextRange(1), moved)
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
