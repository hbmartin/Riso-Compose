package me.haroldmartin.riso

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job

// The flings on a pane and in the lists inside it, and which of them have moved the pane. A fling ends in onPostFling,
// even if its caller uses a long-lived coroutine, or with its job when it's cancelled. Jobs can complete on any thread.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneFlings {
    private val flings = mutableListOf<Fling>()

    // The flings whose lists still glide, in the order they started, and the one that scrolls next. Compose doesn't say
    // which list a scroll comes from, but every gliding list scrolls once a frame, always in this order, and glides
    // start and end between frames.
    private val gliding = mutableListOf<Fling>()
    private var nextToScroll = 0

    private var runningCount by mutableIntStateOf(0)

    val isRunning: Boolean get() = runningCount > 0
    val isVerticalRunning: Boolean get() = synchronized(flings) { flings.any { it.isVertical && !it.isCutOff } }

    // Whether a fling that has moved the pane is still running.
    val isMovingPane: Boolean get() = synchronized(flings) { flings.any { it.hasMovedPane } }

    fun start(job: Job, isVertical: Boolean, hasMovedPane: Boolean) {
        // A coroutine runs one fling at a time, so an earlier one of the same coroutine is over.
        find(job)?.let(::finish)
        val fling = Fling(job = job, isVertical = isVertical)
        fling.hasMovedPane = hasMovedPane
        synchronized(flings) {
            flings += fling
            runningCount = flings.count { !it.isCutOff }
        }
        fling.completion = job.invokeOnCompletion { finish(fling) }
    }

    // The fling comes from a list, and not from the pane's own scroll.
    fun startGlide(job: Job) {
        synchronized(flings) {
            val fling = flings.firstOrNull { it.job === job } ?: return
            if (fling !in gliding) gliding += fling
            nextToScroll = 0
        }
    }

    // Returns the fling whose list scrolls now, if it's known.
    fun onListScroll(): Fling? = synchronized(flings) {
        gliding.getOrNull(nextToScroll)?.also { nextToScroll = (nextToScroll + 1) % gliding.size }
    }

    // The list has stopped, but the pane may still snap before the fling ends.
    fun endGlide(job: Job): Fling? = find(job)?.also(::stopGliding)

    // A fling moved the pane by what its list left, or by itself when no list was gliding. Returns whether one did.
    fun onPaneMoved(glide: Fling?): Boolean = synchronized(flings) {
        val movers = if (glide == null) flings.filter { it !in gliding } else listOf(glide)
        val moving = movers.filter { it.isVertical && !it.isCutOff }
        moving.forEach { it.hasMovedPane = true }
        moving.isNotEmpty()
    }

    // Returns whether the fling that ended has moved the pane.
    fun end(job: Job): Boolean {
        val fling = find(job) ?: return false
        finish(fling)
        return fling.hasMovedPane
    }

    // Takes the pane away from the vertical flings that are running. Their lists glide on.
    fun cutOff() {
        synchronized(flings) {
            for (fling in flings) {
                if (fling.isVertical && !fling.isCutOff) fling.cutOff()
            }
            runningCount = flings.count { !it.isCutOff }
        }
    }

    private fun find(job: Job): Fling? = synchronized(flings) { flings.firstOrNull { it.job === job } }

    private fun stopGliding(fling: Fling): Unit = synchronized(flings) {
        if (gliding.remove(fling)) nextToScroll = 0
    }

    private fun finish(fling: Fling) {
        synchronized(flings) {
            if (gliding.remove(fling)) nextToScroll = 0
            flings.remove(fling)
            runningCount = flings.count { !it.isCutOff }
        }
        fling.completion?.dispose()
    }

    class Fling(val job: Job, val isVertical: Boolean) {
        @Volatile
        var hasMovedPane = false

        @Volatile
        var isCutOff = false
            private set

        @Volatile
        var completion: DisposableHandle? = null

        fun cutOff() {
            isCutOff = true
            hasMovedPane = false
        }
    }
}
