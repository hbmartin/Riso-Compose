package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics

/**
 * A full-width row for an item in a list: a title with optional supporting text, between an optional leading and
 * trailing control. Each of the three is its own touch and focus target, so one row can hold a checkbox that finishes
 * a task, a body that opens it and a button that deletes it. The body is announced as one element.
 *
 * To make the whole row one target instead, use [RisoCheckboxRow], [RisoRadioRow], [RisoSwitchRow] or [RisoActionRow].
 *
 * ```
 * RisoListItem(
 *     title = { Text(task.title) },
 *     onClick = { onOpen(task) },
 *     onClickLabel = "Edit",
 *     supporting = { Text(task.dueDate) },
 *     leading = { RisoCheckbox(checked = task.isDone, onCheckedChange = { onDone(task, it) }) },
 * )
 * ```
 *
 * @param title The item's main text, in [RisoTypography.body].
 * @param modifier The modifier applied to the row.
 * @param onClick Called when the title or the supporting text is clicked, or `null` when they aren't clickable.
 * @param onClickLabel What a click does, such as "Edit", for accessibility services.
 * @param enabled Whether the title and the supporting text can be clicked. The controls have their own settings.
 * @param supporting Optional secondary text below the title, in [RisoTypography.supporting].
 * @param leading Optional control or mark before the title, such as a [RisoCheckbox]. Describe a checkbox with a
 * `contentDescription`, since it's announced apart from the title.
 * @param trailing Optional control or mark after the title, such as a [RisoIconButton].
 */
@Composable
@Suppress("LongParameterList")
public fun RisoListItem(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    enabled: Boolean = true,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val contentColor = if (enabled) LocalContentColor.current else RisoTheme.colors.disabled
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier
                .weight(1f)
                .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
                .bodyClick(enabled = enabled, onClickLabel = onClickLabel, onClick = onClick)
                // A body that isn't clickable keeps the same space, so titles line up.
                .ringSpace(
                    horizontalSpace = HorizontalRingSpace.Reserved,
                    verticalPadding = RisoTheme.spacing.extraSmall,
                ),
            verticalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                ProvideTextStyle(value = RisoTheme.typography.body, content = title)
                if (supporting != null) {
                    ProvideTextStyle(value = RisoTheme.typography.supporting, content = supporting)
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun Modifier.bodyClick(enabled: Boolean, onClickLabel: String?, onClick: (() -> Unit)?): Modifier =
    if (onClick == null) {
        semantics(mergeDescendants = true) {}
    } else {
        risoClickable(enabled = enabled, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
    }
