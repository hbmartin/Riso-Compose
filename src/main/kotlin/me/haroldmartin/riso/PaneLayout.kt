package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp

internal fun requirePaneSizes(primaryPaneFraction: Float, maxContentWidth: Dp) {
    require(primaryPaneFraction > 0f && primaryPaneFraction < 1f) {
        "primaryPaneFraction must be more than 0 and less than 1"
    }
    // An unspecified width is not a number, and compares as neither more nor less than zero.
    require(!(maxContentWidth.value <= 0f)) { "maxContentWidth must be more than zero" }
}

/**
 * Lays the panes out in [arrangement]. With [RisoPaneArrangement.Single] only the active pane is composed.
 *
 * Each pane has one place in the tree, and only the measure policy depends on the arrangement, so a pane keeps its
 * state and focus when the arrangement changes. Don't move the panes with movable content instead: Compose crashes when
 * a pane that moves gains movable content, such as a text field's, while the other pane appears.
 */
@Composable
@Suppress("LongParameterList")
internal fun PaneLayout(
    arrangement: PaneArrangement,
    activePane: RisoPane,
    primaryPaneFraction: Float,
    maxWidth: Dp,
    primaryPane: @Composable () -> Unit,
    secondaryPane: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    pageKeyPane: RisoPane = activePane,
) {
    val paneStates = rememberSaveableStateHolder()
    if (secondaryPane == null) {
        // A removed slot isn't merely hidden: forget its state so the next secondary pane can't inherit it.
        SideEffect { paneStates.removeState(RisoPane.Secondary.name) }
    }
    val hasBothPanes = secondaryPane != null && arrangement != PaneArrangement.Single
    // With both panes showing, the keys nothing is focused for go to the pane they are meant for, and to the other one
    // only while that pane has nothing to page.
    val keys = LocalPageTarget.current
    val view = LocalView.current
    val paneLayout = remember { Any() }
    val targetPane = pageKeyPane.takeIf { hasBothPanes }
    val primaryKeys = remember(view, keys, targetPane) {
        targetPane?.let {
            PageKeyScope(view = view, layout = paneLayout, isPreferred = it == RisoPane.Primary, parent = keys)
        } ?: keys
    }
    val secondaryKeys = remember(view, keys, targetPane) {
        targetPane?.let {
            PageKeyScope(view = view, layout = paneLayout, isPreferred = it == RisoPane.Secondary, parent = keys)
        } ?: keys
    }
    val gap = RisoTheme.layout.paneGap
    val measurePolicy = remember(hasBothPanes, arrangement, primaryPaneFraction, gap, maxWidth) {
        PaneMeasurePolicy(
            arrangement = if (hasBothPanes) arrangement else PaneArrangement.Single,
            primaryFraction = primaryPaneFraction,
            gap = gap,
            maxWidth = maxWidth,
        )
    }
    Layout(
        content = {
            if (hasBothPanes || secondaryPane == null || activePane == RisoPane.Primary) {
                CompositionLocalProvider(
                    LocalResolvedArrangement provides arrangement,
                    LocalPageTarget provides primaryKeys,
                ) {
                    Box { paneStates.SaveableStateProvider(key = RisoPane.Primary.name, content = primaryPane) }
                }
            }
            if (secondaryPane != null && (hasBothPanes || activePane == RisoPane.Secondary)) {
                CompositionLocalProvider(
                    LocalResolvedArrangement provides arrangement,
                    LocalPageTarget provides secondaryKeys,
                ) {
                    Box { paneStates.SaveableStateProvider(key = RisoPane.Secondary.name, content = secondaryPane) }
                }
            }
        },
        modifier = modifier,
        measurePolicy = measurePolicy,
    )
}
