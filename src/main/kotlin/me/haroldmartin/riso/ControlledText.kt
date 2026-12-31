package me.haroldmartin.riso

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

// Keeps a TextFieldState in step with text its caller holds. An edit lands in the state as the user makes it, so the
// keyboard's composing text and the selection survive one the caller accepts. The caller hears of each edit before it
// lands, and its text wins afterwards: reconcile() takes back an edit the caller refused or changed.
@Stable
@Suppress("AvoidVarsExceptWithDelegate")
internal class ControlledText(val field: TextFieldState) {
    // The caller's newest callback.
    var onValueChange: (String) -> Unit = {}

    // The last text the caller knows of: the one it passed, or the one it was told about.
    private var told = field.text.toString()

    // What brought the text the caller was last told about, until it has answered.
    private var asked = Source.None

    // The text an undo or a redo started from, which a caller that refuses the step still has.
    private var steppedFrom = told

    // Changed to have composition look again, when nothing else it reads has changed.
    private var looks by mutableIntStateOf(0)

    // Tells the caller of an edit before it lands. It goes after the caller's own transformation, to see what that
    // one made of the edit. A move of the cursor alone isn't an edit.
    val report: InputTransformation = InputTransformation {
        val proposed = asCharSequence().toString()
        if (proposed != told) {
            told = proposed
            asked = Source.Edit
            onValueChange(proposed)
        }
    }

    // The text in the field. Reading it in composition brings the composition back whenever there's something to
    // reconcile.
    fun shown(): String {
        looks
        return field.text.toString()
    }

    // Run after each composition, with the text the caller passed to it.
    fun reconcile(value: String) {
        val shown = field.text.toString()
        val answered = asked
        asked = Source.None
        when {
            shown == value -> {
                told = value
            }

            // An undo or a redo skips the transformation, so the caller hasn't heard of this text. It may refuse it,
            // which changes nothing that composition reads.
            shown != told -> {
                steppedFrom = told
                told = shown
                asked = Source.History
                onValueChange(shown)
                looks++
            }

            else -> {
                told = value
                answer(source = answered, value = value)
            }
        }
    }

    // Shows the caller's text in place of the one it was told about and didn't take.
    private fun answer(source: Source, value: String) {
        when (source) {
            Source.Edit -> {
                replaceEdit(value = value)
            }

            // A step the caller refused is taken back, and the history stays. One it answered with a third text
            // can't stay: the step back to the text it changed would bring that text up to be changed again.
            Source.History -> {
                if (value != steppedFrom || !hasSteppedBack(to = value)) {
                    write(value = value, selection = field.selection)
                    field.undoState.clearHistory()
                }
            }

            // The caller changed its text by itself, which is a step of its own to undo.
            Source.None -> {
                write(value = value, selection = field.selection)
            }
        }
    }

    // Takes the user's edit out of the undo history before the caller's text goes in, so the history holds only texts
    // the caller took. With the edit left in, undo would stop at the text the caller changed, the caller would
    // change it again as a new step, and no undo would ever get past it. Typing joins one step, so taking the step
    // out can take earlier typing with it: writing the caller's whole text puts that back. A refused edit that was a
    // step of its own needs no writing, and stays behind as a redo for the caller to refuse again.
    private fun replaceEdit(value: String) {
        val proposed = field.text.toString()
        val cursor = field.selection
        val history = field.undoState
        val hasStep = history.canUndo
        if (hasStep) history.undo()
        if (field.text.toString() == value) {
            // The step brought back the selection the edit started from, and what was selected is still there: the
            // caller refused to replace it, or put the same text in its place. The cursor goes after it either way.
            field.edit { selection = TextRange(index = selection.max) }
        } else {
            write(value = value, selection = cursor.moved(from = proposed, to = value))
        }
        // The edit left no step to take out, so writing made one that leads back to the user's text.
        if (!hasStep) history.clearHistory()
    }

    // Undoes the undo or the redo that the caller refused. The state doesn't say which of the two it was, so each is
    // tried, and the one that brings the caller's text is kept. At either end of the history only one can be tried.
    private fun hasSteppedBack(to: String): Boolean = hasRedone(to = to) || hasUndone(to = to)

    private fun hasRedone(to: String): Boolean {
        val history = field.undoState
        if (!history.canRedo) return false
        history.redo()
        val isThere = field.text.toString() == to
        if (!isThere) history.undo()
        return isThere
    }

    private fun hasUndone(to: String): Boolean {
        val history = field.undoState
        if (!history.canUndo) return false
        history.undo()
        val isThere = field.text.toString() == to
        if (!isThere) history.redo()
        return isThere
    }

    private fun write(value: String, selection: TextRange) {
        field.edit {
            replace(start = 0, end = length, text = value)
            this.selection = TextRange(
                start = selection.start.coerceAtMost(maximumValue = length),
                end = selection.end.coerceAtMost(maximumValue = length),
            )
        }
    }

    private enum class Source { None, Edit, History }
}

// Where a selection in the text [from] goes in the text [to] that the caller answered an edit with.
private fun TextRange.moved(from: String, to: String): TextRange =
    TextRange(start = start.moved(from = from, to = to), end = end.moved(from = from, to = to))

// A place stays as far from the end as it was while the text after it is the same, so the cursor stays after what
// the user typed when the caller put something before it, or took out a letter from before it. Otherwise it stays as
// far from the start, which write() holds to the text's length.
private fun Int.moved(from: String, to: String): Int {
    val after = from.length - this
    val isSameAfter = after in 0..to.length &&
        from.regionMatches(thisOffset = this, other = to, otherOffset = to.length - after, length = after)
    return if (isSameAfter) to.length - after else this
}

// Saves the field with its cursor, selection and undo history. The caller saves its own text, and reconcile() puts
// that one in if the two came back different.
private val ControlledTextSaver: Saver<ControlledText, Any> = Saver(
    save = { controlled -> with(TextFieldState.Saver) { save(controlled.field) } },
    restore = { saved -> TextFieldState.Saver.restore(saved)?.let(::ControlledText) },
)

// The state for a field that shows [value]. It brings its caller's composition back after every edit, to compare the
// edit with the value the caller passes then.
@Composable
internal fun rememberControlledText(value: String, onValueChange: (String) -> Unit): ControlledText {
    val controlled = rememberSaveable(saver = ControlledTextSaver) {
        ControlledText(field = TextFieldState(initialText = value))
    }
    controlled.shown()
    SideEffect {
        controlled.onValueChange = onValueChange
        controlled.reconcile(value = value)
    }
    return controlled
}
