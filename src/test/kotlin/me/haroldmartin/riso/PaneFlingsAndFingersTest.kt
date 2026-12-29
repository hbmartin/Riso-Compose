package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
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

        assertTrue("second finger must not remain an heir after horizontal scroll", fingers.pressed.none { it.isHeir })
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
        assertTrue("the second finger may have the drag", fingers.pressed.single().isHeir)
        repeat(3) { fingers.age() }
        assertTrue("and keeps it without a fling", fingers.pressed.single().isHeir)

        fingers.press(id = PointerId(4L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(4L)))
        assertEquals("the fourth finger is next", 1, fingers.pressed.count { it.isHeir })
        assertEquals(true, fingers.endDrag(Velocity(0f, 400f))?.hasMovedPane)
        assertTrue("the fling ends every claim", fingers.pressed.none { it.isHolding || it.isHeir })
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
        assertTrue(fingers.pressed.none { it.isHolding || it.isHeir })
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
        val claims = resting.claims
        assertEquals(1, claims.size)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.pullPane(id = PointerId(3L))

        assertNotNull(fingers.endDrag(Velocity.Zero))
        assertTrue(fingers.pressed.none { it.isHolding })
        assertEquals("the resting finger keeps its claim", claims, resting.claims)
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
        assertTrue("finger 2 must keep its inherited hold", fingers.pressed.single().isHeir)
    }

    @Test
    fun `a spare lifted heir does not overwrite another drags inherited claim`() {
        val first = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = first)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        val initialHeirs = fingers.pressed.toList()
        assertEquals("both resting fingers must inherit the first drag", listOf(true, true), initialHeirs.map { it.isHeir })
        assertSame(initialHeirs.first().claims.single(), initialHeirs.last().claims.single())

        // A direct pane drag hands off to finger 5 (which can also inherit from first).
        fingers.press(id = PointerId(4L), scrollables = emptySet())
        fingers.move(id = PointerId(4L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(PaneScroll(delta = Offset(0f, 30f), isReachingPane = true, isPaneMoved = true, isDirect = true))
        fingers.press(id = PointerId(5L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L), PointerId(5L)))
        val directClaim = fingers.pressed.last().claims.single()

        // Lifting spare heir 3 must not overwrite finger 5's existing claim on the direct drag.
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(5L)))
        val finger5Claims = fingers.pressed.last().claims
        assertTrue("finger 5 must keep its direct claim", directClaim in finger5Claims)
        assertEquals("finger 5 also tracks the spare heir's drag separately", 2, finger5Claims.size)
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
        assertEquals("finger 3 must keep its claim on the direct drag", 1, fingers.pressed.count { it.isHeir })
    }

    // The first finger's scrollable takes its moves without scrolling. The first scroll of a drag is shorter than its
    // move, so the distance fits both fingers.
    @Test
    fun `the first scroll of a list goes to the finger on it rather than to an earlier one`() {
        val other = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(other))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        for (id in listOf(PointerId(1L), PointerId(2L))) {
            fingers.move(id = id, delta = Offset(0f, 30f), isConsumed = true)
        }
        fingers.scrollInside(delta = Offset(0f, 12f), source = list)
        assertEquals("only the finger on the list scrolls", listOf(false, true), fingers.pressed.map { it.isScrolling })
        fingers.pullPane(id = PointerId(2L), source = list)

        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertTrue("the cancelled list's finger must let go", fingers.pressed.none { it.isHolding })
    }

    @Test
    fun `a nested rows scroll does not go to a finger that moves as far sideways on the outer list`() {
        val outer = object : Modifier.Node() {}
        val row = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = linkedSetOf(outer))
        fingers.press(id = PointerId(2L), scrollables = linkedSetOf(outer, row))
        fingers.move(id = PointerId(1L), delta = Offset(-20f, 30f), isConsumed = true)
        fingers.move(id = PointerId(2L), delta = Offset(-20f, 0f), isConsumed = true)
        fingers.scrollInside(delta = Offset(-20f, 0f), source = row)
        fingers.scrollPane(source = outer)

        assertEquals(listOf(true, false), fingers.pressed.map { it.isHolding })
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = outer)?.hasMovedPane)
        assertTrue("the cancelled list's finger must let go", fingers.pressed.none { it.isHolding })
    }

    @Test
    fun `a scroll of a list that no moving finger is on goes to none of them`() {
        val first = object : Modifier.Node() {}
        val second = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(first))
        fingers.press(id = PointerId(2L), scrollables = setOf(second))
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = second)

        assertTrue(fingers.pressed.none { it.isScrolling || it.isHolding })
    }

    // An overscroll effect that is drawn apart from its scrollable has a node that no finger was pressed on.
    @Test
    fun `a cancelled fling frees the finger of a scrollable whose effect is drawn elsewhere`() {
        val list = object : Modifier.Node() {}
        val effect = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list))
        fingers.pullPane(id = PointerId(1L), source = effect)

        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = effect)?.hasMovedPane)
        assertTrue(fingers.pressed.none { it.isHolding })
    }

    @Test
    fun `a cancelled fling frees the finger of a list that got another overscroll effect during the drag`() {
        val list = ListNode()
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list.nestedScroll))
        fingers.pullPane(id = PointerId(1L), source = list.effect)
        list.replaceEffect()

        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list.effect)?.hasMovedPane)
        assertTrue(fingers.pressed.none { it.isHolding })
    }

    @Test
    fun `a finger that is handed two drags keeps the pane when it scrolls on with the second`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = fingersWithTwoClaims(pane = pane, list = list)

        fingers.move(id = PointerId(3L), delta = Offset(0f, -20f), isConsumed = true)
        fingers.scrollInside(delta = Offset(0f, -20f), source = list)
        val finger = fingers.pressed.single()
        assertTrue("the list's drag had moved the pane", finger.isHolding && finger.hasMovedPane)
        assertFalse("a finger drags one scrollable", finger.isHeir)

        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertFalse(finger.isHolding)
    }

    @Test
    fun `a cancelled fling ends one of two drags handed to a finger`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        for (cancelled in listOf(listOf(pane, list), listOf(list, pane))) {
            val fingers = fingersWithTwoClaims(pane = pane, list = list)
            val finger = fingers.pressed.single()

            assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = cancelled.first())?.hasMovedPane)
            assertEquals("the other drag is still to end", 1, finger.claims.size)
            assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = cancelled.last())?.hasMovedPane)
            assertFalse(finger.isHeir)
        }
    }

    @Test
    fun `a finger that lifts with two drags handed to it leaves a fling of each to come`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = fingersWithTwoClaims(pane = pane, list = list)
        fingers.press(id = PointerId(4L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(4L)))

        assertEquals(2, fingers.lifted.size)
        assertEquals("the fourth finger may have both by now", 2, fingers.pressed.single().claims.size)
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = pane)?.hasMovedPane)
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
        assertTrue(fingers.lifted.isEmpty())
        assertFalse(fingers.pressed.single().isHeir)
    }

    @Test
    fun `a lists scroll goes to an idle finger on it rather than to an earlier heir of the pane`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet())
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = pane, isDirect = true)
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }

        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        // The nested list dispatches before the pane; finger 3 (idle) must take it so finger 2 keeps its pane claim.
        fingers.scrollInside(delta = Offset(0f, 30f), source = list)
        val pressed = fingers.pressed.toList()
        assertTrue("finger 2 must keep its pane claim", pressed.first().isHeir && !pressed.first().isScrolling)
        assertTrue("finger 3 must take the list scroll", pressed.last().isScrolling && !pressed.last().isHolding)

        fingers.scrollPane(source = pane, isDirect = true)
        assertTrue("finger 2 must now hold the pane", pressed.first().isHolding && !pressed.first().isHeir)
    }

    @Test
    fun `cancelling one of a resting heirs claims keeps its waiting move for the other`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = fingersWithTwoClaims(pane = pane, list = list)
        val finger = fingers.pressed.single()

        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertEquals(1, finger.claims.size)

        fingers.scrollPane(source = pane, isDirect = true)
        assertTrue("the queued move must still confirm the pane drag", finger.isHolding && finger.hasMovedPane)
        assertFalse(finger.isHeir)
    }

    @Test
    fun `a flicking heir with two claims that lifts before its scroll leaves both flings to match`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = fingersWithTwoClaims(pane = pane, list = list)
        fingers.press(id = PointerId(4L), scrollables = null)
        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.liftAllBut(listOf(PointerId(4L)))

        // Late scroll from the flick confirms the pane drag without overwriting the lifted list drag.
        fingers.scrollPane(source = pane, isDirect = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = pane)?.hasMovedPane)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertFalse("finger 4 must have no stale claim once both drags end", fingers.pressed.single().isHeir)
    }

    @Test
    fun `a horizontal cancelled fling does not clear a resting heirs vertical claim`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }

        assertNull(fingers.endDrag(velocity = Velocity.Zero, scrollable = null, sourceIsHorizontal = true))
        assertTrue("the resting heir must keep its vertical claim", fingers.pressed.single().isHeir)
    }

    @Test
    fun `a cancelled fling prefers a finger known to scroll its list over an earlier source-less finger`() {
        val outer = object : Modifier.Node() {}
        val inner = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = linkedSetOf(outer, inner))
        fingers.pullPane(id = PointerId(1L), source = null)
        fingers.press(id = PointerId(2L), scrollables = linkedSetOf(outer, inner))
        fingers.move(id = PointerId(2L), delta = Offset(0f, -20f), isConsumed = true)
        fingers.scrollInside(delta = Offset(0f, -20f), source = inner)

        val ended = fingers.endDrag(velocity = Velocity.Zero, scrollable = inner, sourceIsHorizontal = false)
        assertEquals(false, ended?.hasMovedPane)
        assertTrue("finger 1 must keep holding the pane", fingers.pressed.first().isHolding)
        assertFalse("finger 2 must be released", fingers.pressed.last().isScrolling)
    }

    @Test
    fun `a source-less outer drag is not claimed by a scroll of an inner list the first finger was not on`() {
        val outer = object : Modifier.Node() {}
        val inner = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(outer))
        fingers.pullPane(id = PointerId(1L), source = null)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }
        assertTrue(fingers.pressed.single().isHeir)

        fingers.move(id = PointerId(2L), delta = Offset(0f, -20f), isConsumed = true)
        fingers.scrollInside(delta = Offset(0f, -20f), source = inner)
        val finger = fingers.pressed.single()
        assertFalse("finger 2 must not inherit the outer pane hold from inner's scroll", finger.isHolding)
        assertFalse(finger.isHeir)
    }

    // Compose lets a list follow the finger that was pressed on it first, and consumes only that finger's moves.
    @Test
    fun `a lists scroll goes to the heir whose move it consumed rather than to an idle finger`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet())
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = pane, isDirect = true)
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = false)
        fingers.scrollInside(delta = Offset(0f, 30f), source = list)
        assertEquals("only finger 2 scrolls", listOf(true, false), fingers.pressed.map { it.isScrolling })
    }

    @Test
    fun `an heir that lifts keeps the claim of one that lifted before its scroll up to date`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        for (id in 2L..4L) fingers.press(id = PointerId(id), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L), PointerId(4L)))
        repeat(3) { fingers.age() }

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.liftAllBut(listOf(PointerId(3L), PointerId(4L)))
        fingers.liftAllBut(listOf(PointerId(4L)))
        // Finger 2 had the drag, so finger 3 had none.
        fingers.scrollPane(source = list)
        assertEquals(1, fingers.lifted.size)
        assertEquals(1, fingers.pressed.single().claims.size)

        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
        assertFalse("the only drag has ended", fingers.pressed.single().isHeir)
    }

    @Test
    fun `cancelling the only claim of a resting heir drops its waiting move`() {
        val list = object : Modifier.Node() {}
        val other = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        fingers.pullPane(id = PointerId(3L), source = other)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a fling drops the waiting move of the lifted heir whose drag it ended`() {
        val list = object : Modifier.Node() {}
        val other = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }
        fingers.press(id = PointerId(3L), scrollables = null)

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.liftAllBut(listOf(PointerId(3L)))
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
        assertTrue("the spent lifted heir must be cleared", fingers.lifted.isEmpty())
        fingers.pullPane(id = PointerId(3L), source = other)
        assertTrue("finger 3 must hold the pane", fingers.pressed.single().isHolding)
    }

    @Test
    fun `a fling keeps the waiting move of a finger that is still down`() {
        val list = object : Modifier.Node() {}
        val other = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L)))

        // Finger 2 starts to drag another list before the first finger's fling comes.
        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
        fingers.scrollPane(source = other)
        assertTrue("finger 2 must hold the pane", fingers.pressed.single().isHolding)
    }

    @Test
    fun `a lists scroll goes to a finger on it before one that was only pressed beside it`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        repeat(2) {
            fingers.move(id = PointerId(1L), delta = Offset(20f, 30f), isConsumed = true)
            fingers.pullPane(id = PointerId(2L), source = list)
        }
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a finger beside a list can scroll it while the finger on it rests`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.pullPane(id = PointerId(1L), source = list)
        assertEquals("only finger 1 holds the pane", listOf(true, false), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a lists scroll goes to a matching move beside it rather than a slight drag on it`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))

        // First move loses touch slop; second move matches exact distance.
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.move(id = PointerId(2L), delta = Offset(20f, 1f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.move(id = PointerId(2L), delta = Offset(20f, 1f), isConsumed = true)
        fingers.scrollPane(source = list)
        assertEquals("only finger 1 holds the pane", listOf(true, false), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a lists first scroll goes to a covering move on it before an exact match beside it`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))

        // Finger 1 moves by the post-slop scroll distance on a nearby control, while finger 2 crosses touch slop.
        fingers.move(id = PointerId(1L), delta = Offset(20f, 12f), isConsumed = true)
        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a finger beside a list with an unknown scroll source still ends its drag on fling and cancel`() {
        val list = object : Modifier.Node() {}
        val flung = PaneFingers()
        flung.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        flung.pullPane(id = PointerId(1L), source = null)
        flung.liftAllBut(emptyList())
        assertEquals(true, flung.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)

        val cancelled = PaneFingers()
        cancelled.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        cancelled.pullPane(id = PointerId(1L), source = null)
        assertEquals(true, cancelled.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertFalse("the cancelled beside finger must let go", cancelled.pressed.single().isHolding)
    }

    @Test
    fun `a fling prefers a finger directly on a list over one beside it when scroll sources are unknown`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.pullPane(id = PointerId(1L), source = null)
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 30f),
                isReachingPane = false,
                isPaneMoved = false,
                isDirect = false,
                source = null,
            ),
        )
        fingers.liftAllBut(emptyList())
        assertEquals(false, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
    }

    @Test
    fun `cancelling a direct drag keeps a sibling heirs waiting move on another scrollable`() {
        val pane = object : Modifier.Node() {}
        val other = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet())
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = pane, isDirect = true)
        fingers.press(id = PointerId(2L), scrollables = emptySet())
        fingers.press(id = PointerId(3L), scrollables = setOf(other))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = pane)?.hasMovedPane)
        fingers.scrollPane(source = other)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a fling keeps a lifted heirs waiting move when it is on another scrollable`() {
        val pane = object : Modifier.Node() {}
        val other = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet())
        fingers.move(id = PointerId(1L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = pane, isDirect = true)
        fingers.press(id = PointerId(2L), scrollables = setOf(other))
        fingers.liftAllBut(listOf(PointerId(2L)))

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.liftAllBut(emptyList())
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = pane)?.hasMovedPane)
        fingers.scrollPane(source = other)
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = other)?.hasMovedPane)
    }

    // Compose starts such a drag with the whole distance since the press, less the touch slop.
    @Test
    fun `a lists first scroll goes to the finger on it that a control let go of rather than to one beside it`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        for (distance in listOf(15f, 18f)) {
            fingers.move(id = PointerId(1L), delta = Offset(0f, 40f), isConsumed = true, touchSlop = 8f)
            fingers.move(id = PointerId(2L), delta = Offset(0f, distance), isConsumed = true, touchSlop = 8f)
        }
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 25f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // The control's finger drifted earlier, so that it is now as far from its press as the one that starts the pull.
    @Test
    fun `a lists first scroll goes to the finger beside it that pulls it when a control in it travelled as far`() {
        for ((drift, lastMove) in listOf(15f to -3f, 12f to 0f, 9f to 3f)) {
            val list = object : Modifier.Node() {}
            val fingers = PaneFingers()
            fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
            fingers.press(id = PointerId(2L), scrollables = setOf(list))
            fingers.move(id = PointerId(2L), delta = Offset(20f, drift), isConsumed = true, touchSlop = 8f)
            repeat(3) { fingers.age() }

            fingers.move(id = PointerId(1L), delta = Offset(0f, 12f), isConsumed = true, touchSlop = 8f)
            fingers.move(id = PointerId(2L), delta = Offset(5f, lastMove), isConsumed = true, touchSlop = 8f)
            fingers.scroll(
                PaneScroll(
                    delta = Offset(0f, 4f),
                    isReachingPane = true,
                    isPaneMoved = true,
                    isDirect = false,
                    source = list,
                ),
            )
            assertEquals("only finger 1 holds the pane", listOf(true, false), fingers.pressed.map { it.isHolding })
        }
    }

    @Test
    fun `a fling goes to the heir of its lists drag rather than to a finger beside the list`() {
        val outer = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = setOf(outer), beside = setOf(list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(delta = Offset(0f, 20f), isReachingPane = false, isPaneMoved = false, isDirect = false),
        )
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.liftAllBut(emptyList())
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
        assertEquals(false, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = null)?.hasMovedPane)
    }

    @Test
    fun `a fling goes to the heir beside its list rather than to another finger beside the list`() {
        val outer = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = setOf(outer), beside = setOf(list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(delta = Offset(0f, 20f), isReachingPane = false, isPaneMoved = false, isDirect = false),
        )
        fingers.press(id = PointerId(3L), scrollables = setOf(outer), beside = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.liftAllBut(emptyList())
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
    }

    @Test
    fun `the waiting move of a heir whose drag was cancelled does not take another fingers scroll of the pane`() {
        val list = object : Modifier.Node() {}
        val row = object : Modifier.Node() {}
        val fingers = fingersWithACancelledDrag(list = list, row = row)

        fingers.press(id = PointerId(3L), scrollables = emptySet())
        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = object : Modifier.Node() {}, isDirect = true)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `the waiting move of a heir whose drag was cancelled does not take another fingers scroll of that list`() {
        val list = object : Modifier.Node() {}
        val row = object : Modifier.Node() {}
        val fingers = fingersWithACancelledDrag(list = list, row = row)

        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.pullPane(id = PointerId(3L), source = list)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `the waiting move of a heir whose drag was cancelled can still scroll a row in that list`() {
        val list = object : Modifier.Node() {}
        val row = object : Modifier.Node() {}
        val fingers = fingersWithACancelledDrag(list = list, row = row)

        fingers.scrollPane(source = row)
        assertTrue("finger 2 must hold the pane", fingers.pressed.single().isHolding)
    }

    @Test
    fun `a lists first scroll goes to the finger beside it that starts the drag rather than a covering move on a control in it`() {
        for (drift in listOf(0f, 10f)) {
            val list = object : Modifier.Node() {}
            val fingers = PaneFingers()
            fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
            fingers.press(id = PointerId(2L), scrollables = setOf(list))
            if (drift != 0f) {
                fingers.move(id = PointerId(2L), delta = Offset(20f, drift), isConsumed = true, touchSlop = 8f)
                repeat(3) { fingers.age() }
            }

            fingers.move(id = PointerId(1L), delta = Offset(0f, 12f), isConsumed = true, touchSlop = 8f)
            fingers.move(id = PointerId(2L), delta = Offset(5f, 5f), isConsumed = true, touchSlop = 8f)
            fingers.scroll(
                PaneScroll(
                    delta = Offset(0f, 4f),
                    isReachingPane = true,
                    isPaneMoved = true,
                    isDirect = false,
                    source = list,
                ),
            )
            assertEquals("only finger 1 holds the pane", listOf(true, false), fingers.pressed.map { it.isHolding })
        }
    }

    @Test
    fun `a lists first scroll goes to the finger on it that a control let go of rather than an exact move beside it`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 10f), isConsumed = true, touchSlop = 8f)
        fingers.move(id = PointerId(1L), delta = Offset(0f, 12f), isConsumed = true, touchSlop = 8f)
        fingers.move(id = PointerId(2L), delta = Offset(0f, 10f), isConsumed = true, touchSlop = 8f)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a pressed heir beside a list keeps the lists scroll ahead of a finger on a control in it`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.pullPane(id = PointerId(2L), source = list)
        fingers.press(id = PointerId(3L), scrollables = emptySet(), beside = setOf(list))
        fingers.liftAllBut(listOf(PointerId(1L), PointerId(3L)))
        repeat(3) { fingers.age() }
        assertEquals("only finger 3 is an heir", listOf(false, true), fingers.pressed.map { it.isHeir })

        fingers.move(id = PointerId(1L), delta = Offset(0f, 20f), isConsumed = true)
        fingers.move(id = PointerId(3L), delta = Offset(0f, 20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 20f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a fling goes to the heir of its lists drag rather than to another finger on the list with an unknown source`() {
        val outer = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = linkedSetOf(outer, list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 20f), isConsumed = true)
        fingers.scroll(
            PaneScroll(delta = Offset(0f, 20f), isReachingPane = false, isPaneMoved = false, isDirect = false),
        )
        fingers.press(id = PointerId(3L), scrollables = linkedSetOf(outer, list))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.liftAllBut(emptyList())
        assertEquals(true, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = list)?.hasMovedPane)
        assertEquals(false, fingers.endDrag(velocity = Velocity(0f, 400f), scrollable = null)?.hasMovedPane)
    }

    @Test
    fun `cancelling one claim of a multi-claim heir stops its waiting move from taking that lists scroll`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val row = object : Modifier.Node() {}
        val fingers = fingersWithTwoClaims(pane = pane, list = list, scrollables = linkedSetOf(list, row))

        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertEquals(1, fingers.pressed.single().claims.size)

        fingers.press(id = PointerId(4L), scrollables = setOf(list))
        fingers.pullPane(id = PointerId(4L), source = list)
        assertEquals("only finger 4 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })

        fingers.scrollPane(source = pane, isDirect = true)
        assertEquals("finger 3 confirms its remaining direct claim", listOf(true, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `cancelling the direct claim of a multi-claim heir stops its waiting move from taking a direct scroll`() {
        val pane = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val row = object : Modifier.Node() {}
        val fingers = fingersWithTwoClaims(pane = pane, list = list, scrollables = linkedSetOf(list, row))

        fingers.move(id = PointerId(3L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = pane)?.hasMovedPane)
        assertEquals(1, fingers.pressed.single().claims.size)

        fingers.press(id = PointerId(4L), scrollables = emptySet())
        fingers.move(id = PointerId(4L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = pane, isDirect = true)
        assertEquals("only finger 4 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })

        fingers.scrollPane(source = list)
        assertEquals("finger 3 confirms its remaining list claim", listOf(true, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a finger whose drag of a list ended does not start another one there with its old travel`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list))
        fingers.move(id = PointerId(1L), delta = Offset(0f, 20f), isConsumed = true, touchSlop = 8f)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)

        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.move(id = PointerId(2L), delta = Offset(0f, 15f), isConsumed = true, touchSlop = 8f)
        fingers.move(id = PointerId(1L), delta = Offset(5f, 0f), isConsumed = true, touchSlop = 8f)
        fingers.move(id = PointerId(2L), delta = Offset(0f, 5f), isConsumed = true, touchSlop = 8f)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = list,
            ),
        )
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `an heir on a list keeps the lists drag from an earlier heir beside it that moves alike`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }
        assertEquals("both are heirs", listOf(true, true), fingers.pressed.map { it.isHeir })

        fingers.moveDown(id = 2L, distance = 20f)
        fingers.moveDown(id = 3L, distance = 20f)
        fingers.scrollList(distance = 20f, source = list)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // Compose starts the outer drag with all that the finger moved since it was pressed, even back a little.
    @Test
    fun `an outer list that picks a finger up after its inner drag was cancelled starts with its whole travel`() {
        for ((own, other) in listOf(5f to 60f, -1f to 5f)) {
            val outer = object : Modifier.Node() {}
            val inner = object : Modifier.Node() {}
            val fingers = PaneFingers()
            fingers.press(id = PointerId(1L), scrollables = linkedSetOf(outer, inner))
            fingers.press(id = PointerId(2L), scrollables = setOf(outer))
            fingers.moveDown(id = 1L, distance = 40f)
            fingers.scrollInside(delta = Offset(0f, 32f), source = inner)
            assertEquals(false, fingers.endDrag(velocity = Velocity.Zero, scrollable = inner)?.hasMovedPane)
            repeat(3) { fingers.age() }

            fingers.moveDown(id = 1L, distance = own)
            fingers.moveDown(id = 2L, distance = other)
            fingers.scrollList(distance = 32f + own, source = outer)
            assertEquals("only finger 1 pulls ($own)", listOf(true, false), fingers.pressed.map { it.isHolding })
        }
    }

    // The list keeps the distance it saw of the first finger, and doesn't count what the next one moved before that.
    @Test
    fun `a list that goes on with its next finger before touch slop starts from the first ones lift`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.moveDown(id = 1L, distance = 2f, isConsumed = false)
        fingers.moveDown(id = 3L, distance = 5f, isConsumed = false)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        fingers.moveDown(id = 2L, distance = 14f)
        fingers.moveDown(id = 3L, distance = 12f)
        fingers.scrollList(distance = 6f, source = list)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // One of three fingers always stays down, so none of them starts from scratch.
    @Test(timeout = 10_000L)
    fun `fingers that kept replacing each other on a list leave the next drag quick to match`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        val lastId = 60L
        for (id in 1L..lastId) {
            fingers.press(id = PointerId(id), scrollables = setOf(list))
            fingers.moveDown(id = id, distance = 1f, isConsumed = false)
            fingers.liftAllBut(((id - 1).coerceAtLeast(1L)..id).map(::PointerId))
            repeat(3) { fingers.age() }
        }
        assertTrue("only direct handovers are kept", fingers.pressed.all { it.handovers.size <= 2 })

        fingers.moveDown(id = lastId, distance = 20f)
        fingers.scrollList(distance = 13f, source = list)
        assertEquals("only the last finger pulls", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // Something around the pane, such as a collapsing toolbar, takes the rest of the second finger's move.
    @Test
    fun `a finger that drags a list keeps its shortened scroll from one beside it that seems to start a drag`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.moveDown(id = 2L, distance = 30f)
        fingers.scrollList(distance = 22f, source = list)

        fingers.moveDown(id = 1L, distance = 12f)
        fingers.moveDown(id = 2L, distance = 10f)
        fingers.scrollList(distance = 4f, source = list)
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // Compose reports a scroll without distance for the press that catches a glide, and only the first finger on a list
    // can catch one.
    @Test
    fun `a finger that caught a glide beside a list keeps its scroll from a control in it that travelled as far`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = emptySet(), beside = setOf(list))
        fingers.moveDown(id = 1L, distance = 0f)
        fingers.scrollList(distance = 0f, source = list)
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.moveDown(id = 2L, distance = 18f)
        repeat(3) { fingers.age() }

        fingers.moveDown(id = 1L, distance = 12f)
        fingers.moveDown(id = 2L, distance = 2f)
        fingers.scrollList(distance = 12f, source = list)
        assertEquals("only finger 1 holds the pane", listOf(true, false), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a lifted confirmed dragger keeps its shortened pending scroll ahead of an unconfirmed heir`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.moveDown(id = 1L, distance = 30f)
        fingers.scrollList(distance = 22f, source = list)

        fingers.moveDown(id = 1L, distance = 10f)
        fingers.moveDown(id = 2L, distance = 15f)
        fingers.liftAllBut(listOf(PointerId(2L)))
        assertEquals("finger 2 is an heir", listOf(true), fingers.pressed.map { it.isHeir })
        // Toolbar shortens finger 1's pending scroll to 4f; finger 2 is only an unconfirmed heir.
        fingers.scrollList(distance = 4f, source = list)
        assertEquals("unconfirmed heir does not hold the pane", listOf(false), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a finger dragging a list keeps its shortened scroll from a control inside the list matching an exact start`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.moveDown(id = 2L, distance = 30f)
        fingers.scrollList(distance = 22f, source = list)

        fingers.moveDown(id = 1L, distance = 12f)
        fingers.moveDown(id = 2L, distance = 10f)
        fingers.scrollList(distance = 4f, source = list)
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `an heir beside a list keeps its shortened scroll from a later non-heir beside the list`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.moveDown(id = 1L, distance = 30f)
        fingers.scrollList(distance = 22f, source = list)
        fingers.press(id = PointerId(2L), scrollables = emptySet(), beside = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L)))
        fingers.press(id = PointerId(3L), scrollables = emptySet(), beside = setOf(list))
        repeat(3) { fingers.age() }
        assertEquals("only finger 2 is an heir", listOf(true, false), fingers.pressed.map { it.isHeir })

        fingers.moveDown(id = 2L, distance = 10f)
        fingers.moveDown(id = 3L, distance = 12f)
        fingers.scrollList(distance = 4f, source = list)
        assertEquals("only finger 2 holds the pane", listOf(true, false), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `an earlier heir on a control inside a list cannot steal a continued drag via touch slop coincidence`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = setOf(list))
        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }
        assertEquals("both are heirs", listOf(true, true), fingers.pressed.map { it.isHeir })

        // Finger 2's 28f would match 20f + 8f touch slop if heirs were allowed to match isStartOf.
        fingers.moveDown(id = 2L, distance = 28f)
        fingers.moveDown(id = 3L, distance = 20f)
        fingers.scrollList(distance = 20f, source = list)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a finger whose source-less drag ended does not start another one with its old travel`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.moveDown(id = 1L, distance = 20f)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = null,
            ),
        )
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = null)?.hasMovedPane)

        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.moveDown(id = 2L, distance = 15f)
        fingers.move(id = PointerId(1L), delta = Offset(5f, 0f), isConsumed = true, touchSlop = 8f)
        fingers.moveDown(id = 2L, distance = 5f)
        fingers.scroll(
            PaneScroll(
                delta = Offset(0f, 12f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = null,
            ),
        )
        assertEquals("only finger 2 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a cancelled drag on an unconfirmed heir blocks that list from starting again on a later move`() {
        val outer = object : Modifier.Node() {}
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = linkedSetOf(outer, list))
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }
        assertEquals("finger 2 is an heir", listOf(true), fingers.pressed.map { it.isHeir })

        fingers.moveDown(id = 2L, distance = 20f)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        repeat(3) { fingers.age() }

        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.moveDown(id = 3L, distance = 15f)
        fingers.move(id = PointerId(2L), delta = Offset(5f, 0f), isConsumed = true, touchSlop = 8f)
        fingers.moveDown(id = 3L, distance = 5f)
        fingers.scrollList(distance = 12f, source = list)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `handover baseline excludes a surviving fingers simultaneous delta on the lift event`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(list))
        fingers.press(id = PointerId(2L), scrollables = emptySet(), beside = setOf(list))
        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.moveDown(id = 1L, distance = 2f, isConsumed = false)
        // Finger 3 moves 5f on the exact event where finger 1 lifts; Compose ignores that delta on the switch event.
        fingers.liftAllBut(
            ids = listOf(PointerId(2L), PointerId(3L)),
            deltas = mapOf(PointerId(2L) to Offset.Zero, PointerId(3L) to Offset(0f, 5f)),
        )
        fingers.moveDown(id = 3L, distance = 5f, isConsumed = false)
        repeat(3) { fingers.age() }

        fingers.moveDown(id = 2L, distance = 14f)
        fingers.moveDown(id = 3L, distance = 12f)
        fingers.scrollList(distance = 6f, source = list)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // The first finger's list never saw the second finger, so the first one's travel isn't part of a drag with it.
    @Test
    fun `a source-less drag does not start with the travel of a lifted finger on another list`() {
        val lists = List(3) { object : Modifier.Node() {} }
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = setOf(lists[0]))
        fingers.press(id = PointerId(2L), scrollables = setOf(lists[1]))
        fingers.press(id = PointerId(3L), scrollables = setOf(lists[2]))
        fingers.moveDown(id = 1L, distance = 6f, isConsumed = false)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }

        // Finger 2's 14f would match 12f + 8f touch slop with the 6f of finger 1.
        fingers.moveDown(id = 2L, distance = 14f)
        fingers.moveDown(id = 3L, distance = 20f)
        fingers.scrollList(distance = 12f, source = null)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a source-less drag starts with the travel of a lifted finger that may have been on the same list`() {
        val list = object : Modifier.Node() {}
        val other = object : Modifier.Node() {}
        val pressedOn = listOf(setOf(list) to setOf(list), null to setOf(list), setOf(list) to null)
        for ((first, third) in pressedOn) {
            val fingers = PaneFingers()
            fingers.press(id = PointerId(1L), scrollables = first)
            fingers.press(id = PointerId(2L), scrollables = setOf(other))
            fingers.press(id = PointerId(3L), scrollables = third)
            fingers.moveDown(id = 1L, distance = 6f, isConsumed = false)
            fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
            repeat(3) { fingers.age() }

            fingers.moveDown(id = 2L, distance = 15f)
            fingers.moveDown(id = 3L, distance = 14f)
            fingers.scrollList(distance = 12f, source = null)
            assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
        }
    }

    // The third finger may have been handed the first one's drag, but it starts one of its own. A move that nothing
    // consumes shows that it wasn't.
    @Test
    fun `a possible heir of a source-less drag can start a source-less drag of its own`() {
        for (unconsumed in listOf(0f, 4f)) {
            val fingers = PaneFingers()
            fingers.press(id = PointerId(1L), scrollables = null)
            fingers.pullPane(id = PointerId(1L))
            fingers.press(id = PointerId(2L), scrollables = null)
            fingers.press(id = PointerId(3L), scrollables = null)
            fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
            repeat(3) { fingers.age() }
            assertEquals("both are heirs", listOf(true, true), fingers.pressed.map { it.isHeir })
            fingers.moveDown(id = 3L, distance = unconsumed, isConsumed = false)
            repeat(3) { fingers.age() }

            fingers.moveDown(id = 2L, distance = 15f)
            fingers.moveDown(id = 3L, distance = 20f - unconsumed)
            fingers.scrollList(distance = 12f, source = null)
            assertEquals(
                "only finger 3 holds the pane ($unconsumed)",
                listOf(false, true),
                fingers.pressed.map { it.isHolding },
            )
        }
    }

    // The third finger wasn't handed the first one's drag, and the list that saw it go on with the fourth one.
    @Test
    fun `a source-less drag starts with the travel of a lifted finger that lost its claim to another one`() {
        val list = object : Modifier.Node() {}
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = setOf(list))
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        fingers.press(id = PointerId(4L), scrollables = setOf(list))
        fingers.moveDown(id = 3L, distance = 4f, isConsumed = false)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(4L)))
        repeat(3) { fingers.age() }

        fingers.moveDown(id = 2L, distance = 15f)
        fingers.moveDown(id = 4L, distance = 16f)
        fingers.scrollList(distance = 12f, source = null)
        assertEquals("only finger 4 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `an earlier heir cannot steal a continued source-less drag via touch slop coincidence`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L), PointerId(3L)))
        repeat(3) { fingers.age() }
        assertEquals("both are heirs", listOf(true, true), fingers.pressed.map { it.isHeir })

        // Finger 2's 28f also matches 20f + 8f touch slop, but only if another scrollable starts to drag it.
        fingers.moveDown(id = 2L, distance = 28f)
        fingers.moveDown(id = 3L, distance = 20f)
        fingers.scrollList(distance = 20f, source = null)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    // A control took the third finger's first moves, so its list starts with more than its last move.
    @Test
    fun `an heir that may start a source-less drag leaves it to a finger that starts one for certain`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L))
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.liftAllBut(listOf(PointerId(2L)))
        fingers.press(id = PointerId(3L), scrollables = null)
        fingers.moveDown(id = 3L, distance = 20f)
        repeat(3) { fingers.age() }
        assertEquals("only finger 2 is an heir", listOf(true, false), fingers.pressed.map { it.isHeir })

        fingers.moveDown(id = 2L, distance = 26f)
        fingers.moveDown(id = 3L, distance = 6f)
        fingers.scrollList(distance = 18f, source = null)
        assertEquals("only finger 3 holds the pane", listOf(false, true), fingers.pressed.map { it.isHolding })
    }

    @Test
    fun `a source-less outer drag that picks a finger up after its inner one was cancelled starts with its travel`() {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.moveDown(id = 1L, distance = 40f)
        fingers.scrollList(distance = 32f, source = null)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero)?.hasMovedPane)
        repeat(3) { fingers.age() }

        fingers.moveDown(id = 2L, distance = 60f)
        fingers.moveDown(id = 1L, distance = 5f)
        fingers.scrollList(distance = 37f, source = null)
        assertEquals("only finger 1 pulls", listOf(true, false), fingers.pressed.map { it.isHolding })
    }

    // The second finger rests on a row in the list and takes over the first one's drag of the list. That drag is
    // cancelled after the second finger moved, and before anything scrolled.
    private fun fingersWithACancelledDrag(list: DelegatableNode, row: DelegatableNode): PaneFingers {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = linkedSetOf(list, row))
        fingers.liftAllBut(listOf(PointerId(2L)))
        repeat(3) { fingers.age() }

        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        assertEquals(true, fingers.endDrag(velocity = Velocity.Zero, scrollable = list)?.hasMovedPane)
        assertFalse(fingers.pressed.single().isHeir)
        return fingers
    }

    // The first finger pulls the pane with the list, the second one drags the pane itself, and both lift while the third
    // one rests on the list.
    private fun fingersWithTwoClaims(
        pane: DelegatableNode,
        list: DelegatableNode,
        scrollables: Set<DelegatableNode>? = null,
    ): PaneFingers {
        val fingers = PaneFingers()
        fingers.press(id = PointerId(1L), scrollables = null)
        fingers.pullPane(id = PointerId(1L), source = list)
        fingers.press(id = PointerId(2L), scrollables = null)
        fingers.move(id = PointerId(2L), delta = Offset(0f, 30f), isConsumed = true)
        fingers.scrollPane(source = pane, isDirect = true)
        fingers.press(id = PointerId(3L), scrollables = scrollables)
        fingers.liftAllBut(listOf(PointerId(1L), PointerId(3L)))
        fingers.liftAllBut(listOf(PointerId(3L)))
        repeat(3) { fingers.age() }
        assertEquals(2, fingers.pressed.single().claims.size)
        return fingers
    }

    private fun PaneFingers.scrollInside(delta: Offset, source: DelegatableNode) {
        scroll(
            PaneScroll(delta = delta, isReachingPane = false, isPaneMoved = false, isDirect = false, source = source),
        )
    }

    private fun PaneFingers.moveDown(id: Long, distance: Float, isConsumed: Boolean = true) {
        move(id = PointerId(id), delta = Offset(0f, distance), isConsumed = isConsumed, touchSlop = 8f)
    }

    private fun PaneFingers.scrollList(distance: Float, source: DelegatableNode?) {
        scroll(
            PaneScroll(
                delta = Offset(0f, distance),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = false,
                source = source,
            ),
        )
    }

    private fun PaneFingers.scrollPane(source: DelegatableNode?, isDirect: Boolean = false) {
        scroll(
            PaneScroll(
                delta = Offset(0f, 30f),
                isReachingPane = true,
                isPaneMoved = true,
                isDirect = isDirect,
                source = source,
            ),
        )
    }

    private fun PaneFingers.pullPane(id: PointerId, source: DelegatableNode? = null) {
        move(id = id, delta = Offset(0f, 30f), isConsumed = true)
        scrollPane(source = source)
    }

    // Compose makes a list's nested scroll node and its overscroll effect's node part of one node.
    private class ListNode : DelegatingNode() {
        val nestedScroll = delegate(object : Modifier.Node() {})
        var effect = delegate(object : Modifier.Node() {})
            private set

        fun replaceEffect() {
            undelegate(effect)
            effect = delegate(object : Modifier.Node() {})
        }
    }
}
