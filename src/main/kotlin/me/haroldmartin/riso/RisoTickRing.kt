@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val MINUTES_ON_A_DIAL = 60
private const val EMPTY_WIDTH = 0.6f
private const val HEAD_WIDTH = 1.4f
private val EMPTY_LENGTH = 6.dp
private val FILLED_LENGTH = 12.dp
private val HEAD_LENGTH = 18.dp

/**
 * A ring of ticks around [content], for a share that changes in steps: the time a timer has left, or the pages read of
 * a book. The [filled] ticks run clockwise from the top in every language, and the last of them is longer, so the eye
 * finds where the ring stands. Ticks that aren't filled are short, thin and gray.
 *
 * The ring stands still between two values. Choose steps that a slow display can follow: a new value redraws the whole
 * ring. It takes its size from [modifier] and says nothing to accessibility services, so let the content say in words
 * what the ring shows.
 *
 * @param filled How many ticks are filled. Values outside `0..count` show an empty or a full ring.
 * @param modifier The modifier applied to the ring. Give it a size.
 * @param count How many ticks the ring has. Must be positive.
 * @param content What stands in the middle, clear of the ticks at the ring's top, bottom and sides.
 * @throws IllegalArgumentException If [count] isn't positive.
 */
@Composable
public fun RisoTickRing(
    filled: Int,
    modifier: Modifier = Modifier,
    count: Int = MINUTES_ON_A_DIAL,
    content: @Composable BoxScope.() -> Unit = {},
) {
    require(count > 0) { "A ring needs at least one tick, not $count" }
    val strong = RisoTheme.borders.strong.nonNegativeFinite()
    val ink = RisoTheme.colors.content
    val pale = RisoTheme.colors.disabled
    val empty = Tick(length = EMPTY_LENGTH, width = strong * EMPTY_WIDTH, color = pale)
    val full = Tick(length = FILLED_LENGTH, width = strong, color = ink)
    val head = Tick(length = HEAD_LENGTH, width = strong * HEAD_WIDTH, color = ink)
    Box(
        modifier = modifier
            .defaultMinSize(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .drawBehind {
                repeat(count) { index ->
                    val tick = when {
                        index >= filled -> empty
                        index == filled - 1 && filled < count -> head
                        else -> full
                    }
                    drawTick(tick = tick, turn = index.toFloat() / count)
                }
            }
            .padding(HEAD_LENGTH),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private data class Tick(val length: Dp, val width: Dp, val color: Color)

// Every tick is centered on the same circle, so a longer one reaches further both ways.
private fun DrawScope.drawTick(tick: Tick, turn: Float) {
    val angle = (turn * 2 * PI - PI / 2).toFloat()
    val direction = Offset(x = cos(angle), y = sin(angle))
    val radius = size.minDimension / 2 - HEAD_LENGTH.toPx() / 2 - tick.width.toPx() / 2
    val reach = tick.length.toPx() / 2
    drawLine(
        color = tick.color,
        start = center + direction * (radius - reach),
        end = center + direction * (radius + reach),
        strokeWidth = tick.width.toPx(),
        cap = StrokeCap.Round,
    )
}
