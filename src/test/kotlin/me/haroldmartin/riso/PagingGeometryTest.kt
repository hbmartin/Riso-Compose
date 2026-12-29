package me.haroldmartin.riso

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

// A 1000px viewport with a 100px overlap pages by 900px. The content ends at 2500px of scroll.
private const val STEP = 900
private const val MAX = 2500

class PagingGeometryTest {
    @Test
    fun `RisoPaging defaults to OnRelease and Disabled uses FollowFinger`() {
        assertEquals(RisoPageSwipeMode.OnRelease, RisoPaging().swipeMode)
        assertEquals(RisoPageSwipeMode.FollowFinger, RisoPaging.Disabled.swipeMode)
    }

    @Test
    fun `RisoPaging rejects negative and infinite overlaps`() {
        assertEquals(0.dp, RisoPaging(overlap = 0.dp).overlap)
        assertEquals(24.dp, RisoPaging(overlap = 24.dp).overlap)
        assertEquals(Dp.Unspecified, RisoPaging(overlap = Dp.Unspecified).overlap)

        listOf((-1).dp, Dp.Infinity, -Dp.Infinity).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) {
                RisoPaging(overlap = invalid)
            }
        }
    }

    @Test
    fun `a page is the viewport less the overlap, which never exceeds half the viewport`() {
        assertEquals(STEP, pageStep(viewport = 1000, overlap = 100))
        assertEquals(500, pageStep(viewport = 1000, overlap = 800))
        assertEquals(1000, pageStep(viewport = 1000, overlap = -5))
        assertEquals(1, pageStep(viewport = 0, overlap = 24))
    }

    @Test
    fun `the next page is the next whole step, and the last page ends with the content`() {
        assertEquals(STEP, nextPage(value = 0, max = MAX, step = STEP))
        assertEquals(STEP * 2, nextPage(value = STEP, max = MAX, step = STEP))
        assertEquals(STEP * 2, nextPage(value = STEP + 1, max = MAX, step = STEP))
        assertEquals(MAX, nextPage(value = STEP * 2, max = MAX, step = STEP))
        assertEquals(MAX, nextPage(value = MAX, max = MAX, step = STEP))
        assertEquals(Int.MAX_VALUE, nextPage(value = Int.MAX_VALUE - 10, max = Int.MAX_VALUE, step = STEP))
    }

    @Test
    fun `the previous page is the whole step before, and the top stays put`() {
        assertEquals(STEP * 2, previousPage(value = MAX, step = STEP))
        assertEquals(STEP, previousPage(value = STEP * 2, step = STEP))
        assertEquals(STEP, previousPage(value = STEP + 1, step = STEP))
        assertEquals(0, previousPage(value = STEP, step = STEP))
        assertEquals(0, previousPage(value = 0, step = STEP))
    }

    @Test
    fun `a slow release settles on the nearest page, including the last one`() {
        assertEquals(0, nearestPage(value = STEP / 2, max = MAX, step = STEP))
        assertEquals(STEP, nearestPage(value = STEP / 2 + 1, max = MAX, step = STEP))
        assertEquals(MAX, nearestPage(value = MAX - 10, max = MAX, step = STEP))
        assertEquals(STEP * 2, settledPage(value = STEP * 2 + 10, max = MAX, step = STEP, direction = 0))
        assertEquals(Int.MAX_VALUE, nearestPage(value = Int.MAX_VALUE - 10, max = Int.MAX_VALUE, step = STEP))
    }

    @Test
    fun `a fling settles on the next page in its direction`() {
        assertEquals(STEP * 2, settledPage(value = STEP + 10, max = MAX, step = STEP, direction = 1))
        assertEquals(STEP, settledPage(value = STEP + 10, max = MAX, step = STEP, direction = -1))
    }

    @Test
    fun `keys move a whole step without snapping and to page boundaries with it`() {
        fun key(value: Int, isForward: Boolean, snap: Boolean) =
            keyTarget(value = value, max = MAX, step = STEP, isForward = isForward, snap = snap)

        assertEquals(STEP + 10 + STEP, key(value = STEP + 10, isForward = true, snap = false))
        assertEquals(10, key(value = STEP + 10, isForward = false, snap = false))
        assertEquals(MAX, key(value = STEP * 2, isForward = true, snap = false))
        assertEquals(0, key(value = 10, isForward = false, snap = false))
        assertEquals(STEP * 2, key(value = STEP + 10, isForward = true, snap = true))
        assertEquals(STEP * 2, key(value = MAX, isForward = false, snap = true))
    }
}
