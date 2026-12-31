package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign

/**
 * A bar of three to five [RisoTab]s for the main places of an app, below what they show. Pass it as a [RisoScaffold]'s
 * `bottomBar`, or put it below a scaffold to have it as wide as the window. A line separates it from the content.
 *
 * The tabs share the width of a single pane. The bar adds no room for the system's navigation bar.
 *
 * ```
 * RisoTabBar {
 *     Place.entries.forEach { place ->
 *         RisoTab(selected = place == current, onClick = { current = place }, icon = { PlaceIcon(place) }) {
 *             Text(place.title)
 *         }
 *     }
 * }
 * ```
 *
 * @param modifier The modifier applied to the bar.
 * @param content The tabs.
 */
@Composable
public fun RisoTabBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val spacing = RisoTheme.spacing.extraSmall
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(thickness = RisoTheme.borders.standard, color = RisoTheme.colors.outline)
        Row(
            modifier = Modifier
                .widthIn(max = RisoTheme.layout.singlePaneMaxWidth)
                .fillMaxWidth()
                .padding(spacing)
                .selectableGroup(),
            // Marks stay in line when a long label takes a second line.
            verticalAlignment = Alignment.Top,
            content = content,
        )
    }
}

/**
 * One place in a [RisoTabBar]: a mark above a short label. The selected tab's mark stands on a filled pill in the
 * color of the background, and its label is bold. Selecting a tab never changes its size, so [label] is composed twice
 * and one of the two is drawn. Keep state and effects out of it.
 *
 * @param selected Whether this is the place the app shows.
 * @param onClick Called when the tab is clicked.
 * @param icon The mark, drawn in the current content color. The label names the tab, so the mark needs no description.
 * @param modifier The modifier applied to the tab.
 * @param enabled Whether the tab can be clicked.
 * @param label The tab's name. Keep it to one short word: it wraps when a large text size leaves it too little room.
 * Give its `Text` an `autoSize` and one line to shrink it instead.
 */
@Composable
@Suppress("LongParameterList")
public fun RowScope.RisoTab(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
) {
    val color = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    Column(
        modifier = modifier
            .weight(1f)
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                if (!enabled) disabled()
            }
            .ringSpace(),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TabMark(isSelected = selected, enabled = enabled, icon = icon)
        CompositionLocalProvider(LocalContentColor provides color) {
            Box(contentAlignment = Alignment.TopCenter) {
                TabLabel(isBold = true, isShown = selected, label = label)
                TabLabel(isBold = false, isShown = !selected, label = label)
            }
        }
    }
}

@Composable
private fun TabMark(isSelected: Boolean, enabled: Boolean, icon: @Composable () -> Unit) {
    val colors = RisoTheme.colors
    val layout = RisoTheme.layout
    val color = if (enabled) colors.content else colors.disabled
    Box(
        modifier = Modifier
            .size(width = layout.tabMarkWidth, height = layout.tabMarkHeight)
            .then(if (isSelected) Modifier.background(color = color, shape = CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (isSelected) colors.background else color) {
            icon()
        }
    }
}

// One of a label's two weights. The one that isn't shown still takes its room, and nothing else.
@Composable
private fun TabLabel(isBold: Boolean, isShown: Boolean, label: @Composable () -> Unit) {
    val style = LocalTextStyle.current
        .merge(other = RisoTheme.typography.supporting)
        .copy(textAlign = TextAlign.Center, hyphens = Hyphens.Auto)
    Box(modifier = if (isShown) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}) {
        CompositionLocalProvider(
            LocalTextStyle provides if (isBold) style.copy(fontWeight = FontWeight.Bold) else style,
            content = label,
        )
    }
}
