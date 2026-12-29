package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import kotlin.math.abs

// Passes a pull that has no page on to nested scroll parents, the way Compose's scrollables do, so pull to refresh and
// top bars around the content still react to it.
@Suppress("AvoidVarsExceptWithDelegate")
internal class ParentDrag(private val target: SwipeTarget, private val parents: NestedScrollDispatcher) {
    // How far the finger went toward a page after it turned around and undid what the parents had moved.
    var travel = 0f
        private set

    private var takenY = 0f

    // Whether any parent took some of the pull.
    fun drag(deltaY: Float): Boolean {
        val pull = Offset(x = 0f, y = deltaY)
        val preY = parents.dispatchPreScroll(available = pull, source = NestedScrollSource.UserInput).y
        takenY += preY
        val restY = deltaY - preY
        val undoneY = undoing(moved = takenY, deltaY = restY)
        val ownY = ownPart(restY - undoneY)
        travel += ownY
        val postY = parents.dispatchPostScroll(
            consumed = Offset(x = 0f, y = ownY),
            available = Offset(x = 0f, y = restY - ownY),
            source = NestedScrollSource.UserInput,
        ).y
        // A parent that doesn't move back mustn't keep the finger from reaching the page.
        takenY += if (undoneY == 0f) postY else undoneY
        return preY != 0f || postY != 0f
    }

    // Ends the drag for the parents. One that turned a page or was cancelled ends without speed.
    fun release(velocityY: Float) {
        parents.coroutineScope.launch {
            val velocity = Velocity(x = 0f, y = velocityY)
            val left = velocity - parents.dispatchPreFling(velocity)
            parents.dispatchPostFling(consumed = Velocity.Zero, available = left)
        }
    }

    private fun ownPart(deltaY: Float): Float {
        val undoneY = undoing(moved = travel, deltaY = deltaY)
        return if (undoneY == 0f && target.canSwipe(deltaY)) deltaY else undoneY
    }
}

// The part of a move that goes back over an earlier one.
internal fun undoing(moved: Float, deltaY: Float): Float = when {
    moved * deltaY >= 0f -> 0f
    abs(deltaY) < abs(moved) -> deltaY
    else -> -moved
}
