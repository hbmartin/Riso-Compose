package me.haroldmartin.riso

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/**
 * A message about the state of the whole screen that stays until that state changes, such as being offline or a failed
 * sync. The caller shows and hides it. Accessibility services announce the message when it changes, without
 * interrupting.
 *
 * To offer Undo after a change, use [RisoUndoBar].
 *
 * @param message What's going on, in a sentence.
 * @param modifier The modifier applied to the banner.
 * @param glyph An optional mark before the message, such as [RisoGlyphKind.Error]. It isn't announced, so the message
 * has to make sense without it.
 * @param actions What the user can do about it, usually a [RisoButton] such as "Try again". They move below the message
 * when there isn't room for both.
 */
@Composable
public fun RisoBanner(
    message: String,
    modifier: Modifier = Modifier,
    glyph: RisoGlyphKind? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    RisoSurface(modifier = modifier.fillMaxWidth()) {
        BarLayout(
            start = { if (glyph != null) RisoGlyph(glyph = glyph) },
            text = {
                Text(
                    text = message,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = RisoTheme.typography.body,
                )
            },
            actions = actions,
            modifier = Modifier.fillMaxWidth().padding(RisoTheme.spacing.smallMedium),
        )
    }
}
