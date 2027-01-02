package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Suppress("CompositionLocalAllowlist")
internal val LocalScaffoldPaneEditing = staticCompositionLocalOf<ScaffoldPaneEditing?> { null }

@Composable
@Suppress("LongParameterList")
internal fun ScaffoldPane(
    pane: RisoPane,
    scroll: Boolean,
    paging: RisoPaging,
    pageButtons: Boolean,
    editing: ScaffoldEditing,
    state: RisoPageState,
    onPageTurn: (RisoPageTurn) -> Unit,
    content: @Composable () -> Unit,
) {
    val isPrimary = pane == RisoPane.Primary
    val area = if (isPrimary) ScaffoldArea.PrimaryPane else ScaffoldArea.SecondaryPane
    val inPane = Modifier.scaffoldFocus(focus = editing.focus, area = area)
    val height = remember { ScaffoldPaneHeight() }
    val view = LocalView.current
    val paneEditing = remember(editing.focus, area, view, scroll) {
        ScaffoldPaneEditing(focus = editing.focus, area = area, view = view, height = height, isScrolled = scroll)
    }
    if (scroll) {
        val buttonsArea = if (isPrimary) ScaffoldArea.PrimaryPageButtons else ScaffoldArea.SecondaryPageButtons
        val observed = rememberObservedScroll(
            scroll = rememberScrollState(),
            paging = paging,
            state = state,
            onPageTurn = { previousPage, page ->
                onPageTurn(RisoPageTurn(pane = pane, previousPage = previousPage, currentPage = page.number))
            },
        )
        PagedScrollLayout(
            observed = observed,
            paging = paging,
            pageButtons = pageButtons,
            buttonsModifier = Modifier.scaffoldFocus(focus = editing.focus, area = buttonsArea),
            minimumContentHeight = editing.heightAbovePageButtons(pane = area, buttons = buttonsArea),
            wholeContentHeight = { if (editing.hasKeyboard) editing.focus.editorHeight(area) else 0 },
        ) {
            CompositionLocalProvider(LocalScaffoldPaneEditing provides paneEditing) {
                PaneColumn(
                    modifier = inPane
                        .fillMaxSize()
                        .onSizeChanged { height.updateMeasured(height = it.height) }
                        .observedVerticalScroll(observed = observed, paging = paging),
                    content = content,
                )
            }
        }
    } else {
        PaneHeightEffect(height = height)
        CompositionLocalProvider(LocalScaffoldPaneEditing provides paneEditing) {
            PaneColumn(modifier = inPane.fillMaxSize().scaffoldPaneHeight(height), content = content)
        }
    }
}

// Notes the height of a pane that composition has had to work from, in a scope of its own: reading the height where
// the pane is composed would compose the pane again each time the keyboard moved.
@Composable
internal fun PaneHeightEffect(height: ScaffoldPaneHeight) {
    val measured = height.measured
    SideEffect { height.updateComposed(height = measured) }
}

// The least of what a pane shows that stays above its page buttons: a pane too short for that leaves them out. It is
// a touch target. With the keyboard open, the pane that is being edited keeps the editing height instead, so only
// that pane gives up its page buttons for it. Its field's whole height is kept above them too, and the layout reads
// that while measuring, because only then is it known whether the pane can show the whole field. Page buttons that
// have the focus stay whatever is left above them: nothing is edited in them, and the focus would go with them. The
// focus is looked up last, so that it moving changes nothing while the keyboard is closed.
@Composable
@ReadOnlyComposable
private fun ScaffoldEditing.heightAbovePageButtons(pane: ScaffoldArea, buttons: ScaffoldArea): Dp {
    val focused = if (hasKeyboard) focus.area else null
    return when {
        focused == buttons -> 0.dp
        focused == pane -> editorHeight
        else -> touchTarget
    }
}

@Composable
private fun PaneColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge)) {
        content()
    }
}
