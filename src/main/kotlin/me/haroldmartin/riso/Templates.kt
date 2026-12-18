// The template enums only exist to configure the templates in this file.
@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** How an adaptive template arranges its panes. */
public enum class RisoLayoutMode {
    /** Two panes when the available size reaches the two-pane breakpoints, otherwise one. */
    Auto,

    /** One pane at a time: the active pane. */
    SinglePane,

    /** Both panes side by side. */
    TwoPane,
}

/** One content region of an adaptive template. */
public enum class RisoPane {
    /** The main pane, shown first. */
    Primary,

    /** The optional supporting pane. */
    Secondary,
}

/**
 * Shows one or two panes depending on [layoutMode] and the available size. Pane content keeps its state when the
 * layout switches between one and two panes. The caller owns [activePane] and all navigation state.
 *
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the layout.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param secondaryPane The secondary pane's content, or `null` for a single-pane layout.
 */
@Composable
public fun RisoAdaptivePaneLayout(
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    val primaryContent = rememberMovablePaneContent(primaryPane)
    val secondaryContent = rememberOptionalPaneContent(secondaryPane)
    BoxWithConstraints(modifier = modifier) {
        val resolvedMode = when {
            secondaryContent == null -> RisoLayoutMode.SinglePane

            layoutMode != RisoLayoutMode.Auto -> layoutMode

            maxWidth >= RisoTheme.layout.twoPaneBreakpoint &&
                maxHeight >= RisoTheme.layout.twoPaneMinimumHeight -> RisoLayoutMode.TwoPane

            else -> RisoLayoutMode.SinglePane
        }
        if (resolvedMode == RisoLayoutMode.TwoPane && secondaryContent != null) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(RisoTheme.layout.paneGap),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) { primaryContent() }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) { secondaryContent() }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(modifier = Modifier.fillMaxWidth().widthIn(max = RisoTheme.layout.singlePaneMaxWidth)) {
                    if (activePane == RisoPane.Primary || secondaryContent == null) {
                        primaryContent()
                    } else {
                        secondaryContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberMovablePaneContent(pane: @Composable () -> Unit): @Composable () -> Unit {
    val paneState = rememberUpdatedState(pane)
    return remember { movableContentOf { paneState.value() } }
}

@Composable
private fun rememberOptionalPaneContent(pane: (@Composable () -> Unit)?): (@Composable () -> Unit)? {
    val paneState = rememberUpdatedState(pane)
    return remember(pane != null) {
        pane?.let { movableContentOf { paneState.value?.invoke() } }
    }
}

/**
 * A full-screen template: background, screen padding, an optional floating action, and one or two vertically
 * scrolling panes arranged by [RisoAdaptivePaneLayout].
 *
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the scaffold.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param floatingActionButton The floating action, usually a [RisoFloatingActionButton].
 * @param secondaryPane The secondary pane's content, or `null` for a single-pane screen.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoScaffold(
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    floatingActionButton: @Composable () -> Unit = {},
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = RisoTheme.colors.background,
        floatingActionButton = floatingActionButton,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(RisoTheme.colors.background)
                .padding(innerPadding)
                .padding(RisoTheme.layout.screenPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            RisoAdaptivePaneLayout(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = RisoTheme.layout.dialogMaxWidth),
                layoutMode = layoutMode,
                activePane = activePane,
                primaryPane = { ScrollableSettingsPane(primaryPane) },
                secondaryPane = secondaryPane?.let { pane ->
                    {
                        ScrollableSettingsPane(pane)
                    }
                },
            )
        }
    }
}

@Composable
private fun ScrollableSettingsPane(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge),
    ) {
        content()
    }
}

/**
 * A large outlined dialog with a title, one or two panes arranged by [RisoAdaptivePaneLayout], and end-aligned
 * dismiss and confirm actions.
 *
 * @param onDismissRequest Called when the user dismisses the dialog.
 * @param title The dialog's title.
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the dialog's content area.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param secondaryPane The secondary pane's content, or `null` for a single pane.
 * @param confirmButton The confirm action, placed last.
 * @param dismissButton The dismiss action, placed before the confirm action.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoPickerDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
    confirmButton: @Composable RowScope.() -> Unit = {},
    dismissButton: @Composable RowScope.() -> Unit = {},
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            RisoSurface(
                modifier = Modifier
                    .fillMaxWidth(RisoTheme.layout.dialogWidthFraction)
                    .fillMaxHeight(RisoTheme.layout.dialogHeightFraction)
                    .widthIn(max = RisoTheme.layout.dialogMaxWidth),
                borderWidth = RisoTheme.borders.strong,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(RisoTheme.spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
                ) {
                    title()
                    RisoAdaptivePaneLayout(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        layoutMode = layoutMode,
                        activePane = activePane,
                        primaryPane = primaryPane,
                        secondaryPane = secondaryPane,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(
                            space = RisoTheme.spacing.small,
                            alignment = Alignment.End,
                        ),
                    ) {
                        dismissButton()
                        confirmButton()
                    }
                }
            }
        }
    }
}
