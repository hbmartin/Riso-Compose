package me.haroldmartin.riso

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

// Tracks whether a touch gesture or fling is still moving a scrolling pane, so ScaffoldPageObservation waits until the
// pane settles before reporting a turn and can tell a user drag apart from a resize. Goes around the pane's scroll,
// with listScrolls inside it to cut off running nested glides after an explicit page move.
@Stable
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneGesture(private val place: () -> PanePlace, private val isSnapping: () -> Boolean) :
    NestedScrollConnection {
    private var isTouched by mutableStateOf(false)
    private var activeFlingCount by mutableIntStateOf(0)
    private var hasDragged = false
    private var hasMovedPane = false
    private var offsetBeforeScroll: Int? = null
    private var flungTo: PanePlace? = null
    private val flings = mutableListOf<Fling>()

    val isActive: Boolean get() = isTouched || activeFlingCount > 0

    private val isRestingOnPage: Boolean get() = activeFlingCount == 0 && place().isSnapped

    // Whether a drag that moved the pane has settled enough to report its turn before an explicit page move runs.
    // A non-snapping pane stops wherever a move interrupts a glide, so its glide's turn settles first. A snapping one
    // has settled once the drag's own fling ends, even while a row or another list still glides.
    val hasCompletedDrag: Boolean
        get() = hasMovedPane && (!isSnapping() || flungTo != null || isRestingOnPage)

    // Sits inside the pane's scroll so an explicit page move can keep a running nested glide from moving the pane.
    val listScrolls = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val isCutOff = source != NestedScrollSource.UserInput && isGlideCutOff(available.y)
            return if (isCutOff) Offset(x = 0f, y = available.y) else Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val job = currentCoroutineContext().job
            synchronized(flings) {
                flings.firstOrNull { it.job === job }?.isFromList = true
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val job = currentCoroutineContext().job
            val isCutOff = synchronized(flings) { flings.firstOrNull { it.job === job }?.isCutOff == true }
            return if (isCutOff) available else Velocity.Zero
        }
    }

    // The vertical drag that ran since the last call, if one did.
    fun consume(): Drag? {
        val drag = if (hasDragged) Drag(flungTo = flungTo) else null
        hasDragged = false
        hasMovedPane = false
        flungTo = null
        return drag
    }

    // Keeps the pane where a page move just put it. A pane can't stop a nested list's glide, so what that glide leaves
    // for the pane from now on gets swallowed.
    fun endGlides() {
        synchronized(flings) {
            flings.forEach { if (it.isFromList) it.isCutOff = true }
            activeFlingCount = flings.count { !it.isCutOff }
        }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        offsetBeforeScroll = place().offset
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val isPaneMoved = offsetBeforeScroll.let { it != null && it != place().offset }
        offsetBeforeScroll = null
        if (isPaneMoved) {
            flungTo = null
            if (isTouched || source != NestedScrollSource.UserInput) {
                hasDragged = true
                hasMovedPane = true
            }
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val job = currentCoroutineContext().job
        val previous = synchronized(flings) { flings.firstOrNull { it.job === job } }
        if (previous != null) finish(previous)
        val fling = Fling(job = job, velocity = available)
        synchronized(flings) {
            flings += fling
            activeFlingCount = flings.count { !it.isCutOff }
        }
        fling.completion = job.invokeOnCompletion { finish(fling) }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val job = currentCoroutineContext().job
        val fling = synchronized(flings) { flings.firstOrNull { it.job === job } }
        val isCutOff = fling?.isCutOff == true
        val isSideways = fling?.isSideways == true
        if (fling != null) finish(fling)
        val current = place()
        val isSettling = !isSideways || current.isSnapped
        if (!isCutOff && hasDragged && isSettling) flungTo = current
        return Velocity.Zero
    }

    suspend fun PointerInputScope.watchTouches() = coroutineScope {
        var release: Job? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Scroll) continue
                    val isDown = event.changes.any { it.pressed }
                    if (isDown) {
                        release?.cancel()
                        isTouched = true
                    } else if (isTouched && release?.isActive != true) {
                        // A fling starts only after the finger is up.
                        release = launch {
                            withFrameNanos { }
                            isTouched = false
                        }
                    }
                }
            }
        } finally {
            isTouched = false
        }
    }

    // A scroll doesn't say which fling it belongs to. A cut-off one can only move the way it was flung, so whatever
    // comes that way while it runs gets swallowed, also from a list flung since then.
    private fun isGlideCutOff(deltaY: Float): Boolean = synchronized(flings) {
        deltaY != 0f && flings.any { it.isFromList && it.isCutOff && it.canGlide(deltaY) }
    }

    private fun finish(fling: Fling) {
        synchronized(flings) {
            flings.remove(fling)
            activeFlingCount = flings.count { !it.isCutOff }
        }
        fling.dispose()
    }

    // Where the pane was when the last fling ended. A drag whose scrollable left the composition never flings.
    data class Drag(val flungTo: PanePlace?)

    private class Fling(val job: Job, private val velocity: Velocity) {
        @Volatile
        var isFromList = false

        @Volatile
        var isCutOff = false

        @Volatile
        var completion: DisposableHandle? = null

        val isSideways: Boolean get() = velocity.x != 0f && velocity.y == 0f

        // Zero-velocity snap flings have velocity.y == 0f and can still glide either way.
        fun canGlide(deltaY: Float): Boolean = !isSideways && velocity.y * deltaY >= 0f

        fun dispose() {
            completion?.dispose()
        }
    }
}
