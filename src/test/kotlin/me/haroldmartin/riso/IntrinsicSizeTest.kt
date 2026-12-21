package me.haroldmartin.riso

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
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
        val weighted = (UNBOUNDED_INTRINSIC_SIZE / 0.063f).toInt()
        assertEquals(weighted, Constraints.fixedWidth(weighted).maxWidth)
        assertTrue(intrinsicSize(total = 100_000L) > intrinsicSize(total = Constraints.Infinity.toLong()))
    }

    @Test
    fun limitsLeaveRoomForPaddingBesideEveryCrossAxis() {
        val crossAxes = listOf(
            0 to MAX_INTRINSIC_SIZE,
            8_190 to MAX_INTRINSIC_SIZE,
            8_191 to MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS,
            32_766 to MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS,
            32_767 to MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS,
            65_534 to MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS,
            65_535 to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            MAX_CONSTRAINTS_DIMENSION to MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS,
            Constraints.Infinity to MAX_INTRINSIC_SIZE,
        )

        crossAxes.forEach { (otherAxis, limit) ->
            val finite = intrinsicSize(total = Constraints.Infinity - 1L, otherAxis = otherAxis)
            assertEquals("finite limit beside $otherAxis", limit, finite)
            val unbounded = intrinsicSize(total = Constraints.Infinity.toLong(), otherAxis = otherAxis)
            assertEquals("unbounded beside $otherAxis", minOf(UNBOUNDED_INTRINSIC_SIZE, limit), unbounded)

            // Constraints throws when the two sizes together need more bits than it has.
            val withPadding = limit + 4_000
            val constraints = if (otherAxis == Constraints.Infinity) {
                Constraints.fixedWidth(withPadding)
            } else {
                Constraints.fixed(width = withPadding, height = otherAxis)
            }
            assertEquals(withPadding, constraints.maxWidth)
        }

        val square = Constraints.fixed(
            width = UNBOUNDED_INTRINSIC_SIZE + 4_000,
            height = UNBOUNDED_INTRINSIC_SIZE + 4_000,
        )
        assertEquals(square.maxWidth, square.maxHeight)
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
