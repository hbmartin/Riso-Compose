package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.node.DelegatableNode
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

    @Test
    fun `an heir that lifts leaves the drag to the other heirs until a fling ends it`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.liftAllBut(listOf(PointerId(2L)))
        assertTrue("the second finger may have the drag", fingers.pressed.single().inheritsFrom != null)
        repeat(3) { fingers.age() }
        assertTrue("and keeps it without a fling", fingers.pressed.single().inheritsFrom != null)

        fingers.press(id = PointerId(4L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(4L)))
        assertEquals("the fourth finger is next", 1, fingers.pressed.count { it.inheritsFrom != null })
        assertEquals(true, fingers.endDrag(Velocity(0f, 400f))?.hasMovedPane)
        assertTrue("the fling ends every claim", fingers.pressed.none { it.isHolding || it.inheritsFrom != null })
    }

    @Test
    fun `cancelled flings of an unknown scrollable end one holding drag each`() {
        val fingers = PaneFingers()
        for (id in listOf(PointerId(1L), PointerId(2L))) {
            fingers.press(id = id, scrollables = null)
            fingers.pullPane(id = id)
        }

        assertEquals(true, fingers.endDrag(Velocity.Zero)?.hasMovedPane)
        assertEquals(1, fingers.pressed.count { it.isHolding })
        assertEquals(true, fingers.endDrag(Velocity.Zero)?.hasMovedPane)
        assertTrue(fingers.pressed.none { it.isHolding })
        assertNull(fingers.endDrag(Velocity.Zero))
    }

    @Test
    fun `a cancelled fling ends the handed-over drag for every heir`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        assertEquals("the lifted finger moved the pane", true, fingers.endDrag(Velocity.Zero)?.hasMovedPane)
        assertTrue(fingers.pressed.none { it.isHolding || it.inheritsFrom != null })
    }

    @Test
    fun `a cancelled fling ends the drag of the finger on its scrollable`() {
        val first = object : Modifier.Node() {}
        val second = object : Modifier.Node() {}
        for (cancelled in listOf(first, second)) {
            val fingers = PaneFingers()
            fingers.press(id = PointerId(1L), scrollables = setOf(first))
            fingers.pullPane(id = PointerId(1L))
            fingers.press(id = PointerId(2L), scrollables = setOf(second))
            fingers.move(id = PointerId(2L), delta = Offset(0f, -20f), isConsumed = true)
            fingers.scroll(
                PaneScroll(delta = Offset(0f, -20f), isReachingPane = false, isPaneMoved = false, isDirect = false),
            )

            val ended = fingers.endDrag(velocity = Velocity.Zero, scrollable = cancelled)
            assertEquals(cancelled === first, ended?.hasMovedPane)
            assertEquals("only the first finger holds the pane", cancelled === second, fingers.pressed.any { it.isHolding })
        }
    }

    // The second list's cancelled fling can come before the first list's own.
    @Test
    fun `a cancelled fling leaves the fling of a finger that just lifted from another scrollable to come`() {
        val first = object : Modifier.Node() {}
        val second = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(first))
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = setOf(second))
        fingers.pullPane(id = PointerId(2L))
        fingers.liftAllBut(listOf(PointerId(2L)))

        assertNotNull(fingers.endDrag(velocity = Velocity.Zero, scrollable = second))
        assertTrue(fingers.pressed.none { it.isHolding })
        assertEquals(1, fingers.lifted.size)
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = first)?.hasMovedPane)
    }

    // The second finger rests on the list whose drag it may have taken over. The third one's drag is sure to be its own.
    @Test
    fun `a cancelled fling of an unknown scrollable ends the drag of a finger that holds the pane before an heir's`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }
        val resting = fingers.pressed.single()
        val lifted = resting.inheritsFrom
        assertNotNull(lifted)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.pullPane(id = PointerId(3L))

        assertNotNull(fingers.endDrag(Velocity.Zero))
        assertTrue(fingers.pressed.none { it.isHolding })
        assertSame("the resting finger keeps its claim", lifted, resting.inheritsFrom)
    }

    @Test
    fun `a source-less cancel releases a non-reporting scrollable before a reporting non-holding scroller`() {
        val first = object : Modifier.Node() {}
        val second = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(first))
        fingers.pullPane(id = PointerId(1L), source = null)
        fingers.press(id = PointerId(2L), scrollables = setOf(second))
        fingers.move(id = PointerId(2L), delta = Offset(0f, -20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, -20f),
                isReachingPane = false,
                isPaneMoved = false,
                isDirect = false,
                source = second,
            ),
        )

        val ended = fingers.endDrag(velocity = Velocity.Zero)
        assertEquals(true, ended?.hasMovedPane)
        assertTrue("the non-reporting holding finger must be released", fingers.pressed.none { it.isHolding })
        assertEquals(1, fingers.pressed.count { it.isScrolling })
    }

    @Test
    fun `a cancel on an outer scrollable releases the outer finger rather than an earlier inner-scrollable finger`() {
        val outer = object : Modifier.Node() {}
        val inner = object : Modifier.Node() {}
        val fingers = PaneFingers()
        // Finger 1 rests on inner (nested inside outer) and scrolls inner horizontally.
        fingers.press(id = PointerId(1L), scrollables = linkedSetOf(outer, inner))
        fingers.move(id = PointerId(1L), delta = Offset(-20f, 0f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(-20f, 0f),
                isReachingPane = false,
                isPaneMoved = false,
                isDirect = false,
                source = inner,
            ),
        )
        // Finger 2 pulls outer vertically onto the pane.
        fingers.press(id = PointerId(2L), scrollables = linkedSetOf(outer))
        fingers.pullPane(id = PointerId(2L), source = outer)

        val ended = fingers.endDrag(velocity = Velocity.Zero, scrollable = outer, sourceIsHorizontal = false)
        assertEquals(true, ended?.hasMovedPane)
        assertEquals(false, ended?.isHorizontal)
        assertTrue("outer holding finger must be released", fingers.pressed.none { it.isHolding })
        assertEquals(1, fingers.pressed.count { it.isScrolling && it.isHorizontal == true })
    }

    @Test
    fun `a stray fling from an unrelated scrollable does not release another lists finger`() {
        val first = object : Modifier.Node() {}
        val second = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(first))
        fingers.pullPane(id = PointerId(1L), source = first)

        assertNull(fingers.endDrag(velocity = Velocity.Zero, scrollable = second, sourceIsHorizontal = false))
        assertTrue("first finger must keep holding the pane", fingers.pressed.any { it.isHolding })
    }

    @Test
    fun `a spare lifted heir does not steal a confirmed lifted fingers source-less fling`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        // Spare heir (3) lifts, then another confirmed scroller (4) scrolls without holding and lifts.
        fingers.press(id = PointerId(4L), scrollables = null)
        fingers.move(id = PointerId(4L), delta = Offset(0f, -20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(delta = Offset(0f, -20f), isReachingPane = false, isPaneMoved = false, isDirect = false),
        )
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(4L)))
        fingers.liftAllBut(listOf(PointerId(2L)))

        val ended = fingers.endDrag(velocity = Velocity(0f, -300f))
        assertEquals(false, ended?.hasMovedPane)
        assertTrue("finger 2 must keep its inherited hold", fingers.pressed.single().inheritsFrom != null)
    }

    @Test
    fun `a spare lifted heir does not overwrite another drags inherited claim`() {
        val first = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(first))
        fingers.pullPane(id = PointerId(1L), source = first)
        fingers.press(id = PointerId(2L), scrollables = setOf(first))
        fingers.press(id = PointerId(3L), scrollables = setOf(first))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))

        // A direct pane drag hands off to finger 5 (which also rests on first).
        fingers.press(id = PointerId(4L), scrollables = emptySet())
        fingers.move(id = PointerId(4L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = true))
        fingers.press(id = PointerId(5L), scrollables = setOf(first))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L), PointerId(5L)))
        val directClaim = fingers.pressed.last().inheritsFrom
        assertNotNull(directClaim)

        // Lifting spare heir 3 must not overwrite finger 5's existing claim on the direct drag.
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(5L)))
        assertSame(directClaim, fingers.pressed.last().inheritsFrom)
    }

    @Test
    fun `a vertical scroll on another scrollable clears stale inheritance without dropping sibling heirs`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet())
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = true))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.press(id = PointerId(3L), scrollables = emptySet())
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))

        // Finger 2 scrolls inside the nested list rather than continuing the direct pane drag.
        fingers.move(id = PointerId(2L), delta = Offset(0f, -20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, -20f),
                isReachingPane = false,
                isPaneMoved = false,
                isDirect = false,
                source = list,
            ),
        )

        assertTrue("finger 2 must not hold the pane", fingers.pressed.none { it.isHolding })
        assertEquals("finger 3 must keep its claim on the direct drag", 1, fingers.pressed.count { it.inheritsFrom != null })
    }

    private fun PaneFingers.pullPane(id: PointerId, source: DelegatableNode? = null) {
        move(id = id, delta = Offset(0f, 30f), isConsumed = true)
        scroll(
            PaneScroll(
                delta = Offset(0f, 30f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = source,
            ),
        )
    }
}
