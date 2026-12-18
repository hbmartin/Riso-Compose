// The palette and the choice type only exist to feed the chooser in this file.
@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints

/**
 * Riso's nine fixed, named palette colors.
 *
 * @property color The color value.
 * @property labelResource The localized name of the color.
 */
@Suppress("MagicNumber")
public enum class RisoPaletteColor(public val color: Color, @StringRes internal val labelResource: Int) {
    /** The red palette color. */
    Red(Color(0xFFEF5350), R.string.riso_color_red),

    /** The pink palette color. */
    Pink(Color(0xFFBA68C8), R.string.riso_color_pink),

    /** The purple palette color. */
    Purple(Color(0xFF673AB7), R.string.riso_color_purple),

    /** The cyan palette color. */
    Cyan(Color(0xFF00ACC1), R.string.riso_color_cyan),

    /** The green palette color. */
    Green(Color(0xFF4CAF50), R.string.riso_color_green),

    /** The yellow palette color. */
    Yellow(Color(0xFFFFEB3B), R.string.riso_color_yellow),

    /** The blue gray palette color. */
    BlueGray(Color(0xFF546E7A), R.string.riso_color_blue_gray),

    /** The near-black palette color. */
    Black(Color(0xFF212121), R.string.riso_color_black),

    /** The white palette color. */
    White(Color(0xFFFFFFFF), R.string.riso_color_white),
    ;

    /** Operations over the whole palette. */
    public companion object {
        /**
         * Picks a palette color at random, skipping the colors in [except].
         *
         * @param except Colors that must not be picked.
         * @return A palette color that is not in [except].
         * @throws IllegalArgumentException If [except] contains every palette color.
         */
        public fun random(except: Set<RisoPaletteColor> = emptySet()): RisoPaletteColor {
            val candidates = entries.filterNot { color -> color in except }
            require(candidates.isNotEmpty()) { "except must leave at least one palette color to pick from" }
            return candidates.random()
        }
    }
}

/** What a user picks in [RisoColorChooser]: a specific palette color or [Random]. */
public sealed interface RisoColorChoice {
    /**
     * A specific palette color.
     *
     * @property value The chosen color.
     */
    public data class Palette(val value: RisoPaletteColor) : RisoColorChoice

    /** Defers picking a palette color until the caller needs one, for example with [RisoPaletteColor.random]. */
    public data object Random : RisoColorChoice
}

/**
 * Returns the localized name of this palette color.
 *
 * @return The color's name in the current locale.
 */
@Composable
@ReadOnlyComposable
public fun RisoPaletteColor.displayName(): String = stringResource(labelResource)

/**
 * A wrapping grid of palette swatches, plus an optional Random swatch. The selected swatch shows a check and a strong
 * accent outline. Given less height than its rows need, the grid scrolls, so every choice stays reachable.
 *
 * @param selection The current choice, or `null` when nothing is selected.
 * @param onSelectionChange Called with the choice the user clicks.
 * @param modifier The modifier applied to the grid.
 * @param enabled Whether swatches can be clicked.
 * @param showRandom Whether to offer the [RisoColorChoice.Random] swatch.
 */
@Composable
public fun RisoColorChooser(
    selection: RisoColorChoice?,
    onSelectionChange: (RisoColorChoice) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showRandom: Boolean = true,
) {
    FlowRow(
        modifier = modifier
            .scrollWithinBoundedHeight(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoPaletteColor.entries.forEach { paletteColor ->
            ColorSwatch(
                color = paletteColor.color,
                description = paletteColor.displayName(),
                selected = selection == RisoColorChoice.Palette(paletteColor),
                enabled = enabled,
                onClick = { onSelectionChange(RisoColorChoice.Palette(paletteColor)) },
            )
        }
        if (showRandom) {
            RandomSwatch(
                selected = selection == RisoColorChoice.Random,
                enabled = enabled,
                onClick = { onSelectionChange(RisoColorChoice.Random) },
            )
        }
    }
}

@Composable
private fun ColorSwatch(color: Color, description: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val outline = when {
        !enabled -> RisoTheme.colors.disabled
        selected -> RisoTheme.colors.accent
        else -> RisoTheme.colors.outline
    }
    val borderWidth = if (selected) RisoTheme.borders.strong else RisoTheme.borders.standard
    val shape = RisoTheme.shapes.control
    Box(
        modifier = Modifier
            .size(RisoTheme.layout.minimumTouchTarget)
            .risoClickable(
                enabled = enabled,
                role = Role.RadioButton,
                indication = rememberRisoFocusIndication(shape = shape, outlined = true, fill = color),
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                this.selected = selected
                if (!enabled) disabled()
            }
            .clip(shape)
            .background(color)
            .border(borderWidth, outline, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) SelectedCheckmark(checkColorFor(color))
    }
}

@Composable
private fun RandomSwatch(selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.riso_random)
    val outline = when {
        !enabled -> RisoTheme.colors.disabled
        selected -> RisoTheme.colors.accent
        else -> RisoTheme.colors.outline
    }
    val borderWidth = if (selected) RisoTheme.borders.strong else RisoTheme.borders.standard
    val shape = RisoTheme.shapes.control
    Row(
        modifier = Modifier
            .heightIn(min = RisoTheme.layout.minimumTouchTarget)
            .widthIn(min = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(
                enabled = enabled,
                role = Role.RadioButton,
                indication = rememberRisoFocusIndication(
                    shape = shape,
                    outlined = true,
                    fill = RisoTheme.colors.surface,
                ),
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                this.selected = selected
                if (!enabled) disabled()
            }
            .clip(shape)
            .background(RisoTheme.colors.surface)
            .border(borderWidth, outline, shape)
            .padding(horizontal = RisoTheme.spacing.small),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The check's slot is reserved in both states, so selecting Random never changes its width.
        Box(modifier = Modifier.size(RisoTheme.spacing.medium)) {
            if (selected) SelectedCheckmark(RisoTheme.colors.accent)
        }
        Text(
            text = description,
            color = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled,
            fontWeight = FontWeight.Bold,
            style = RisoTheme.typography.supporting,
        )
    }
}

@Composable
private fun SelectedCheckmark(color: Color) {
    RisoGlyph(
        glyph = RisoGlyphs.Check,
        modifier = Modifier.size(RisoTheme.spacing.medium),
        color = color,
    )
}

// FlowRow leaves out the rows that don't fit a bounded height, so scroll within that height instead. A scroll container
// can't take an unbounded height, as inside a scrolling pane, so there it gets a finite one it never fills: it is then
// exactly as tall as its content and has nothing to scroll. No overscroll, since e-ink can't animate a stretch.
private fun Modifier.scrollWithinBoundedHeight(state: ScrollState): Modifier = this
    .layout { measurable, constraints ->
        val finiteConstraints = if (constraints.hasBoundedHeight) {
            constraints
        } else {
            Constraints.fitPrioritizingWidth(
                minWidth = constraints.minWidth,
                maxWidth = constraints.maxWidth,
                minHeight = constraints.minHeight,
                maxHeight = Constraints.Infinity - 1,
            )
        }
        val placeable = measurable.measure(finiteConstraints)
        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }
    .verticalScroll(state = state, overscrollEffect = null)
