@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth

// Paged content with its page buttons. The content keeps room for the buttons below it, so it's measured once and
// never moves when they appear. They're placed only while there's another page; an unplaced button can't take focus.
// Content too short to keep a touch target above them, or too narrow to fit both buttons, leaves them out.
@Composable
internal fun PagedLayout(
    isOverflowing: () -> Boolean,
    buttons: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val gap = RisoTheme.spacing.small
    val minimumContent = RisoTheme.layout.minimumTouchTarget
    Layout(
        contents = listOf(content, buttons),
        modifier = modifier.fillMaxSize(),
        measurePolicy = remember(key1 = isOverflowing, key2 = gap, key3 = minimumContent) {
            PagedMeasurePolicy(isOverflowing = isOverflowing, gap = gap, minimumContent = minimumContent)
        },
    )
}

private class PagedMeasurePolicy(
    private val isOverflowing: () -> Boolean,
    private val gap: Dp,
    private val minimumContent: Dp,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (contentNodes, buttonNodes) = measurables
        val buttons = buttonNodes.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val reserved = buttonReservation(
            buttonSpace = buttons.maxOfOrNull { it.height + gap.roundToPx() } ?: 0,
            constraints = constraints,
            minimumContent = minimumContent.roundToPx(),
            minimumWidth = (minimumContent * 2 + gap).roundToPx(),
        )
        // An unbounded height reaches the content unchanged, so it reports the usual error.
        val contentHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - reserved).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val contents = contentNodes.map { it.measure(constraints.copy(minHeight = 0, maxHeight = contentHeight)) }
        val width = constraints.constrainWidth(contents.maxOfOrNull { it.width } ?: 0)
        val height = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            contents.maxOfOrNull { it.height } ?: 0
        }
        return layout(width = width, height = height) {
            contents.forEach { content -> content.placeRelative(x = 0, y = 0) }
            // Read this during placement, so content that grows while overflowing never remeasures.
            if (reserved > 0 && isOverflowing()) {
                buttons.forEach { button -> button.placeRelative(x = width - button.width, y = height - button.height) }
            }
        }
    }

    // The room kept below the content for its page buttons, or none when it's too short or too narrow for them.
    private fun buttonReservation(
        buttonSpace: Int,
        constraints: Constraints,
        minimumContent: Int,
        minimumWidth: Int,
    ): Int {
        val hasHeight = !constraints.hasBoundedHeight || constraints.maxHeight - buttonSpace >= minimumContent
        val hasWidth = !constraints.hasBoundedWidth || constraints.maxWidth >= minimumWidth
        return if (hasHeight && hasWidth) buttonSpace else 0
    }
}

@Composable
internal fun PageButtons(
    hasPrevious: Boolean,
    hasNext: Boolean,
    onMove: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val previousFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    var isPreviousFocused by remember { mutableStateOf(false) }
    var isNextFocused by remember { mutableStateOf(false) }

    // Keep focus on the remaining enabled page button when reaching an end disables the focused one.
    if (isNextFocused && !hasNext && hasPrevious) {
        SideEffect { previousFocus.requestFocus() }
    } else if (isPreviousFocused && !hasPrevious && hasNext) {
        SideEffect { nextFocus.requestFocus() }
    }

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoIconButton(
            onClick = { onMove(false) },
            contentDescription = stringResource(R.string.riso_previous_page),
            modifier = Modifier
                .focusRequester(previousFocus)
                .onFocusChanged { isPreviousFocused = it.isFocused },
            enabled = hasPrevious,
        ) {
            RisoGlyph(glyph = RisoGlyphs.ArrowUp)
        }
        RisoIconButton(
            onClick = { onMove(true) },
            contentDescription = stringResource(R.string.riso_next_page),
            modifier = Modifier
                .focusRequester(nextFocus)
                .onFocusChanged { isNextFocused = it.isFocused },
            enabled = hasNext,
        ) {
            RisoGlyph(glyph = RisoGlyphs.ArrowDown)
        }
    }
}
