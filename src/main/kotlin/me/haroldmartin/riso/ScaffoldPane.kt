package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import kotlinx.coroutines.launch

@Composable
@Suppress("LongParameterList")
internal fun ScaffoldPane(
    scroll: Boolean,
    paging: RisoPaging,
    pageButtons: Boolean,
    pane: RisoPane,
    state: RisoPageState?,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    if (scroll) {
        PagedPane(
            paging = paging,
            pageButtons = pageButtons,
            pane = pane,
            state = state,
            onPageTurn = onPageTurn,
            content = content,
        )
    } else {
        PaneColumn(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun PaneColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge)) {
        content()
    }
}

// The pane keeps room for its page buttons below the content, so it's measured once and the content never moves when
// the buttons appear. They're placed only while the content overflows; an unplaced button can't take focus. A pane too
// short to keep a touch target of content above them, or too narrow to fit both buttons, leaves them out.
@Composable
@Suppress("LongParameterList")
private fun PagedPane(
    paging: RisoPaging,
    pageButtons: Boolean,
    pane: RisoPane,
    state: RisoPageState?,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val observation = state?.let {
        observeScaffoldPaging(scroll = scrollState, paging = paging, state = it, pane = pane, onPageTurn = onPageTurn)
    }
    val keyHandler = remember(scrollState, scope, observation) {
        PageKeyHandler(state = scrollState, scope = scope, observation = observation)
    }
    val overlap = paging.overlapPx()
    val overflowing = remember(scrollState) { derivedStateOf { scrollState.maxValue > 0 } }
    val gap = RisoTheme.spacing.small
    val minimumContent = RisoTheme.layout.minimumTouchTarget
    Layout(
        contents = listOf(
            {
                PaneColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .pagedVerticalScroll(state = scrollState, paging = paging, keyHandler = keyHandler),
                    content = content,
                )
            },
            {
                if (pageButtons) {
                    PageButtons(
                        hasPrevious = scrollState.canScrollBackward,
                        hasNext = scrollState.canScrollForward,
                        modifier = Modifier.pageKeys(state = scrollState, paging = paging, handler = keyHandler),
                        onMove = { isForward ->
                            scope.launch {
                                scrollState.movePage(
                                    isForward = isForward,
                                    overlap = overlap,
                                    snap = paging.snap,
                                    observation = observation,
                                )
                            }
                        },
                    )
                }
            },
        ),
        modifier = Modifier
            .fillMaxSize()
            .onFocusChanged { if (!it.hasFocus) keyHandler.clearMovingKeys() },
    ) { (paneNodes, buttonNodes), constraints ->
        measureScaffoldPane(
            paneNodes = paneNodes,
            buttonNodes = buttonNodes,
            constraints = constraints,
            gap = gap,
            minimumContent = minimumContent,
            overflowing = overflowing,
        )
    }
}

@Suppress("LongParameterList")
private fun MeasureScope.measureScaffoldPane(
    paneNodes: List<Measurable>,
    buttonNodes: List<Measurable>,
    constraints: Constraints,
    gap: Dp,
    minimumContent: Dp,
    overflowing: State<Boolean>,
): MeasureResult {
    val buttons = buttonNodes.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
    val reserved = buttonReservation(
        buttonSpace = buttons.maxOfOrNull { it.height + gap.roundToPx() } ?: 0,
        constraints = constraints,
        minimumContent = minimumContent.roundToPx(),
        minimumWidth = (minimumContent * 2 + gap).roundToPx(),
    )
    // An unbounded height reaches the scroll unchanged, so it reports the usual error.
    val paneHeight = if (constraints.hasBoundedHeight) {
        (constraints.maxHeight - reserved).coerceAtLeast(minimumValue = 0)
    } else {
        Constraints.Infinity
    }
    val panes = paneNodes.map { it.measure(constraints.copy(minHeight = 0, maxHeight = paneHeight)) }
    val width = constraints.constrainWidth(panes.maxOfOrNull { it.width } ?: 0)
    val height = if (constraints.hasBoundedHeight) {
        constraints.maxHeight
    } else {
        panes.maxOfOrNull { it.height } ?: 0
    }
    return layout(width = width, height = height) {
        panes.forEach { pane -> pane.placeRelative(x = 0, y = 0) }
        // Read derivedStateOf during placement so content growth while overflowing never remeasures.
        if (reserved > 0 && overflowing.value) {
            buttons.forEach { button -> button.placeRelative(x = width - button.width, y = height - button.height) }
        }
    }
}

// The room kept below a pane for its page buttons, or none when the pane is too short or too narrow for them.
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
