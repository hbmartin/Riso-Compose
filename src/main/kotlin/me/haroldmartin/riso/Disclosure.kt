package me.haroldmartin.riso

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp

/**
 * The disclosure triangle: pointing right when closed, down when open.
 *
 * @param expanded Whether the disclosed content is open.
 * @param modifier The modifier applied to the triangle.
 * @param iconSize The size of the triangle.
 * @param color The fill color of the triangle.
 * @param contentDescription Describes the triangle to accessibility services, or `null` when the surrounding row
 * already does.
 */
@Composable
public fun RisoDisclosure(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = RisoTheme.spacing.medium,
    color: Color = RisoTheme.colors.content,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    RisoGlyph(
        glyph = if (expanded) RisoGlyphs.DisclosureExpanded else RisoGlyphs.DisclosureCollapsed,
        modifier = semanticsModifier.size(iconSize),
        color = color,
    )
}

/**
 * A full-width row that toggles disclosed content, led by a [RisoDisclosure]. Accessibility services hear whether it is
 * expanded or collapsed and can expand or collapse it directly.
 *
 * @param expanded Whether the disclosed content is open.
 * @param onExpandedChange Called with the new state when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param content The row's title content, placed after the triangle.
 */
@Composable
public fun RisoDisclosureRow(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val stateText = stringResource(if (expanded) R.string.riso_expanded else R.string.riso_collapsed)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .risoClickable(role = Role.Button) { onExpandedChange(!expanded) }
            .semantics {
                stateDescription = stateText
                if (expanded) {
                    collapse {
                        onExpandedChange(false)
                        true
                    }
                } else {
                    expand {
                        onExpandedChange(true)
                        true
                    }
                }
            }
            .padding(vertical = RisoTheme.spacing.small),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoDisclosure(expanded = expanded)
        content()
    }
}

/**
 * An outlined section whose content is revealed through its [RisoDisclosureRow]. The caller owns the open state.
 *
 * @param expanded Whether the content is shown.
 * @param onExpandedChange Called with the new state when the title row is clicked.
 * @param title The title content of the disclosure row.
 * @param modifier The modifier applied to the section.
 * @param content The content shown while [expanded] is true.
 */
@Composable
public fun RisoExpandableSection(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    title: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(RisoTheme.borders.strong, RisoTheme.colors.outline)
            .padding(RisoTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoDisclosureRow(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            content = title,
        )
        if (expanded) {
            Column(
                modifier = Modifier.padding(start = RisoTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                content = content,
            )
        }
    }
}

/**
 * An outlined section that remembers its own open state, for purely presentational disclosure.
 *
 * @param title The title content of the disclosure row.
 * @param modifier The modifier applied to the section.
 * @param initiallyExpanded Whether the content starts open.
 * @param content The content shown while the section is open.
 */
@Composable
public fun RisoExpandableSection(
    title: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var isExpanded by remember { mutableStateOf(initiallyExpanded) }
    RisoExpandableSection(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        modifier = modifier,
        title = title,
        content = content,
    )
}
