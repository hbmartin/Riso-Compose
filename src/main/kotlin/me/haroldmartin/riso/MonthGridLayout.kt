package me.haroldmartin.riso

import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

internal const val DAYS_IN_WEEK = 7
internal const val WEEKS_SHOWN = 6

// Places a month: the weekday names along the top, the week numbers down the start, and six weeks of seven days. It
// expects the names first when it has them, then a number for each week when it has those, then the days. The first
// weeksWithDays weeks have a day to draw, and the places of the rest are empty.
//
// The width decides the columns and nothing a day draws does, so every month lines up with the one before. Every day
// is measured once, at its column's width. With a fixed height the weeks share it equally. Without one, each week is
// as tall as its tallest day, and at least as tall as its share of the least height allowed.
//
// The intrinsic sizes come from the defaults, which run this same measuring: a height query measures each day at its
// column's width, and a width query has no width to split, so it answers with the columns of an unbounded width.
internal class MonthGridMeasurePolicy(
    private val hasNames: Boolean,
    private val hasWeekNumbers: Boolean,
    private val unboundedColumn: Dp,
    private val weeksWithDays: Int,
) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val names = measurables.take(if (hasNames) DAYS_IN_WEEK else 0)
        val weeks = measurables.drop(names.size).take(if (hasWeekNumbers) WEEKS_SHOWN else 0)
        val days = measurables.drop(names.size + weeks.size)

        // The numbers are the grid's own text, so asking how wide they are costs the caller's days nothing.
        val wanted = weeks.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            constraints.constrainWidth(layoutSize(wanted + DAYS_IN_WEEK.toLong() * unboundedColumn.roundToPx()))
        }
        val weekWidth = wanted.coerceAtMost(maximumValue = width)
        val columns = rowParts(total = width - weekWidth, count = DAYS_IN_WEEK)
        val starts = columns.runningFold(initial = weekWidth) { start, column -> start + column }

        val header = names.zip(columns).map { (name, column) -> name.measure(Constraints.fixedWidth(column)) }
        val headerHeight = header.maxOfOrNull { it.height } ?: 0
        val isShared = constraints.hasFixedHeight
        val room = (if (isShared) constraints.maxHeight else constraints.minHeight) - headerHeight
        val shares = rowParts(total = room.coerceAtLeast(minimumValue = 0), count = WEEKS_SHOWN)
        val rows = days.chunked(DAYS_IN_WEEK).mapIndexed { row, rowDays ->
            val share = shares.getOrElse(row) { 0 }
            rowDays.zip(columns).map { (day, column) ->
                day.measure(
                    Constraints(
                        minWidth = column,
                        maxWidth = column,
                        minHeight = share,
                        maxHeight = if (isShared) share else Constraints.Infinity,
                    ),
                )
            }
        }
        // Weeks that share a fixed height are their shares and nothing more, so together they are that height.
        val heights = if (isShared) {
            shares
        } else {
            weekHeights(drawn = rows.map { cells -> cells.maxOfOrNull { it.height } ?: 0 }, shares = shares)
        }
        val tops = heights.runningFold(initial = headerHeight) { top, height -> top + height }
        // A number is no taller than its week, and stays inside it wherever the days' line is. Weeks that share a
        // fixed height can be shorter than a line of text, and a number that reached past its week would cover the
        // next one.
        val numbers = weeks.mapIndexed { row, number ->
            number.measure(
                Constraints(minWidth = weekWidth, maxWidth = weekWidth, maxHeight = heights.getOrElse(row) { 0 }),
            )
        }
        val numberTops = numbers.mapIndexed { row, number ->
            val weekHeight = heights.getOrElse(row) { 0 }
            val top = number.topBeside(cells = rows.getOrNull(row).orEmpty(), height = weekHeight)
            tops[row] + top.coerceIn(
                minimumValue = 0,
                maximumValue = (weekHeight - number.height).coerceAtLeast(minimumValue = 0),
            )
        }

        val height = constraints.constrainHeight(layoutSize(total = heights.sumOf { it.toLong() } + headerHeight))
        return layout(width = width, height = height) {
            header.zip(starts).forEach { (name, start) -> name.placeRelative(x = start, y = 0) }
            numbers.zip(numberTops).forEach { (number, top) -> number.placeRelative(x = 0, y = top) }
            rows.zip(tops).forEach { (cells, top) ->
                cells.zip(starts).forEach { (cell, start) -> cell.placeRelative(x = start, y = top) }
            }
        }
    }

    // A week is as tall as its tallest day, and at least its share of the least height. A week that draws nothing,
    // such as a sixth week with none of the month's days, is as tall as the shortest week that draws something, so a
    // month of five weeks takes the room of one with six. The height of a week without days doesn't say that it is
    // empty: its places are as tall as its share.
    private fun weekHeights(drawn: List<Int>, shares: List<Int>): List<Int> {
        val drawnWeeks = drawn.mapIndexed { row, height -> row < weeksWithDays && height > 0 }
        val empty = drawn.filterIndexed { row, _ -> drawnWeeks[row] }.minOrNull() ?: 0
        return drawn.mapIndexed { row, height ->
            maxOf(a = shares.getOrElse(row) { 0 }, b = if (drawnWeeks[row]) height else empty)
        }
    }

    // Where a week's number goes in its row: on the baseline of the week's first day that has text, so it reads as
    // one line with the days' numbers wherever a day puts its own. A week without text has it in the middle.
    private fun Placeable.topBeside(cells: List<Placeable>, height: Int): Int {
        val line = cells.firstNotNullOfOrNull { cell ->
            cell[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }
        }
        val own = this[FirstBaseline]
        return if (line == null || own == AlignmentLine.Unspecified) (height - this.height) / 2 else line - own
    }
}

// Splits a length the way a Row splits its width among equal weights: each part is rounded, and the first parts take
// what the rounding leaves over or is short of. A grid built on this lines up with a Row of weights above it.
private fun rowParts(total: Int, count: Int): List<Int> {
    val length = total.coerceAtLeast(minimumValue = 0)
    val part = (length / count.toFloat()).roundToInt()
    val remainder = length - part * count
    return List(count) { index ->
        (part + if (index < abs(remainder)) remainder.sign else 0).coerceAtLeast(minimumValue = 0)
    }
}
