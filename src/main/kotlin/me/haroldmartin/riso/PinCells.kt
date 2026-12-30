@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

private val DOT_SIZE = 12.dp

internal data class PinDigits(val state: TextFieldState, val length: Int, val isRevealed: Boolean) {
    // Where the next digit goes. A full field stays at its last cell.
    val nextIndex: Int
        get() = state.text.length.coerceAtMost(length - 1)
}

private fun PinDigits.digitAt(index: Int): Char? = state.text.getOrNull(index)

// The cells cover the editor, which stays in place, unseen, for the keyboard and for accessibility. The error glyph
// stays in the ambient direction so RTL puts it at the trailing edge like other fields, while digits stay LTR.
@Composable
internal fun PinCells(
    digits: PinDigits,
    display: FieldDisplay,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val contentColor = if (display.isEnabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    val gap = RisoTheme.spacing.small
    val cellSize = RisoTheme.layout.minimumTouchTarget
    val fieldPolicy = remember(gap) { pinFieldMeasurePolicy(gap = gap) }
    val rowPolicy = remember(key1 = cellSize, key2 = gap) { pinRowMeasurePolicy(cellSize = cellSize, gap = gap) }
    Layout(
        content = {
            Box {
                Box(modifier = Modifier.matchParentSize().alpha(0f)) { innerTextField() }
                // Digits run from left to right in every language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Layout(
                        content = {
                            repeat(digits.length) { index ->
                                val isCellActive by remember(digits.state, digits.length, index, isFocused) {
                                    derivedStateOf { isFocused() && digits.nextIndex == index }
                                }
                                PinCell(
                                    digit = digits.digitAt(index),
                                    isRevealed = digits.isRevealed,
                                    color = contentColor,
                                    display = display,
                                    isActive = { isCellActive },
                                )
                            }
                        },
                        modifier = Modifier.clearAndSetSemantics {},
                        measurePolicy = rowPolicy,
                    )
                }
            }
            if (display.isGlyphShown) {
                RisoGlyph(
                    glyph = RisoGlyphKind.Error,
                    modifier = Modifier.clearAndSetSemantics {},
                    color = contentColor,
                )
            }
        },
        measurePolicy = fieldPolicy,
    )
}

// Places the optional error glyph beside the digit cells in the ambient layout direction, reserving its width when
// bounded without collapsing the cells inside an unbounded parent.
private fun pinFieldMeasurePolicy(gap: Dp): MeasurePolicy = MeasurePolicy { measurables, constraints ->
    val gapPx = gap.roundToPx()
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val glyph = measurables.getOrNull(1)?.measure(loose)
    val glyphSpace = if (glyph == null) 0 else glyph.width + gapPx
    val cells = checkNotNull(measurables.firstOrNull()).measure(loose.offset(horizontal = -glyphSpace))
    val width = constraints.constrainWidth(cells.width + glyphSpace)
    val height = constraints.constrainHeight(maxOf(a = cells.height, b = glyph?.height ?: 0))
    layout(width = width, height = height) {
        cells.placeRelative(x = 0, y = Alignment.CenterVertically.align(size = cells.height, space = height))
        glyph?.placeRelative(
            x = cells.width + gapPx,
            y = Alignment.CenterVertically.align(size = glyph.height, space = height),
        )
    }
}

// Sizes cells to cellSize up to what fits in a bounded width, without collapsing in an unbounded parent.
private fun pinRowMeasurePolicy(cellSize: Dp, gap: Dp): MeasurePolicy = MeasurePolicy { measurables, constraints ->
    val count = measurables.size
    val gapPx = gap.roundToPx()
    val preferred = cellSize.roundToPx()
    val totalGaps = gapPx * (count - 1).coerceAtLeast(minimumValue = 0)
    val cellWidth = if (constraints.hasBoundedWidth && count > 0) {
        minOf(a = preferred, b = ((constraints.maxWidth - totalGaps) / count).coerceAtLeast(minimumValue = 0))
    } else {
        preferred
    }
    val cellConstraints = Constraints(
        minWidth = cellWidth,
        maxWidth = cellWidth,
        minHeight = 0,
        maxHeight = constraints.maxHeight,
    )
    val placeables = measurables.map { it.measure(cellConstraints) }
    val naturalWidth = if (count == 0) 0 else cellWidth * count + totalGaps
    val width = constraints.constrainWidth(naturalWidth)
    val height = constraints.constrainHeight(placeables.maxOfOrNull { it.height } ?: 0)
    layout(width = width, height = height) {
        placeables.forEachIndexed { index, cell ->
            cell.placeRelative(
                x = index * (cellWidth + gapPx),
                y = Alignment.CenterVertically.align(size = cell.height, space = height),
            )
        }
    }
}

@Composable
private fun PinCell(digit: Char?, isRevealed: Boolean, color: Color, display: FieldDisplay, isActive: () -> Boolean) {
    val shape = RisoTheme.shapes.control
    val size = RisoTheme.layout.minimumTouchTarget
    Box(
        modifier = Modifier
            .heightIn(min = size)
            .risoFocusRing(outline = shape, isFocused = isActive)
            .background(color = RisoTheme.colors.surface, shape = shape)
            .border(border = display.outline(), shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        if (digit != null && isRevealed) {
            Text(text = digit.toString(), color = color, softWrap = false, style = RisoTheme.typography.subheading)
        } else if (digit != null) {
            Box(modifier = Modifier.size(DOT_SIZE).background(color = color, shape = CircleShape))
        }
    }
}
