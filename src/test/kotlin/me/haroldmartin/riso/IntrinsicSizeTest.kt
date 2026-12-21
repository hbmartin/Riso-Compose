package me.haroldmartin.riso

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IntrinsicSizeTest {
    // Real content is reported exactly up to the limit, and larger content never reports less than smaller content.
    @Test
    fun finiteTotalsAreKeptUpToTheLimitAndNeverStepDown() {
        val inputs = listOf(
            Long.MIN_VALUE to 0,
            -1L to 0,
            0L to 0,
            1L to 1,
            UNBOUNDED_INTRINSIC_SIZE.toLong() to UNBOUNDED_INTRINSIC_SIZE,
            UNBOUNDED_INTRINSIC_SIZE.toLong() + 1L to UNBOUNDED_INTRINSIC_SIZE + 1,
            32_767L to 32_767,
            100_000L to 100_000,
            MAX_INTRINSIC_SIZE.toLong() to MAX_INTRINSIC_SIZE,
            MAX_INTRINSIC_SIZE.toLong() + 1L to MAX_INTRINSIC_SIZE,
            MAX_CONSTRAINTS_DIMENSION.toLong() to MAX_INTRINSIC_SIZE,
            MAX_CONSTRAINTS_DIMENSION.toLong() + 1L to MAX_INTRINSIC_SIZE,
            Constraints.Infinity.toLong() - 1L to MAX_INTRINSIC_SIZE,
        )

        var previous = 0
        inputs.forEach { (total, expected) ->
            val actual = intrinsicSize(total = total)
            assertEquals("intrinsicSize($total)", expected, actual)
            assertTrue("stepped down at $total: $actual < $previous", actual >= previous)
            previous = actual
        }

        // Explicit finite sums that overflow Int.MAX_VALUE after adding insets must stay at the finite limit.
        assertEquals(
            MAX_INTRINSIC_SIZE,
            intrinsicSize(total = Constraints.Infinity.toLong() + 100L, isUnbounded = false),
        )
        assertEquals(
            MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS,
            intrinsicSize(total = Long.MAX_VALUE, otherAxis = MAX_15_BIT_CROSS_AXIS, isUnbounded = false),
        )
    }

    // A total that includes Constraints.Infinity has no real size. It stays small enough for a parent to add siblings
    // or divide it by a weight, even though that puts it below a large finite total.
    @Test
    fun unboundedTotalsLeaveRoomForSiblingsAndWeights() {
        listOf(
            Constraints.Infinity.toLong(),
            Constraints.Infinity.toLong() + 100L,
            Constraints.Infinity.toLong() * 2 + 100L,
            Long.MAX_VALUE,
        ).forEach { total ->
            assertEquals("intrinsicSize($total)", UNBOUNDED_INTRINSIC_SIZE, intrinsicSize(total = total))
        }

        val siblings = UNBOUNDED_INTRINSIC_SIZE * 15 + 4_000
        assertEquals(siblings, Constraints.fixedWidth(siblings).maxWidth)
        assertEquals(siblings, Constraints.fixedHeight(siblings).maxHeight)
        val sixteenSiblings = UNBOUNDED_INTRINSIC_SIZE * 16
        assertEquals(sixteenSiblings, Constraints.fixedWidth(sixteenSiblings).maxWidth)
        val weighted = (UNBOUNDED_INTRINSIC_SIZE / 0.063f).toInt()
        assertEquals(weighted, Constraints.fixedWidth(weighted).maxWidth)
        assertEquals(weighted, Constraints.fixedHeight(weighted).maxHeight)
        assertTrue(intrinsicSize(total = 100_000L) > intrinsicSize(total = Constraints.Infinity.toLong()))
    }

    @Test
    fun limitsLeaveRoomForPaddingOnBothAxesBesideEveryCrossAxis() {
        val crossAxes = listOf(
            -1 to MAX_INTRINSIC_SIZE,
            0 to MAX_INTRINSIC_SIZE,
            MAX_13_BIT_CROSS_AXIS to MAX_INTRINSIC_SIZE,
            MAX_13_BIT_CROSS_AXIS + 1 to MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS,
            MAX_13_BIT_CROSS_AXIS + CROSS_AXIS_PADDING_HEADROOM to MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS,
            MAX_15_BIT_CROSS_AXIS to MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS,
            MAX_15_BIT_CROSS_AXIS + 1 to MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS,
            MAX_15_BIT_CROSS_AXIS + CROSS_AXIS_PADDING_HEADROOM to MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS,
            MAX_16_BIT_CROSS_AXIS to MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS,
            MAX_16_BIT_CROSS_AXIS + 1 to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            MAX_16_BIT_CROSS_AXIS + CROSS_AXIS_PADDING_HEADROOM to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            MAX_CONSTRAINTS_DIMENSION - CROSS_AXIS_PADDING_HEADROOM to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            MAX_CONSTRAINTS_DIMENSION to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            MAX_CONSTRAINTS_DIMENSION + 1 to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            Constraints.Infinity - 1 to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            Constraints.Infinity to MAX_INTRINSIC_SIZE,
        )

        var previousFiniteLimit = Int.MAX_VALUE
        crossAxes.forEach { (otherAxis, limit) ->
            val finite = intrinsicSize(total = Constraints.Infinity - 1L, otherAxis = otherAxis)
            assertEquals("finite limit beside $otherAxis", limit, finite)
            val belowLimit = (limit - 1).toLong()
            assertEquals("below limit beside $otherAxis", limit - 1, intrinsicSize(belowLimit, otherAxis = otherAxis))
            val unbounded = intrinsicSize(total = Constraints.Infinity.toLong(), otherAxis = otherAxis)
            assertEquals("unbounded beside $otherAxis", minOf(UNBOUNDED_INTRINSIC_SIZE, limit), unbounded)

            if (otherAxis != Constraints.Infinity) {
                assertTrue(
                    "limit increased at crossAxis=$otherAxis: $limit > $previousFiniteLimit",
                    limit <= previousFiniteLimit,
                )
                previousFiniteLimit = limit
            }

            // Constraints throws when the two sizes together need more bits than it has.
            val withPadding = limit + CROSS_AXIS_PADDING_HEADROOM
            assertEquals(withPadding, Constraints.fixedWidth(withPadding).maxWidth)
            assertEquals(withPadding, Constraints.fixedHeight(withPadding).maxHeight)
            if (otherAxis in 0..MAX_CONSTRAINTS_DIMENSION) {
                val paired = Constraints.fixed(width = withPadding, height = otherAxis)
                assertEquals(withPadding, paired.maxWidth)
                assertEquals(otherAxis, paired.maxHeight)
            }
            if (otherAxis in 0..(MAX_CONSTRAINTS_DIMENSION - CROSS_AXIS_PADDING_HEADROOM)) {
                val paddedOtherAxis = otherAxis + CROSS_AXIS_PADDING_HEADROOM
                val paddedBoth = Constraints.fixed(width = withPadding, height = paddedOtherAxis)
                assertEquals(withPadding, paddedBoth.maxWidth)
                assertEquals(paddedOtherAxis, paddedBoth.maxHeight)
                // Two children with cross-axis padding fit exactly, while raising any tier cap by 1 px overflows.
                val twoChildren = Constraints.fixed(width = limit * 2, height = paddedOtherAxis)
                assertEquals(limit * 2, twoChildren.maxWidth)
                assertEquals(paddedOtherAxis, twoChildren.maxHeight)
                assertThrows(IllegalArgumentException::class.java) {
                    Constraints.fixed(width = (limit + 1) * 2, height = paddedOtherAxis)
                }
            }
        }

        val squareSide = UNBOUNDED_INTRINSIC_SIZE + CROSS_AXIS_PADDING_HEADROOM
        val square = Constraints.fixed(width = squareSide, height = squareSide)
        assertEquals(squareSide, square.maxWidth)
        assertEquals(squareSide, square.maxHeight)
    }

    @Test
    fun intrinsicCrossAxisPreservesInfinityAndClampsFiniteBounds() {
        assertEquals(0, intrinsicCrossAxis(-10))
        assertEquals(0, intrinsicCrossAxis(0))
        assertEquals(1_024, intrinsicCrossAxis(1_024))
        assertEquals(MAX_CONSTRAINTS_DIMENSION, intrinsicCrossAxis(MAX_CONSTRAINTS_DIMENSION))
        assertEquals(MAX_CONSTRAINTS_DIMENSION, intrinsicCrossAxis(MAX_CONSTRAINTS_DIMENSION + 1))
        assertEquals(MAX_CONSTRAINTS_DIMENSION, intrinsicCrossAxis(300_000))
        assertEquals(Constraints.Infinity, intrinsicCrossAxis(Constraints.Infinity))
    }

    @Test
    fun layoutSizeClampsToComposePlaceableLimit() {
        assertEquals(0, layoutSize(Long.MIN_VALUE))
        assertEquals(0, layoutSize(-1L))
        assertEquals(0, layoutSize(0L))
        assertEquals(300_000, layoutSize(300_000L))
        assertEquals(MAX_LAYOUT_DIMENSION, layoutSize(MAX_LAYOUT_DIMENSION.toLong()))
        assertEquals(MAX_LAYOUT_DIMENSION, layoutSize(MAX_LAYOUT_DIMENSION.toLong() + 100L))
        assertEquals(MAX_LAYOUT_DIMENSION, layoutSize(Long.MAX_VALUE))
    }
}
