package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
 * The disclosure triangle: pointing toward the end when closed (right, or left in a right-to-left layout), down when
 * open.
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
    iconSize: Dp = RisoTheme.layout.disclosureSize,
    color: Color = RisoTheme.colors.content,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    RisoGlyph(
        glyph = if (expanded) RisoGlyphKind.DisclosureExpanded else RisoGlyphKind.DisclosureCollapsed,
        modifier = semanticsModifier.size(iconSize),
        color = color,
    )
}

/**
 * A full-width row that toggles disclosed content, led by a [RisoDisclosure]. Accessibility services hear whether it is
 * expanded or collapsed and can expand or collapse it directly. The row keeps the configured minimum touch target
 * height wherever the parent allows it. It keeps its triangle and its content [RisoSpacing.small] from its edges, which
 * leaves room for the focus ring. Vertical padding yields to text.
 *
 * @param expanded Whether the disclosed content is open.
 * @param onExpandedChange Called with the new state when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param enabled Whether the row can be toggled. A disabled row offers no expand or collapse action.
 * @param content The row's title content, placed after the triangle.
 */
@Composable
public fun RisoDisclosureRow(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val stateText = stringResource(if (expanded) R.string.riso_expanded else R.string.riso_collapsed)
    ControlRow(
        role = Role.Button,
        onClick = { onExpandedChange(!expanded) },
        state = {
            stateDescription = stateText
            when {
                !enabled -> Unit

                expanded -> collapse {
                    onExpandedChange(false)
                    true
                }

                else -> expand {
                    onExpandedChange(true)
                    true
                }
            }
        },
        mark = { RisoDisclosure(expanded = expanded, color = LocalContentColor.current) },
        modifier = modifier,
        enabled = enabled,
        verticalPadding = RisoTheme.spacing.small,
        content = content,
    )
}

/**
 * An opaque [RisoSurface] with a strong outline whose content is revealed through its [RisoDisclosureRow]. It uses
 * [RisoShapes.surface]. The caller owns the open state.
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
    RisoSurface(
        modifier = modifier.fillMaxWidth(),
        borderWidth = RisoTheme.borders.strong,
    ) {
        Column(
            modifier = Modifier.padding(RisoTheme.spacing.medium),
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
}

/**
 * A [RisoExpandableSection] that remembers its own open state, for purely presentational disclosure. The state survives
 * configuration changes and process recreation, and scrolling out of a lazy list.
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
    var isExpanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    RisoExpandableSection(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        modifier = modifier,
        title = title,
        content = content,
    )
}
