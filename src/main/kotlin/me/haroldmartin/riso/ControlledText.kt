package me.haroldmartin.riso

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

// Keeps a TextFieldState in step with text its caller holds. An edit lands in the state as the user makes it, so the
// keyboard's composing text and the selection survive one the caller accepts. The caller hears of each edit before it
// lands, and its text wins afterwards: reconcile() takes back an edit the caller refused or changed.
@Stable
@Suppress("AvoidVarsExceptWithDelegate")
internal class ControlledText(initial: String) {
    val field: TextFieldState = TextFieldState(initialText = initial)

    // The caller's newest callback.
    var onValueChange: (String) -> Unit = {}

    // The last text the caller knows of: the one it passed, or the one it was told about.
    private var told = initial

    // What brought the text the caller was last told about, until it has answered.
    private var asked: Source = Source.None

    // Changed to have composition look again, when nothing else it reads has changed.
    private var looks by mutableIntStateOf(0)

    // Tells the caller of an edit before it lands. It goes after the caller's own transformation, to see what that
    // one made of the edit. A move of the cursor alone isn't an edit.
    val report: InputTransformation = InputTransformation {
        val proposed = asCharSequence().toString()
        if (proposed != told) {
            told = proposed
            asked = Source.Edit(before = originalText.toString(), selection = originalSelection)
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
            is Source.Edit -> {
                replaceEdit(value = value, edit = source)
            }

            // The step back to a text the caller no longer takes would bring that text up again, so the steps go.
            Source.History -> {
                write(value = value, kept = field.selection)
                field.undoState.clearHistory()
            }

            // The caller changed its text by itself, which is a step of its own to undo.
            Source.None -> {
                write(value = value, kept = field.selection)
            }
        }
    }

    // Takes the user's edit out of the undo history before the caller's text goes in, so the history holds only texts
    // the caller took. With the edit left in, undo would stop at the text the caller changed, the caller would
    // change it again as a new step, and no undo would ever get past it. Typing joins one step, so taking the step
    // out can take earlier typing with it: writing the caller's whole text puts that back. A refused edit that was a
    // step of its own needs no writing, and stays behind as a redo for the caller to refuse again. Taking the step
    // out also puts the selection back as it was before the edit, so the edit's own goes in again either way: text
    // the user typed over would stay selected.
    private fun replaceEdit(value: String, edit: Source.Edit) {
        val kept = edit.selectionFor(proposal = field.text, cursor = field.selection, value = value)
        val history = field.undoState
        val hasStep = history.canUndo
        if (hasStep) history.undo()
        write(value = value, kept = kept)
        // The edit left no step to take out, so writing made one that leads back to the user's text.
        if (!hasStep) history.clearHistory()
    }

    // Leaves text that is already the caller's alone, so writing it makes no undo step.
    private fun write(value: String, kept: TextRange) {
        field.edit {
            if (asCharSequence().toString() != value) replace(start = 0, end = length, text = value)
            selection = TextRange(
                start = value.boundary(kept.start),
                end = value.boundary(kept.end),
            )
        }
    }

    private sealed interface Source {
        data object None : Source

        data object History : Source

        class Edit(private val before: String, private val selection: TextRange) : Source {
            fun selectionFor(proposal: CharSequence, cursor: TextRange, value: String): TextRange {
                // Refused typing must leave the insertion point alone, even when undo also removed earlier typing.
                // A replacement of selected text can normalize to the same text. Leave that replacement collapsed.
                return when {
                    value == before && (selection.collapsed || cursor.start != selection.max) -> selection

                    proposal.length == value.length -> cursor

                    else -> TextRange(
                        start = value.rewrittenOffset(proposal = proposal, offset = cursor.start),
                        end = value.rewrittenOffset(proposal = proposal, offset = cursor.end),
                    )
                }
            }
        }
    }
}

// Keep the distance from the end for a cursor in the unchanged suffix, including at the end of the rewrite.
private fun String.rewrittenOffset(proposal: CharSequence, offset: Int): Int {
    val remaining = proposal.length - offset
    val moved = length - remaining
    val hasSuffix = moved >= 0 && regionMatches(
        thisOffset = moved,
        other = proposal,
        otherOffset = offset,
        length = remaining,
    )
    return if (hasSuffix) moved else offset
}

// Clamping to the length alone can put the next insertion between the two halves of a supplementary character.
private fun String.boundary(offset: Int): Int {
    val index = offset.coerceAtMost(maximumValue = length)
    val isInsidePair = index in 1 until length && this[index - 1].isHighSurrogate() && this[index].isLowSurrogate()
    return if (isInsidePair) index + 1 else index
}

// The state for a field that shows [value]. It brings its caller's composition back after every edit, to compare the
// edit with the value the caller passes then.
@Composable
internal fun rememberControlledText(value: String, onValueChange: (String) -> Unit): ControlledText {
    val controlled = remember { ControlledText(initial = value) }
    controlled.shown()
    SideEffect {
        controlled.onValueChange = onValueChange
        controlled.reconcile(value = value)
    }
    return controlled
}
