package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.sign

// Positions are relative to each scrollable, so the same move can differ by a rounding error.
internal const val SCROLL_TOLERANCE = 0.01f

// A move of a finger on the pane whose scroll hasn't come yet, and how long ago it was.
@Suppress("AvoidVarsExceptWithDelegate")
internal class FingerMove(val finger: Finger, val delta: Offset, val isConsumed: Boolean) {
    var frames = 0

    // A scroll has only its scrollable's axis.
    fun isBy(scroll: Offset): Boolean = when {
        scroll.y != 0f -> abs(delta.y - scroll.y) < SCROLL_TOLERANCE
        scroll.x != 0f -> abs(delta.x - scroll.x) < SCROLL_TOLERANCE
        else -> delta.x == 0f || delta.y == 0f
    }

    fun isToward(scroll: Offset): Boolean = when {
        scroll.y != 0f -> delta.y.sign == scroll.y.sign
        scroll.x != 0f -> delta.x.sign == scroll.x.sign
        else -> false
    }
}
