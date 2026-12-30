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

    // Changed to have composition look again, when nothing else it reads has changed.
    private var looks by mutableIntStateOf(0)

    // Tells the caller of an edit before it lands. It goes after the caller's own transformation, to see what that
    // one made of the edit. A move of the cursor alone isn't an edit.
    val report: InputTransformation = InputTransformation {
        val proposed = asCharSequence().toString()
        if (proposed != told) {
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
                told = value
            }

            // An undo or a redo skips the transformation, so the caller hasn't heard of this text. It may refuse it,
            // which changes nothing that composition reads.
            shown != told -> {
                told = shown
                onValueChange(shown)
                looks++
            }

            else -> {
                told = value
                field.edit {
                    val kept = selection
                    replace(start = 0, end = length, text = value)
                    selection = TextRange(
                        start = kept.start.coerceAtMost(maximumValue = length),
                        end = kept.end.coerceAtMost(maximumValue = length),
                    )
                }
            }
        }
    }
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
