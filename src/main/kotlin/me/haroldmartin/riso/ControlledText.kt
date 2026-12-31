package me.haroldmartin.riso

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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

    // Where that text stood in the undo history and what was selected there, when the field was looked at there.
    private var steppedFromPlace: Place? = null
    private var steppedFromSelection: TextRange? = null

    // Where the field stood when it was last looked at, and what was selected.
    private var lookedAt = place()
    private var lookedAtSelection = field.selection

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
                val isKnown = lookedAt.text == value
                steppedFrom = value
                steppedFromPlace = lookedAt.takeIf { isKnown }
                steppedFromSelection = lookedAtSelection.takeIf { isKnown }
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
        lookedAt = place()
        lookedAtSelection = field.selection
    }

    // Discards saved text, selection and undo history that belong to another value before the field is first read.
    fun reset(value: String) {
        field.edit {
            replace(start = 0, end = length, text = value)
            selection = TextRange(index = length)
        }
        field.undoState.clearHistory()
        told = value
        asked = Source.None
        steppedFrom = value
        steppedFromPlace = null
        steppedFromSelection = null
        lookedAt = place()
        lookedAtSelection = field.selection
    }

    // Shows the caller's text in place of the one it was told about and didn't take.
    private fun answer(source: Source, value: String) {
        when (source) {
            Source.Edit -> {
                replaceEdit(value = value)
            }

            // A step the caller refused is taken back, and the history stays. Taking it back brings the selection
            // of the edit it reverses, so the selection the user had goes back in. A step the caller answered with a
            // third text can't stay: the step back to the text it changed would bring that text up to be changed
            // again.
            Source.History -> {
                if (value == steppedFrom && hasSteppedBack()) {
                    steppedFromSelection?.let { kept -> field.edit { selection = kept } }
                } else {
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

    // Undoes the undo or the redo that the caller refused. The state doesn't say which of the two it was, so the
    // steps on both sides are looked at, and the field goes to the one that holds the caller's text. A text can stand
    // on both sides, as after a letter typed and taken out again. Then the field goes to the side that has steps
    // before it and after it as the place the step began had, and if that doesn't tell them apart either, the step
    // is taken for an undo.
    private fun hasSteppedBack(): Boolean {
        val ahead = likeness(isAhead = true)
        val behind = likeness(isAhead = false)
        val history = field.undoState
        when {
            ahead == Likeness.None && behind == Likeness.None -> return false
            behind > ahead -> history.undo()
            else -> history.redo()
        }
        return true
    }

    // Looks at the step after the field's place in the history, or at the one before it, and comes back.
    private fun likeness(isAhead: Boolean): Likeness {
        val history = field.undoState
        val hasStep = if (isAhead) history.canRedo else history.canUndo
        if (!hasStep) return Likeness.None
        if (isAhead) history.redo() else history.undo()
        val there = place()
        if (isAhead) history.undo() else history.redo()
        return when {
            there.text != steppedFrom -> Likeness.None
            there == steppedFromPlace -> Likeness.Place
            else -> Likeness.Text
        }
    }

    private fun place(): Place {
        val history = field.undoState
        return Place(text = field.text.toString(), hasEarlier = history.canUndo, hasLater = history.canRedo)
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

    // How much a place in the history is like the one a refused step began from, the least first.
    private enum class Likeness { None, Text, Place }

    // A text, and whether the undo history has steps before it and steps after it.
    private data class Place(val text: String, val hasEarlier: Boolean, val hasLater: Boolean)
}

// Where a selection in the text [from] goes in the text [to] that the caller answered an edit with. If moving its two
// ends independently would cross them over, collapse to the earlier of the two instead of flipping the selection.
private fun TextRange.moved(from: String, to: String): TextRange {
    val movedStart = start.moved(from = from, to = to)
    val movedEnd = end.moved(from = from, to = to)
    val isOriginalForward = start <= end
    val isMovedForward = movedStart <= movedEnd
    return if (isOriginalForward == isMovedForward) {
        TextRange(start = movedStart, end = movedEnd)
    } else {
        TextRange(index = minOf(a = movedStart, b = movedEnd))
    }
}

// A place stays as far from the end as it was while the text after it is the same, so the cursor stays after what
// the user typed when the caller put something before it, or took out a letter from before it. Otherwise it stays as
// far from the start, which write() holds to the text's length.
private fun Int.moved(from: String, to: String): Int {
    val after = from.length - this
    val isSameAfter = after in 0..to.length &&
        from.regionMatches(thisOffset = this, other = to, otherOffset = to.length - after, length = after)
    return if (isSameAfter) to.length - after else this
}

// Saves the field with its cursor, selection and undo history. If the caller comes back with another text,
// rememberControlledText() resets the restored state before the field is read so stale text and history are discarded.
private val ControlledTextSaver: Saver<ControlledText, Any> = Saver(
    save = { controlled -> with(TextFieldState.Saver) { save(controlled.field) } },
    restore = { saved -> TextFieldState.Saver.restore(saved)?.let(::ControlledText) },
)

// The state for a field that shows [value]. It brings its caller's composition back after every edit, to compare the
// edit with the value the caller passes then.
@Composable
internal fun rememberControlledText(value: String, onValueChange: (String) -> Unit): ControlledText {
    val restored = rememberSaveable(saver = ControlledTextSaver) {
        ControlledText(field = TextFieldState(initialText = value))
    }

    // Only a restored state is reset. Keyed by the value too, this would also throw away the undo history whenever the
    // caller rewrites an edit, which reconcile() answers without losing it.
    @Suppress("NoMissingRememberKeys")
    val controlled = remember(restored) {
        if (restored.field.text.toString() != value) restored.reset(value = value)
        restored
    }
    controlled.shown()
    SideEffect {
        controlled.onValueChange = onValueChange
        controlled.reconcile(value = value)
    }
    return controlled
}
