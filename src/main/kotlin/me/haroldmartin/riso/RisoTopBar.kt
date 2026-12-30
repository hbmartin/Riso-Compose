package me.haroldmartin.riso

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

private const val MAX_TITLE_LINES = 2

/**
 * A screen's title with an optional Back button before it and actions after it. Pass it to [RisoScaffold]'s `topBar`.
 * It never scrolls or collapses, so turning a page redraws only the page. Accessibility services hear the title as a
 * heading. The actions move below the title when there isn't room for both, at a large text size for example.
 *
 * @param title The screen's title, in [RisoTypography.heading]. It shows at most two lines.
 * @param modifier The modifier applied to the bar.
 * @param onBack Called when the Back button is clicked, or `null` for no button.
 * @param actions The screen's actions, usually one or two [RisoIconButton]s or [RisoButton]s.
 */
@Composable
public fun RisoTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    BarLayout(
        start = {
            if (onBack != null) {
                RisoIconButton(onClick = onBack, contentDescription = stringResource(R.string.riso_back)) {
                    RisoGlyph(glyph = RisoGlyphKind.ArrowBack)
                }
            }
        },
        text = {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                overflow = TextOverflow.Ellipsis,
                maxLines = MAX_TITLE_LINES,
                style = RisoTheme.typography.heading,
            )
        },
        actions = actions,
        modifier = modifier.fillMaxWidth(),
    )
}
