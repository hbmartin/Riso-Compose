package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
    val viewport = if (scroll) remember { mutableIntStateOf(0) } else null
    val paneEditing = remember(editing.focus, area, viewport) {
        ScaffoldPaneEditing(focus = editing.focus, area = area, viewport = viewport)
    }
    if (viewport != null) {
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
        ) {
            CompositionLocalProvider(LocalScaffoldPaneEditing provides paneEditing) {
                PaneColumn(
                    modifier = inPane
                        .fillMaxSize()
                        .onSizeChanged { viewport.intValue = it.height }
                        .observedVerticalScroll(observed = observed, paging = paging),
                    content = content,
                )
            }
        }
    } else {
        CompositionLocalProvider(LocalScaffoldPaneEditing provides paneEditing) {
            PaneColumn(modifier = inPane.fillMaxSize(), content = content)
        }
    }
}

// The least of what a pane shows that stays above its page buttons: a pane too short for that leaves them out. It is
// a touch target. With the keyboard open, the pane that is being edited keeps the editing height instead, so only
// that pane gives up its page buttons for it. Page buttons that have the focus stay whatever is left above them:
// nothing is edited in them, and the focus would go with them. The focus is looked up last, so that it moving changes
// nothing while the keyboard is closed.
@Composable
@ReadOnlyComposable
private fun ScaffoldEditing.heightAbovePageButtons(pane: ScaffoldArea, buttons: ScaffoldArea): Dp {
    val focused = if (hasKeyboard) focus.area else null
    val density = LocalDensity.current
    return when {
        focused == buttons -> 0.dp
        focused == pane -> maxOf(a = editorHeight, b = with(density) { focus.editorHeight(pane).toDp() })
        else -> touchTarget
    }
}

@Composable
private fun PaneColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge)) {
        content()
    }
}
