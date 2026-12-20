@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

// The mark is decorative. The row owns focus, the click and the merged description of its state.
@Composable
@Suppress("LongParameterList")
internal fun ControlRow(
    role: Role,
    onClick: () -> Unit,
    state: SemanticsPropertyReceiver.() -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    verticalPadding: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val contentColor = if (enabled) LocalContentColor.current else RisoTheme.colors.disabled
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = role, onClick = onClick)
            .semantics(mergeDescendants = true) {
                state()
                if (!enabled) disabled()
            }
            .ringSpace(horizontalSpace = HorizontalRingSpace.Reserved, verticalPadding = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier.markSpacing(),
                horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

// A row capped below the touch target plus the ring may have no room for another line of label.
// There the mark gap can shrink by up to the width of the ring insets. Everywhere else, including
// ordinary bounded columns, rows keep the preferred gap, so their labels line up.
@Composable
private fun Modifier.markSpacing(): Modifier {
    val depth = RisoTheme.borders.ringDepth()
    return this then MarkSpacingElement(
        spacing = RisoTheme.spacing.small,
        depth = depth,
        tightHeight = RisoTheme.layout.minimumTouchTarget + depth * 2,
    )
}

private data class MarkSpacingElement(val spacing: Dp, val depth: Dp, val tightHeight: Dp) :
    ModifierNodeElement<MarkSpacingNode>() {
    override fun create(): MarkSpacingNode = MarkSpacingNode(this)

    override fun update(node: MarkSpacingNode) {
        node.gap = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "markSpacing"
        properties["spacing"] = spacing
        properties["depth"] = depth
        properties["tightHeight"] = tightHeight
    }
}

private class MarkSpacingNode(initial: MarkSpacingElement) :
    Modifier.Node(),
    LayoutModifierNode {
    // Measurement reads this as state, so a new value measures the row again.
    var gap by mutableStateOf(initial)

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val (spacing, depth, tightHeight) = gap
        val preferred = spacing.roundToPx()
        val isTight = constraints.hasBoundedHeight && constraints.maxHeight < tightHeight.roundToPx()
        val insets = if (isTight) depth.roundToPx() * 2 else 0
        val minimum = (preferred - insets).coerceAtLeast(minimumValue = 0)
        val label = measurable.measure(constraints.offset(horizontal = -minimum))
        val width = constraints.constrainWidth(label.width + preferred)
        return layout(width = width, height = label.height) {
            label.placeRelative(x = width - label.width, y = 0)
        }
    }
}
