package me.haroldmartin.riso

import androidx.compose.ui.unit.Constraints

// Compose packs finite Constraints dimensions into two 31-bit pairs: 13 + 18 bits (up to 8,190 and 262,142) and
// 15 + 16 bits (up to 32,766 and 65,534). Any single finite bound can reach 262,142.
internal val MAX_CONSTRAINTS_DIMENSION: Int = Constraints.fitPrioritizingWidth(
    minWidth = 0,
    maxWidth = Constraints.Infinity,
    minHeight = 0,
    maxHeight = Constraints.Infinity - 1,
).maxHeight

// Largest finite size that fits in Compose's 16-bit Constraints tier (paired with a 15-bit cross axis).
private const val MAX_16_BIT_CONSTRAINTS_DIMENSION = (1 shl 16) - 2

// Half of Compose's 15-bit Constraints tier (32,766 / 2 = 16,383): monotonic ceiling for intrinsic answers when the
// cross axis is unbounded or fits in at most 16 bits. Pairs safely with itself on dual-axis IntrinsicSize
// (15 + 15 = 30 <= 31) while leaving room for padding, spacing, up to 16 siblings, and asymmetric weights (~0.063+).
internal const val MAX_INTRINSIC_SIZE = (1 shl 14) - 1

// Half of Compose's 13-bit Constraints tier (8,190 / 2 = 4,095): monotonic ceiling when the cross axis already uses
// 18 bits (> 65,534 px), keeping 13 + 18 = 31 bits with >4,000 px of headroom for padding and siblings.
internal const val MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS = (1 shl 12) - 1

// Compose's MeasureScope.layout rejects dimensions outside 0..(2^24 - 1).
internal const val MAX_LAYOUT_DIMENSION = (1 shl 24) - 1

// Caps an intrinsic query sum monotonically into a size parents can combine with padding, spacing, siblings, weights,
// or a second IntrinsicSize axis without overflowing Constraints.
internal fun intrinsicSize(total: Long, otherAxis: Int = Constraints.Infinity): Int {
    val limit = if (otherAxis != Constraints.Infinity && otherAxis > MAX_16_BIT_CONSTRAINTS_DIMENSION) {
        MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS
    } else {
        MAX_INTRINSIC_SIZE
    }
    return total.coerceIn(minimumValue = 0L, maximumValue = limit.toLong()).toInt()
}

// Clamps a finite cross-axis query bound so child LayoutModifierNodes using NodeMeasuringIntrinsics don't fail
// Constraints creation while keeping Constraints.Infinity unbounded.
internal fun intrinsicCrossAxis(size: Int): Int = if (size == Constraints.Infinity) {
    size
} else {
    size.coerceIn(minimumValue = 0, maximumValue = MAX_CONSTRAINTS_DIMENSION)
}

// Clamps a measured layout sum to Compose's 24-bit Placeable limit without ever shrinking below a valid child size.
internal fun layoutSize(total: Long): Int =
    total.coerceIn(minimumValue = 0L, maximumValue = MAX_LAYOUT_DIMENSION.toLong()).toInt()
