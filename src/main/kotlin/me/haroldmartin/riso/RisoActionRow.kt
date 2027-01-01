package me.haroldmartin.riso

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/**
 * A full-width row that runs an action, such as opening a [RisoPickerDialog], marked with a [RisoGlyphKind.Ellipsis].
 * For a setting with a visible value, use [RisoValueRow].
 * Accessibility services hear a button with no expanded or collapsed state, so use it instead of a [RisoDisclosureRow]
 * for a row that opens a dialog or another screen. The row keeps the configured minimum touch target height wherever
 * the parent allows it. It keeps its mark and its content [RisoSpacing.small] from its edges, which leaves room for
 * the focus ring. Vertical padding yields to text.
 *
 * @param onClick Called when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param enabled Whether the row can be clicked.
 * @param markPosition Whether the ellipsis comes before the content or at the row's far end.
 * @param content The row's content, such as a label and the current value.
 */
@Composable
public fun RisoActionRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    markPosition: RisoMarkPosition = RisoMarkPosition.Start,
    content: @Composable RowScope.() -> Unit,
) {
    ControlRow(
        role = Role.Button,
        onClick = onClick,
        state = {},
        mark = { RisoGlyph(glyph = RisoGlyphKind.Ellipsis) },
        modifier = modifier,
        enabled = enabled,
        markPosition = markPosition,
        verticalPadding = RisoTheme.spacing.small,
        content = content,
    )
}
