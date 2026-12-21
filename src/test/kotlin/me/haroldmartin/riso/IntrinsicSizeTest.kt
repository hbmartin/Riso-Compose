package me.haroldmartin.riso

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntrinsicSizeTest {
    @Test
    fun intrinsicSizeClampsMonotonicallyAcrossBoundaries() {
        val inputs = listOf(
            Long.MIN_VALUE to 0,
            -1L to 0,
            0L to 0,
            1L to 1,
            MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS.toLong() to MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS,
            MAX_INTRINSIC_SIZE.toLong() to MAX_INTRINSIC_SIZE,
            MAX_INTRINSIC_SIZE.toLong() + 1L to MAX_INTRINSIC_SIZE,
            32_767L to MAX_INTRINSIC_SIZE,
            MAX_CONSTRAINTS_DIMENSION.toLong() to MAX_INTRINSIC_SIZE,
            MAX_CONSTRAINTS_DIMENSION.toLong() + 1L to MAX_INTRINSIC_SIZE,
            Constraints.Infinity.toLong() to MAX_INTRINSIC_SIZE,
            Constraints.Infinity.toLong() * 2 + 100L to MAX_INTRINSIC_SIZE,
            Long.MAX_VALUE to MAX_INTRINSIC_SIZE,
        )

        var previous = 0
        inputs.forEach { (total, expected) ->
            val actual = intrinsicSize(total = total)
            assertEquals("intrinsicSize($total)", expected, actual)
            assertTrue("non-monotonic at $total: $actual < $previous", actual >= previous)
            previous = actual
        }
    }

    @Test
    fun intrinsicSizeRespectsCrossAxisBitBudgetsWithPaddingHeadroom() {
        val crossAxes = listOf(
            Constraints.Infinity to MAX_INTRINSIC_SIZE,
            0 to MAX_INTRINSIC_SIZE,
            8_190 to MAX_INTRINSIC_SIZE,
            32_766 to MAX_INTRINSIC_SIZE,
            65_534 to MAX_INTRINSIC_SIZE,
            65_535 to MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS,
            100_000 to MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS,
            MAX_CONSTRAINTS_DIMENSION to MAX_INTRINSIC_SIZE_BESIDE_WIDE_CROSS_AXIS,
        )

        var previousCap = Int.MAX_VALUE
        crossAxes.forEach { (otherAxis, expectedCap) ->
            val actual = intrinsicSize(total = Constraints.Infinity.toLong(), otherAxis = otherAxis)
            assertEquals("cap beside $otherAxis", expectedCap, actual)
            if (otherAxis != Constraints.Infinity) {
                assertTrue("cap increased with crossAxis=$otherAxis", actual <= previousCap)
                previousCap = actual
            }
            // Must fit in single-axis and dual-axis Constraints with thousands of pixels of padding headroom.
            val withPadding = actual + 4_000
            assertEquals(withPadding, Constraints.fixedWidth(withPadding).maxWidth)
            assertEquals(withPadding, Constraints.fixedHeight(withPadding).maxHeight)
            if (otherAxis == Constraints.Infinity) {
                val square = Constraints.fixed(width = withPadding, height = withPadding)
                assertEquals(withPadding, square.maxWidth)
                assertEquals(withPadding, square.maxHeight)
            } else {
                val paired = Constraints.fixed(width = withPadding, height = otherAxis)
                assertEquals(withPadding, paired.maxWidth)
                assertEquals(otherAxis, paired.maxHeight)
            }
        }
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
