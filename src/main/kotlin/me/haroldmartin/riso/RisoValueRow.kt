package me.haroldmartin.riso

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

/**
 * A [RisoActionRow] for a setting: its name, and the value it has now. A click usually opens a
 * [RisoPickerDialog] or another screen that changes the value. The value stands at the row's far end, or below the
 * name when the two don't fit on one line, so neither is ever cut short.
 *
 * ```
 * RisoValueRow(label = "First day of the week", value = "Monday", onClick = { isChoosingDay = true })
 * ```
 *
 * Accessibility services hear the name, the value and a button.
 *
 * Use [RisoActionRow] when the row opens another screen without displaying a value.
 *
 * @param label The setting's name, in [RisoTypography.body].
 * @param value The value it has now, in [RisoTypography.supporting].
 * @param onClick Called when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param enabled Whether the row can be clicked.
 * @param markPosition Whether the ellipsis comes before the name or at the row's far end, after the value.
 */
@Composable
public fun RisoValueRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    markPosition: RisoMarkPosition = RisoMarkPosition.Start,
) {
    val gap = RisoTheme.spacing.medium
    val rowSpacing = RisoTheme.spacing.small
    val ringDepth = RisoTheme.borders.ringDepth()
    val edgePadding = rowEdgePadding()
    val tightHeight = controlRowTightHeight()
    val policy = remember(gap, rowSpacing, ringDepth, edgePadding, tightHeight) {
        ValueRowMeasurePolicy(
            gap = gap,
            rowSpacing = rowSpacing,
            ringDepth = ringDepth,
            edgePadding = edgePadding,
            tightHeight = tightHeight,
        )
    }
    RisoActionRow(onClick = onClick, modifier = modifier, enabled = enabled, markPosition = markPosition) {
        Layout(
            content = {
                Text(text = label, style = RisoTheme.typography.body)
                Text(text = value, style = RisoTheme.typography.supporting)
            },
            measurePolicy = policy,
        )
    }
}

// The name at the start and the value at the end of one line, on the same baseline, when both fit on it without
// wrapping and with the gap between them. Otherwise the value goes below the name, and each has the whole width to
// wrap in. Both are the row's own text, so asking how wide they want to be costs no caller anything, and the intrinsic
// sizes ask the same way. It takes the width it is offered and no weight: a weight in a row of unbounded width gets
// no width at all. In a tight-height ControlRow, it stays at the normal inset width while its texts fit, so the row
// keeps its gap and end padding and only borrows slack when the texts need it.
private class ValueRowMeasurePolicy(
    private val gap: Dp,
    private val rowSpacing: Dp,
    private val ringDepth: Dp,
    private val edgePadding: Dp,
    private val tightHeight: Dp,
) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (label, value) = twoSlots(measurables)
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val isOneLine = fitsOneLine(label = label, value = value, width = constraints.maxWidth)
        val labelPlaceable = label.measure(loose)
        val valuePlaceable = value.measure(loose)
        val wanted = if (isOneLine) {
            layoutSize(total = labelPlaceable.width.toLong() + gap.roundToPx() + valuePlaceable.width)
        } else {
            maxOf(a = labelPlaceable.width, b = valuePlaceable.width)
        }
        // With a width to fill, the value stands at its end. Without one, the two stand a gap apart.
        val isTight = constraints.hasBoundedHeight && constraints.maxHeight < tightHeight.roundToPx()
        val width = if (constraints.hasBoundedWidth) {
            val slack = if (isTight) {
                controlRowTightSlack(spacing = rowSpacing, depth = ringDepth, edgePadding = edgePadding)
            } else {
                0
            }
            val preferredWidth = (constraints.maxWidth - slack).coerceAtLeast(minimumValue = 0)
            constraints.constrainWidth(maxOf(a = preferredWidth, b = wanted))
        } else {
            constraints.constrainWidth(wanted)
        }
        val height = constraints.constrainHeight(
            if (isOneLine) {
                maxOf(a = labelPlaceable.height, b = valuePlaceable.height)
            } else {
                layoutSize(total = labelPlaceable.height.toLong() + valuePlaceable.height)
            },
        )
        // The text with the higher baseline moves down to the other's, as far as the taller one's height allows, so
        // the line is never taller than the intrinsic height says.
        val drop = labelPlaceable.baseline() - valuePlaceable.baseline()
        return layout(width = width, height = height) {
            if (isOneLine) {
                labelPlaceable.placeRelative(
                    x = 0,
                    y = (-drop).coerceIn(
                        minimumValue = 0,
                        maximumValue = (height - labelPlaceable.height).coerceAtLeast(minimumValue = 0),
                    ),
                )
                valuePlaceable.placeRelative(
                    x = width - valuePlaceable.width,
                    y = drop.coerceIn(
                        minimumValue = 0,
                        maximumValue = (height - valuePlaceable.height).coerceAtLeast(minimumValue = 0),
                    ),
                )
            } else {
                labelPlaceable.placeRelative(x = 0, y = 0)
                valuePlaceable.placeRelative(x = 0, y = labelPlaceable.height)
            }
        }
    }

    private fun Placeable.baseline(): Int = this[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: 0

    private fun IntrinsicMeasureScope.fitsOneLine(
        label: IntrinsicMeasurable,
        value: IntrinsicMeasurable,
        width: Int,
    ): Boolean = width == Constraints.Infinity || oneLineWidth(label = label, value = value) <= width

    private fun IntrinsicMeasureScope.oneLineWidth(label: IntrinsicMeasurable, value: IntrinsicMeasurable): Long =
        label.maxIntrinsicWidth(Constraints.Infinity).toLong() + gap.roundToPx() +
            value.maxIntrinsicWidth(Constraints.Infinity)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        val (label, value) = twoSlots(measurables)
        return maxOf(
            a = label.minIntrinsicWidth(Constraints.Infinity),
            b = value.minIntrinsicWidth(Constraints.Infinity),
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        val (label, value) = twoSlots(measurables)
        return layoutSize(total = oneLineWidth(label = label, value = value))
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        height(measurables = measurables, width = width) { text, textWidth -> text.minIntrinsicHeight(textWidth) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        height(measurables = measurables, width = width) { text, textWidth -> text.maxIntrinsicHeight(textWidth) }

    private fun IntrinsicMeasureScope.height(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
        heightOf: (IntrinsicMeasurable, Int) -> Int,
    ): Int {
        val (label, value) = twoSlots(measurables)
        val labelHeight = heightOf(label, width)
        val valueHeight = heightOf(value, width)
        return if (fitsOneLine(label = label, value = value, width = width)) {
            maxOf(a = labelHeight, b = valueHeight)
        } else {
            layoutSize(total = labelHeight.toLong() + valueHeight)
        }
    }
}
