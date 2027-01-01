@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer

/**
 * A destination in [RisoTabBar]. Selection and navigation belong to the app.
 *
 * @property label Localized name, announced even when only the icon fits.
 * @property icon Decorative icon drawn in the surrounding content color at the theme's glyph size.
 * @property enabled Whether this destination can be selected.
 */
@Suppress("BooleanPropertyNaming")
public data class RisoTab(
    public val label: String,
    public val icon: @Composable () -> Unit,
    public val enabled: Boolean = true,
) {
    init {
        require(label.isNotBlank()) { "A tab needs an accessible label" }
    }
}

/**
 * Equally wide destinations for main navigation. For choices within one screen use [RisoSegmentedControl].
 * All labels sit beside the icons, below them, or disappear together when any label no longer fits.
 * Allow at least one minimum touch target per tab. Apply system insets in the enclosing screen.
 *
 * @param tabs Destinations in reading order.
 * @param selectedIndex Index of the current destination.
 * @param onSelect Called with the index of the activated tab.
 * @param modifier Applied to the entire bar.
 */
@Composable
public fun RisoTabBar(
    tabs: List<RisoTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    require(selectedIndex in tabs.indices) { "The selected tab must be in the bar" }
    val measurer = rememberTextMeasurer()
    val style = RisoTheme.typography.supporting
    val depth = RisoTheme.borders.ringDepth()
    val gap = RisoTheme.spacing.extraSmall
    val glyph = RisoTheme.layout.glyphSize
    BoxWithConstraints(modifier = modifier.fillMaxWidth().selectableGroup()) {
        val widest = tabs.maxOf {
            measurer.measure(text = it.label, style = style, maxLines = 1, softWrap = false).size.width
        }
        val mode = with(LocalDensity.current) {
            val available = constraints.maxWidth / tabs.size - 2 * depth.roundToPx()
            when {
                widest + gap.roundToPx() + glyph.roundToPx() <= available -> TabMode.Inline
                widest <= available -> TabMode.Stacked
                else -> TabMode.Icon
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, tab ->
                TabCell(
                    tab = tab,
                    isSelected = index == selectedIndex,
                    mode = mode,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private enum class TabMode { Inline, Stacked, Icon }

@Composable
private fun TabCell(
    tab: RisoTab,
    isSelected: Boolean,
    mode: TabMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RisoTheme.colors
    val ink = if (tab.enabled) colors.content else colors.disabled
    val gap = RisoTheme.spacing.extraSmall
    val glyph = RisoTheme.layout.glyphSize
    Box(
        modifier = modifier
            .heightIn(min = RisoTheme.layout.minimumTouchTarget)
            .background(if (isSelected) ink else colors.background)
            .risoClickable(enabled = tab.enabled, role = Role.Tab, onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = tab.label
            }
            .ringSpace(),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (isSelected) colors.background else ink) {
            val icon = @Composable {
                Box(modifier = Modifier.size(glyph).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                    tab.icon()
                }
            }
            val label = @Composable {
                Text(
                    text = tab.label,
                    color = LocalContentColor.current,
                    modifier = Modifier.clearAndSetSemantics {},
                    style = RisoTheme.typography.supporting,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            when (mode) {
                TabMode.Icon -> icon()

                TabMode.Inline -> Row(
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icon()
                    label()
                }

                TabMode.Stacked -> Column(
                    verticalArrangement = Arrangement.spacedBy(gap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    icon()
                    label()
                }
            }
        }
    }
}
