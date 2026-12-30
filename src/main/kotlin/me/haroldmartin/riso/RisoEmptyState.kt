package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier

/**
 * What a list or a pane shows when it has nothing in it, centered in the space it's given. Say why it's empty and what
 * to do next: "No tasks due today" helps more than "No data".
 *
 * @param message Why there's nothing here, in [RisoTypography.subheading].
 * @param modifier The modifier applied to the whole space.
 * @param supporting Optional text below the message, such as how to add the first item.
 * @param glyph An optional mark above the message. It isn't announced.
 * @param action An optional way forward, usually a [RisoButton].
 */
@Composable
@NonRestartableComposable
public fun RisoEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    glyph: RisoGlyphKind? = null,
    action: (@Composable () -> Unit)? = null,
) {
    StateMessage(
        message = message,
        supporting = supporting,
        modifier = modifier,
        glyph = glyph,
        action = action,
    )
}
