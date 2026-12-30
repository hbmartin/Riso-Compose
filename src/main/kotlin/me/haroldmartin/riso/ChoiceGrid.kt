@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// One short choice in a grid of them, such as a day or an hour. The key tells it apart from every other choice.
@Immutable
internal data class GridChoice(
    val key: Any,
    val text: String,
    val description: String,
    val isSelected: Boolean = false,
    val isMarked: Boolean = false,
    val isEnabled: Boolean = true,
)

// Equal columns of choices. A missing choice leaves its place empty.
@Composable
internal fun ChoiceGrid(
    choices: List<GridChoice?>,
    columns: Int,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().selectableGroup()) {
        choices.chunked(columns).forEachIndexed { row, rowChoices ->
            Row {
                repeat(columns) { column ->
                    val cell = Modifier.weight(1f).heightIn(min = RisoTheme.layout.minimumTouchTarget)
                    val choice = rowChoices.getOrNull(column)
                    if (choice == null) {
                        Spacer(modifier = cell)
                    } else {
                        key(choice.key) {
                            GridCell(choice = choice, onClick = { onClick(row * columns + column) }, modifier = cell)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridCell(choice: GridChoice, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ChoiceMark(
        text = choice.text,
        look = ChoiceLook(isSelected = choice.isSelected, isMarked = choice.isMarked, isEnabled = choice.isEnabled),
        modifier = modifier
            .risoClickable(
                enabled = choice.isEnabled,
                role = Role.RadioButton,
                outline = RisoTheme.shapes.control,
                onClick = onClick,
            )
            .semantics {
                contentDescription = choice.description
                selected = choice.isSelected
                if (!choice.isEnabled) disabled()
            },
    )
}

// How a choice is drawn, whether it is one of a grid or a day of a month.
@Immutable
internal data class ChoiceLook(
    val isSelected: Boolean = false,
    val isMarked: Boolean = false,
    val isEnabled: Boolean = true,
    val isFaint: Boolean = false,
)

// The selected choice is filled, and the marked one has an outline. A choice that can't be picked is struck through,
// since its gray text alone could pass for a rendering artifact. A faint choice is gray and nothing more: its place
// already sets it apart, as with a day of the month before.
@Composable
internal fun ChoiceMark(
    text: String,
    look: ChoiceLook,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    verticalPadding: Dp = 0.dp,
) {
    val colors = RisoTheme.colors
    val shape = RisoTheme.shapes.control
    val inkColor = if (look.isEnabled && !look.isFaint) colors.content else colors.disabled
    val outline = when {
        look.isSelected -> Modifier.background(color = inkColor, shape = shape)
        look.isMarked -> Modifier.border(width = RisoTheme.borders.standard, color = inkColor, shape = shape)
        else -> Modifier
    }
    Box(
        modifier = modifier.then(outline).padding(vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            modifier = textModifier,
            color = if (look.isSelected) colors.surface else inkColor,
            fontWeight = if (look.isSelected || look.isMarked) FontWeight.Bold else null,
            textDecoration = if (look.isEnabled) null else TextDecoration.LineThrough,
            softWrap = false,
            maxLines = 1,
            style = RisoTheme.typography.label,
        )
    }
}
