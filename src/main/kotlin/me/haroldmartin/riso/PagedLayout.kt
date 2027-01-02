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
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.max

private enum class PagedSlot {
    Content,
    Buttons,
}

// Paged content with its page buttons. The content keeps room for the buttons below it, so it's measured once and
// never moves when they appear. Buttons are subcomposed only after content measures and reports overflow, so their
// enabled state is settled on the first frame without a disabled-to-enabled flash. Content too short to keep a touch
// target above them, or too narrow to fit both buttons, leaves them out. So does content that has something to show
// whole, in pixels, such as a field that is being edited, when the buttons would take room from it. A layout too
// short to show all of that anyway keeps its buttons: they are how the rest of it is reached.
@Composable
internal fun PagedLayout(
    isOverflowing: () -> Boolean,
    buttons: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    onPageButtonsFit: (Boolean) -> Unit = {},
    minimumContentHeight: Dp = RisoTheme.layout.minimumTouchTarget,
    wholeContentHeight: () -> Int = { 0 },
    content: @Composable () -> Unit,
) {
    val gap = RisoTheme.spacing.small
    val buttonSize = max(a = RisoTheme.layout.minimumTouchTarget, b = RisoTheme.layout.glyphSize + gap * 2)
    SubcomposeLayout(modifier = modifier.fillMaxSize()) { constraints ->
        val gapPx = gap.roundToPx()
        val buttonPx = buttonSize.roundToPx()
        val reserved = if (buttons == null) {
            0
        } else {
            val whole = wholeContentHeight().takeIf { it <= constraints.maxHeight } ?: 0
            buttonReservation(
                buttonSpace = buttonPx + gapPx,
                constraints = constraints,
                minimumContent = maxOf(a = minimumContentHeight.roundToPx(), b = whole),
                minimumWidth = buttonPx * 2 + gapPx,
            )
        }
        onPageButtonsFit(reserved > 0)
        // An unbounded height reaches the content unchanged, so it reports the usual error.
        val contentHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - reserved).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val contents = subcompose(slotId = PagedSlot.Content, content = content).map { measurable ->
            measurable.measure(constraints.copy(minHeight = 0, maxHeight = contentHeight))
        }
        val width = constraints.constrainWidth(contents.maxOfOrNull { it.width } ?: 0)
        val height = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            contents.maxOfOrNull { it.height } ?: 0
        }
        val placedButtons = if (buttons != null && reserved > 0 && isOverflowing()) {
            subcompose(slotId = PagedSlot.Buttons, content = buttons).map { measurable ->
                measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            }
        } else {
            emptyList()
        }
        layout(width = width, height = height) {
            contents.forEach { placeable -> placeable.placeRelative(x = 0, y = 0) }
            placedButtons.forEach { button ->
                button.placeRelative(x = width - button.width, y = height - button.height)
            }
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
            RisoGlyph(glyph = RisoGlyphKind.ArrowUp)
        }
        RisoIconButton(
            onClick = { onMove(true) },
            contentDescription = stringResource(R.string.riso_next_page),
            modifier = Modifier
                .focusRequester(nextFocus)
                .onFocusChanged { isNextFocused = it.isFocused },
            enabled = hasNext,
        ) {
            RisoGlyph(glyph = RisoGlyphKind.ArrowDown)
        }
    }
}
