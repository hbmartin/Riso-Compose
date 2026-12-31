package me.haroldmartin.riso

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * The heading of a section of rows, such as a group of settings or the items of one day. Accessibility services
 * announce it as a heading, so their users can jump from section to section.
 *
 * It starts where the text of a [RisoListItem] below it starts, and what comes first in any other full-width row:
 * [RisoSpacing.small] from the edge. The space above and below it is the parent's to give, for example with
 * `Arrangement.spacedBy`.
 *
 * @param text The heading, in [RisoTypography.subheading].
 * @param modifier The modifier applied to the heading.
 */
@Composable
public fun RisoSectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .semantics { heading() }
            // The room a row keeps at its edge, so the heading and the rows' text start together.
            .padding(horizontal = RisoTheme.borders.rowInset(spacing = RisoTheme.spacing)),
        color = RisoTheme.colors.content,
        style = RisoTheme.typography.subheading,
    )
}
