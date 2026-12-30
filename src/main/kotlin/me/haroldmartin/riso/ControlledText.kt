package me.haroldmartin.riso

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

// Keeps a TextFieldState in step with text its caller holds. An edit lands in the state as the user makes it, so the
// keyboard's composing text and the selection survive one the caller accepts. The caller hears of each edit before it
// lands, and its text wins afterwards: reconcile() unwinds an edit the caller refused or changed so undo history stays
// in terms of accepted values.
@Stable
@Suppress("AvoidVarsExceptWithDelegate")
internal class ControlledText(val field: TextFieldState, initial: String = field.text.toString()) {
    // The caller's newest callback.
    var onValueChange: (String) -> Unit = {}

    // The last text the caller knows of: the one it passed, or the one it was told about.
    private var told = field.text.toString()

    // The last text both the field and the caller agreed on, before any pending edit or undo/redo.
    private var settled = told

    // Pending user edits reported since the last reconciliation, and the selection before the first of them.
    private var pendingEdits = 0
    private var selectionBeforeEdit = field.selection

    // Whether the field changed via undo or redo and we are waiting for the caller's answer.
    private var isAwaitingUndoAnswer = false

    // True when a saved TextFieldState was restored with text different from the caller's initial value.
    private var isRestoredMismatch = told != initial

    // Changed to have composition look again, when nothing else it reads has changed.
    private var looks by mutableIntStateOf(0)

    // Tells the caller of an edit before it lands. It goes after the caller's own transformation, to see what that
    // one made of the edit. A move of the cursor alone isn't an edit.
    val report: InputTransformation = InputTransformation {
        val proposed = asCharSequence().toString()
        if (proposed != told) {
            if (pendingEdits == 0) selectionBeforeEdit = originalSelection
            pendingEdits++
            told = proposed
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
        when {
            shown == value -> {
                markSettled(value)
            }

            // An undo or a redo skips the transformation, so the caller hasn't heard of this text. It may refuse it,
            // which changes nothing that composition reads.
            shown != told -> {
                told = shown
                pendingEdits = 0
                isAwaitingUndoAnswer = true
                onValueChange(shown)
                looks++
            }

            else -> {
                applyCallerValue(value = value, shown = shown)
                markSettled(value)
            }
        }
    }

    private fun markSettled(value: String) {
        settled = value
        told = value
        pendingEdits = 0
        isAwaitingUndoAnswer = false
        isRestoredMismatch = false
    }

    private fun applyCallerValue(value: String, shown: String) {
        when {
            isRestoredMismatch -> {
                replaceField(value = value, targetSelection = TextRange(value.length))
                field.undoState.clearHistory()
            }

            pendingEdits > 0 -> {
                reconcilePendingEdit(value = value, shown = shown)
            }

            isAwaitingUndoAnswer -> {
                reconcileUndoOrRedo(value = value)
            }

            else -> {
                replaceField(value = value, targetSelection = field.selection.coercedTo(value.length))
            }
        }
    }

    private fun reconcilePendingEdit(value: String, shown: String) {
        val postEditSelection = field.selection
        unwindPendingEdits()
        if (field.text.toString() == value) {
            if (!field.undoState.canUndo) field.undoState.clearHistory()
            return
        }
        val targetSelection = when {
            value == settled -> {
                selectionBeforeEdit.coercedTo(value.length)
            }

            postEditSelection.collapsed && postEditSelection.end == shown.length && value.length > shown.length -> {
                TextRange(value.length)
            }

            else -> {
                postEditSelection.coercedTo(value.length)
            }
        }
        replaceField(value = value, targetSelection = targetSelection)
    }

    private fun unwindPendingEdits() {
        var remaining = pendingEdits
        while (remaining > 0 && field.undoState.canUndo && field.text.toString() != settled) {
            field.undoState.undo()
            remaining--
        }
    }

    private fun reconcileUndoOrRedo(value: String) {
        val postSelection = field.selection
        reverseUndoOrRedo()
        if (field.text.toString() != value) {
            replaceField(value = value, targetSelection = postSelection.coercedTo(value.length))
        }
    }

    private fun reverseUndoOrRedo() {
        val undo = field.undoState
        when {
            !undo.canUndo && undo.canRedo -> {
                undo.redo()
            }

            !undo.canRedo && undo.canUndo -> {
                undo.undo()
            }

            undo.canUndo && undo.canRedo -> {
                undo.undo()
                if (field.text.toString() != settled) {
                    undo.redo()
                    undo.redo()
                }
            }
        }
    }

    private fun replaceField(value: String, targetSelection: TextRange) {
        field.edit {
            replace(start = 0, end = length, text = value)
            selection = targetSelection
        }
    }
}

private fun TextRange.coercedTo(maxLength: Int): TextRange = TextRange(
    start = start.coerceAtMost(maximumValue = maxLength),
    end = end.coerceAtMost(maximumValue = maxLength),
)

// The state for a field that shows [value]. It brings its caller's composition back after every edit, to compare the
// edit with the value the caller passes then.
@Composable
internal fun rememberControlledText(value: String, onValueChange: (String) -> Unit): ControlledText {
    val field = rememberSaveable(saver = TextFieldState.Saver) { TextFieldState(initialText = value) }
    val controlled = remember(field) { ControlledText(field = field, initial = value) }
    controlled.shown()
    SideEffect {
        controlled.onValueChange = onValueChange
        controlled.reconcile(value = value)
    }
    return controlled
}
