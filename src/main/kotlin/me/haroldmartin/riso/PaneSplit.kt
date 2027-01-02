package me.haroldmartin.riso

import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

internal data class PaneSplit(val primary: Int, val secondary: Int)

// Round the secondary pane's share and give the primary pane the rest. For an odd length shared equally,
// the first pane is then the shorter one. With no limit, each pane can take the space it needs.
internal fun splitPaneLength(total: Int, gap: Int, primaryFraction: Float): PaneSplit {
    if (total == Constraints.Infinity) return PaneSplit(primary = total, secondary = total)
    val shared = (total - gap).coerceAtLeast(minimumValue = 0)
    val secondary = (shared * (1f - primaryFraction)).roundToInt().coerceIn(minimumValue = 0, maximumValue = shared)
    return PaneSplit(primary = shared - secondary, secondary = secondary)
}
