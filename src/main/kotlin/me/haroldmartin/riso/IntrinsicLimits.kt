@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints

// Caps intrinsic queries against the caller's real cross-axis bound without affecting ordinary measuring. Used on
// RisoTextField (so an inner Column doesn't pass > 262,142 px to InputBox's padding) and outside RisoPickerDialog's
// vertical scroll (which otherwise discards incoming height to Constraints.Infinity during width intrinsic queries).
internal fun Modifier.intrinsicLimits(): Modifier = this then IntrinsicLimitsElement

private data object IntrinsicLimitsElement : ModifierNodeElement<IntrinsicLimitsNode>() {
    override fun create(): IntrinsicLimitsNode = IntrinsicLimitsNode()

    override fun update(node: IntrinsicLimitsNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "intrinsicLimits"
    }
}

private class IntrinsicLimitsNode :
    Modifier.Node(),
    LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val child = measurable.measure(constraints)
        return layout(width = child.width, height = child.height) { child.place(x = 0, y = 0) }
    }

    // Clamp the incoming height so an inner Column doesn't pass an unrepresentable child height to padding, while still
    // capping the answer against the caller's real height.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicSize(
            total = measurable.minIntrinsicWidth(
                height.coerceIn(minimumValue = 0, maximumValue = MAX_CONSTRAINTS_DIMENSION),
            ).toLong(),
            otherAxis = height,
        )

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicSize(
            total = measurable.maxIntrinsicWidth(
                height.coerceIn(minimumValue = 0, maximumValue = MAX_CONSTRAINTS_DIMENSION),
            ).toLong(),
            otherAxis = height,
        )

    // A parent using IntrinsicSize turns the reported height back into a finite constraint and may add padding or
    // siblings around the node.
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicSize(total = measurable.minIntrinsicHeight(intrinsicCrossAxis(width)).toLong(), otherAxis = width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicSize(total = measurable.maxIntrinsicHeight(intrinsicCrossAxis(width)).toLong(), otherAxis = width)
}
