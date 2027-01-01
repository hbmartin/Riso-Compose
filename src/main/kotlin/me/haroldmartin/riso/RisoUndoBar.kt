package me.haroldmartin.riso

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/**
 * Says what just changed and offers to undo it. Unlike a snackbar, it has no timeout: it stays until the caller removes
 * it, so there's no race to reach it and no redraw when time runs out. Pass it to [RisoScaffold]'s `bottomBar`.
 *
 * Show one at a time, for the latest change. Remove it when the user undoes or dismisses the change, makes another one
 * or leaves the screen.
 *
 * Use [RisoBanner] for messages with an acknowledgment or retry action.
 *
 * @param message What changed, such as "Task deleted".
 * @param onUndo Called when Undo is clicked. Reverse the change and remove the bar.
 * @param modifier The modifier applied to the bar.
 * @param onDismiss Called when the dismiss button is clicked, or `null` for no button.
 * @param undoLabel The Undo button's text.
 */
@Composable
public fun RisoUndoBar(
    message: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    undoLabel: String = stringResource(R.string.riso_undo),
) {
    RisoBanner(message = message, modifier = modifier) {
        RisoButton(onClick = onUndo, emphasis = RisoButtonEmphasis.Strong) { Text(undoLabel) }
        if (onDismiss != null) {
            RisoIconButton(onClick = onDismiss, contentDescription = stringResource(R.string.riso_dismiss)) {
                RisoGlyph(glyph = RisoGlyphKind.Close)
            }
        }
    }
}
