package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PaneFlingsAndFingersTest {
    @Test
    fun `concurrent cutOff and job cancellation never corrupts PaneFlings running state`() {
        val executor = Executors.newSingleThreadExecutor()
        try {
            repeat(200) {
                val flings = PaneFlings()
                val job = Job()
                flings.start(job = job, isVertical = true, hasMovedPane = true)
                val ready = CountDownLatch(2)
                val future = executor.submit {
                    ready.countDown()
                    ready.await(5, TimeUnit.SECONDS)
                    job.cancel()
                }
                ready.countDown()
                ready.await(5, TimeUnit.SECONDS)
                flings.cutOff()
                future.get(5, TimeUnit.SECONDS)

                assertFalse("finished cut-off fling must not stay running", flings.isRunning)
                // Starting a new fling must immediately report isRunning == true (never stuck at negative count).
                val next = Job()
                flings.start(job = next, isVertical = true, hasMovedPane = false)
                assertTrue("subsequent fling must report running", flings.isRunning)
                flings.end(next)
                assertFalse("ended subsequent fling must stop running", flings.isRunning)
            }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `starting a fling with an already completed job does not leave isRunning true`() {
        val flings = PaneFlings()
        val job = Job().apply { complete() }
        flings.start(job = job, isVertical = true, hasMovedPane = true)
        assertFalse(flings.isRunning)
        assertFalse(flings.isMovingPane)
    }

    @Test
    fun `duplicate startGlide does not duplicate rotation slots`() {
        val flings = PaneFlings()
        val first = Job()
        val second = Job()
        flings.start(job = first, isVertical = true, hasMovedPane = false)
        flings.start(job = second, isVertical = true, hasMovedPane = false)
        flings.startGlide(first)
        flings.startGlide(first)
        flings.startGlide(second)

        val firstTurn = flings.onListScroll()
        val secondTurn = flings.onListScroll()
        assertSame(first, firstTurn?.job)
        assertSame(second, secondTurn?.job)
    }

    @Test
    fun `simultaneous lift of holding finger and resting heir leaves one lifted drag`() {
        val fingers = PaneFingers()
        val first = PointerId(1L)
        val second = PointerId(2L)
        fingers.press(id = first, scrollables = null)
        fingers.move(id = first, delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = false))
        fingers.press(id = second, scrollables = null)

        // Both pointers lift in the same event.
        fingers.liftAllBut(emptyList())
        assertEquals("only the dragging finger should be awaiting fling", 1, fingers.lifted.size)

        val ended = fingers.endDrag(Velocity(0f, 500f))
        assertNotNull(ended)
        assertEquals(true, ended?.hasMovedPane)
        assertEquals(false, ended?.isHorizontal)
        assertTrue("lifted must be empty after the single fling", fingers.lifted.isEmpty())
    }

    @Test
    fun `heir lifting without moving supersedes its lifted predecessor and keeps its vertical axis`() {
        val fingers = PaneFingers()
        val first = PointerId(1L)
        val second = PointerId(2L)
        val third = PointerId(3L)
        fingers.press(id = first, scrollables = null)
        fingers.move(id = first, delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = false))
        fingers.press(id = second, scrollables = null)
        fingers.press(id = third, scrollables = null)

        fingers.liftAllBut(listOf(second, third))
        // Both heirs lift together within MAX_FRAMES without moving.
        fingers.liftAllBut(emptyList())

        assertEquals("predecessor and sibling heir must collapse to one lifted drag", 1, fingers.lifted.size)
        // Must not be misattributed to a horizontal fling because vertical axis was inherited.
        assertNull(fingers.endDrag(Velocity(400f, 0f)))
        val ended = fingers.endDrag(Velocity(0f, 400f))
        assertNotNull(ended)
        assertEquals(true, ended?.hasMovedPane)
        assertEquals(false, ended?.isHorizontal)
        assertTrue(fingers.lifted.isEmpty())
    }

    @Test
    fun `heir that scrolls horizontally clears stale vertical inheritance`() {
        val fingers = PaneFingers()
        val first = PointerId(1L)
        val second = PointerId(2L)
        fingers.press(id = first, scrollables = null)
        fingers.move(id = first, delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = true))
        fingers.press(id = second, scrollables = null)
        fingers.liftAllBut(listOf(second))

        // Second finger starts a horizontal scroll instead of taking over the vertical drag.
        fingers.move(id = second, delta = Offset(25f, 0f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(25f, 0f), isReachingPane = false, isPaneMoved = false, isDirect = false))

        assertTrue("second finger must not remain an heir after horizontal scroll", fingers.pressed.none { it.inheritsFrom != null })
        assertTrue("second finger must not hold the pane", fingers.pressed.none { it.isHolding })
    }

    @Test
    fun `cancelled zero-velocity fling on a second list does not drop the pane-holding finger`() {
        val fingers = PaneFingers()
        val holder = PointerId(1L)
        val other = PointerId(2L)
        fingers.press(id = holder, scrollables = null)
        fingers.move(id = holder, delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = false))
        fingers.press(id = other, scrollables = null)
        fingers.move(id = other, delta = Offset(0f, -20f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, -20f), isReachingPane = false, isPaneMoved = false, isDirect = false))

        // The second list cancels under its finger while the first finger still holds the pane.
        val ended = fingers.endDrag(Velocity.Zero)
        assertNotNull(ended)
        assertEquals(false, ended?.hasMovedPane)
        assertTrue("holding finger must keep its hold on the pane", fingers.pressed.any { it.isHolding })
    }
}
