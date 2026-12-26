@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DOT_SIZE = 12.dp

internal class PinDigits(private val state: TextFieldState, val length: Int, val isRevealed: Boolean) {
    // Where the next digit goes. A full field stays at its last cell.
    val nextIndex: Int
        get() = state.text.length.coerceAtMost(length - 1)

    fun digitAt(index: Int): Char? = state.text.getOrNull(index)
}

// The cells cover the editor, which stays in place, unseen, for the keyboard and for accessibility.
@Composable
internal fun PinCells(
    digits: PinDigits,
    display: FieldDisplay,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val contentColor = if (display.isEnabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    // Digits run from left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box {
            Box(modifier = Modifier.matchParentSize().alpha(0f)) { innerTextField() }
            Row(
                modifier = Modifier.clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(digits.length) { index ->
                    PinCell(
                        digit = digits.digitAt(index),
                        isRevealed = digits.isRevealed,
                        color = contentColor,
                        display = display,
                        isActive = { isFocused() && digits.nextIndex == index },
                    )
                }
                if (display.isGlyphShown) RisoGlyph(glyph = RisoGlyphs.Error, color = contentColor)
            }
        }
    }
}

@Composable
private fun RowScope.PinCell(
    digit: Char?,
    isRevealed: Boolean,
    color: Color,
    display: FieldDisplay,
    isActive: () -> Boolean,
) {
    val shape = RisoTheme.shapes.control
    val size = RisoTheme.layout.minimumTouchTarget
    Box(
        modifier = Modifier
            .weight(weight = 1f, fill = false)
            .widthIn(min = size, max = size)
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
