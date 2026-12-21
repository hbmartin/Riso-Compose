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

// The largest sizes that fit in 13, 15 and 16 bits. The other axis can then use 18, 16 or 15 bits.
private const val MAX_13_BIT_CONSTRAINTS_DIMENSION = (1 shl 13) - 2
private const val MAX_15_BIT_CONSTRAINTS_DIMENSION = (1 shl 15) - 2
private const val MAX_16_BIT_CONSTRAINTS_DIMENSION = (1 shl 16) - 2

// The largest intrinsic answers for real content: half of what Constraints can hold in each tier, which leaves the
// other half for the padding, spacing and siblings a parent adds. An unbounded other axis uses the 13-bit slot
// (when its minimum fits), leaving 18 bits for this axis.
internal const val MAX_INTRINSIC_SIZE = (1 shl 17) - 1
internal const val MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS = (1 shl 15) - 1
internal const val MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS = (1 shl 14) - 1
internal const val MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS = (1 shl 12) - 1

// Reserve 4,095 px of cross-axis headroom (matching the smallest tier's queried-axis headroom) so outer
// Modifier.padding inside an IntrinsicSize parent cannot narrow a child's cross axis into a looser tier than its
// parent's Constraints allow. Unpadded content therefore steps down a tier early: capped at 32,767 px beside
// 4,096 to 8,190 px, 16,383 px beside 28,672 to 32,766 px, and 4,095 px beside 61,440 to 65,534 px. Raising any
// cap above half of the stricter tier would let two children with cross-axis padding overflow Constraints and crash.
internal const val CROSS_AXIS_PADDING_HEADROOM = MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS
internal const val MAX_13_BIT_CROSS_AXIS = MAX_13_BIT_CONSTRAINTS_DIMENSION - CROSS_AXIS_PADDING_HEADROOM
internal const val MAX_15_BIT_CROSS_AXIS = MAX_15_BIT_CONSTRAINTS_DIMENSION - CROSS_AXIS_PADDING_HEADROOM
internal const val MAX_16_BIT_CROSS_AXIS = MAX_16_BIT_CONSTRAINTS_DIMENSION - CROSS_AXIS_PADDING_HEADROOM

// The answer for content that reports Constraints.Infinity because it has no intrinsic size. It cuts nothing real off,
// so it's small enough to fit 15 of them side by side with headroom, weights down to about 0.063, or both axes at once.
internal const val UNBOUNDED_INTRINSIC_SIZE = (1 shl 14) - 1

// Compose's MeasureScope.layout rejects dimensions outside 0..(2^24 - 1).
internal const val MAX_LAYOUT_DIMENSION = (1 shl 24) - 1

// Turns the sum of an intrinsic query into a size a parent can use in Constraints. A finite sum is kept up to the limit
// beside the other axis, so a larger one never reports less. Callers that add insets pass isUnbounded explicitly so
// huge finite sums near Int.MAX_VALUE never step down to the unbounded sentinel. An unbounded total gets the smaller
// sentinel, because a larger one would overflow Constraints once a parent adds siblings or weights. The one exception
// to min <= max follows from that: a child with a large finite minimum and an unbounded maximum.
internal fun intrinsicSize(
    total: Long,
    otherAxis: Int = Constraints.Infinity,
    isUnbounded: Boolean = total >= Constraints.Infinity,
): Int {
    val limit = intrinsicSizeLimit(otherAxis)
    return if (isUnbounded) {
        minOf(a = UNBOUNDED_INTRINSIC_SIZE, b = limit)
    } else {
        total.coerceIn(minimumValue = 0L, maximumValue = limit.toLong()).toInt()
    }
}

private fun intrinsicSizeLimit(otherAxis: Int): Int = when {
    otherAxis == Constraints.Infinity || otherAxis <= MAX_13_BIT_CROSS_AXIS -> MAX_INTRINSIC_SIZE
    otherAxis <= MAX_15_BIT_CROSS_AXIS -> MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS
    otherAxis <= MAX_16_BIT_CROSS_AXIS -> MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS
    else -> MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS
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
