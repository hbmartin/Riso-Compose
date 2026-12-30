package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/**
 * What a list or a pane shows while its content loads, centered in the space it's given. It's plain text: a spinner
 * would redraw the display over and over. Show it only for a wait of more than about a second, since showing and
 * replacing it costs two redraws.
 *
 * @param modifier The modifier applied to the whole space.
 * @param message What's happening. Accessibility services announce it when it changes, without interrupting.
 * @param supporting Optional text below the message, such as "120 of 400". Change it seldom, since each change redraws
 * the display.
 */
@Composable
public fun RisoLoadingState(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.riso_loading),
    supporting: String? = null,
) {
    StateMessage(
        message = message,
        supporting = supporting,
        modifier = modifier,
        messageModifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        glyph = RisoGlyphKind.Ellipsis,
    )
}
