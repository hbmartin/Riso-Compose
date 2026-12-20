package me.haroldmartin.riso

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints

/**
 * A text title, one or two bounded panes and up to two end-aligned actions in a [RisoDialog].
 * Buttons stack in reading order when they cannot share a line. The panes keep at least one
 * [RisoLayoutTokens.minimumTouchTarget] of height. The whole dialog body scrolls by pages when necessary.
 * The dialog fixes the pane area's height and passes bounded constraints to each pane, so a pane shouldn't set an
 * explicit height of its own and handles its own scrolling: [Modifier.risoVerticalScroll][risoVerticalScroll] pages a
 * form like the rest of Riso, while a lazy list scrolls continuously. Accessibility services hear the title as a
 * heading and as the dialog's name. Open the picker from a [RisoActionRow]. Use [RisoDialog] directly for custom
 * titles or controls.
 *
 * @param onDismissRequest Requests dismissal on Back or a tap outside the surface.
 * @param title The localized title.
 * @param primaryPane The main choices or form.
 * @param modifier Applied to the dialog surface inside the window limits.
 * @param layoutMode How [RisoAdaptivePaneLayout] arranges the panes within their available area.
 * @param activePane The visible pane in single-pane mode when both panes are supplied.
 * @param secondaryPane Optional additional choices or details.
 * @param dismiss Optional standard action, placed first. Its callback controls dismissal.
 * @param confirm Optional emphasized action, placed last. Its callback controls dismissal.
 * @param paging How the dialog body moves by pages when the title, panes and actions overflow it. It
 * doesn't reach into the panes' own scrolling.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoPickerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
    dismiss: RisoPickerAction? = null,
    confirm: RisoPickerAction? = null,
    paging: RisoPaging = RisoPaging(),
) {
    RisoDialog(onDismissRequest = onDismissRequest, modifier = modifier) {
        PickerContent(title = title, dismiss = dismiss, confirm = confirm, paging = paging) {
            RisoAdaptivePaneLayout(
                primaryPane = primaryPane,
                layoutMode = layoutMode,
                activePane = activePane,
                secondaryPane = secondaryPane,
            )
        }
    }
}

@Composable
private fun PickerContent(
    title: String,
    dismiss: RisoPickerAction?,
    confirm: RisoPickerAction?,
    paging: RisoPaging,
    panes: @Composable () -> Unit,
) {
    val spacing = RisoTheme.spacing
    val minimum = RisoTheme.layout.minimumTouchTarget
    Layout(
        contents = listOf(
            { Text(text = title, modifier = Modifier.semantics { heading() }, style = RisoTheme.typography.title) },
            panes,
            {
                if (dismiss != null) PickerButton(action = dismiss, emphasis = RisoButtonEmphasis.Standard)
                if (confirm != null) PickerButton(action = confirm, emphasis = RisoButtonEmphasis.Strong)
            },
        ),
        modifier = Modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
            .pagedVerticalScroll(state = rememberScrollState(), paging = paging),
    ) { (titleNodes, paneNodes, actionNodes), constraints ->
        // fillMaxSize leaves the viewport height as the minimum inside the scroll. Only the title and
        // buttons measure at natural height. Caller content always receives finite constraints.
        val inset = spacing.medium.roundToPx()
        val width = (constraints.maxWidth - inset * 2).coerceAtLeast(minimumValue = 0)
        val natural = Constraints(maxWidth = width)
        val heading = checkNotNull(titleNodes.singleOrNull()).measure(natural)
        val buttons = actionNodes.map { it.measure(natural) }
        val body = pickerLayout(
            contentWidth = width,
            viewportHeight = constraints.minHeight,
            titleHeight = heading.height,
            buttons = buttons.map { PickerLayout.Button(width = it.width, height = it.height) },
            inset = inset,
            actionGap = spacing.small.roundToPx(),
            minimumPaneHeight = minimum.roundToPx(),
        )
        val paneSize = Constraints.fixed(width = width, height = body.paneHeight)
        val pane = checkNotNull(paneNodes.singleOrNull()).measure(paneSize)
        layout(width = constraints.maxWidth, height = body.height) {
            heading.placeRelative(x = inset, y = inset)
            pane.placeRelative(x = inset, y = body.paneTop)
            buttons.forEachIndexed { index, button ->
                val position = body.actions[index]
                button.placeRelative(x = position.start, y = position.top)
            }
        }
    }
}

@Composable
private fun PickerButton(action: RisoPickerAction, emphasis: RisoButtonEmphasis) {
    RisoButton(onClick = action.onClick, enabled = action.enabled, emphasis = emphasis) {
        Text(text = action.label)
    }
}
