@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Constraints

// The layout inputs that must stay put while the body shows the smaller pane to the same focused field.
internal data class ScaffoldEditorLayout(
    val field: ScaffoldEditor,
    val constraints: Constraints,
    val primaryFraction: Float?,
    val paneGap: Int,
    val padding: Int,
    val slotGap: Int,
    val dockedHeights: List<Int?>,
)

// Finds out whether a focused field's height is its pane's to give. The body reserves the height the field has now,
// so a field that fits the smaller pane needs nothing kept here: its height stops taking room from the bars, the
// padding and the gaps.
@Stable
internal class ScaffoldEditorCheck {
    private var check by mutableStateOf<Check?>(null)

    fun clear() {
        check = null
    }

    // Whether this pass shows the smaller pane, with everything around it in place, to see what the field does in
    // it. What was on screen stays until the field has been seen there, so a bar is set aside once at most. A field
    // that kept its height isn't tried again while that answer holds.
    fun triesSmallerPane(layout: ScaffoldEditorLayout, smallerPane: Int): Boolean {
        val measurement = layout.field.measurement
        val isCutOff = measurement.hasHeightToCheck && measurement.height > smallerPane
        val next = when (val current = check?.takeIf { it.isFor(layout) }) {
            is Check.Trying -> current
            is Check.KeepsField -> current.after(measurement)
            null -> null
        } ?: Check.Trying(layout, smallerPane).takeIf { isCutOff }
        check = next
        return next is Check.Trying
    }

    @Composable
    fun Observe() {
        val trying = check as? Check.Trying
        LaunchedEffect(trying) {
            if (trying != null) {
                // Decide even when the field doesn't report a new height. Leave time for a size callback and the
                // composition using it to run after the pane is measured.
                repeat(2) { withFrameNanos { } }
                if (check === trying) check = trying.finish()
            }
        }
    }

    private sealed class Check(val layout: ScaffoldEditorLayout) {
        open fun isFor(other: ScaffoldEditorLayout): Boolean = layout == other

        class Trying(layout: ScaffoldEditorLayout, private val smallerPane: Int) : Check(layout) {
            // Only a field measured in the smaller pane and no taller than it leaves the rest its room. One that
            // shrank and is still cut off there would lose its whole height and gain nothing.
            fun finish(): Check? {
                val measured = layout.field.measurement
                val isWithinPane = measured.paneSize?.height == smallerPane && measured.height <= smallerPane
                return if (isWithinPane) null else KeepsField(layout = layout, last = measured, hasKeptHeight = false)
            }
        }

        // The field stayed taller than the smaller pane, so the pane keeps room for the height it has.
        class KeepsField(
            layout: ScaffoldEditorLayout,
            private val last: ScaffoldEditorMeasurement,
            private val hasKeptHeight: Boolean,
        ) : Check(layout) {
            // A height that stayed the same in panes of two heights isn't the pane's, whatever the keyboard or a
            // bar does next.
            override fun isFor(other: ScaffoldEditorLayout): Boolean {
                val isForKeptField = hasKeptHeight && layout.field === other.field
                return isForKeptField || super.isFor(other)
            }

            // The field's own text can change a height that nothing binds. A limit that changes while the pane
            // stays put is the caller's, and the new one may follow the pane. One that changes with the pane says
            // nothing new while this layout settles.
            fun after(measured: ScaffoldEditorMeasurement): KeepsField? = when {
                measured == last -> this

                measured.paneSize?.width != last.paneSize?.width -> null

                measured.hasLimitsOf(last) -> KeepsField(
                    layout = layout,
                    last = measured,
                    hasKeptHeight = hasKeptHeight || measured.height == last.height,
                )

                hasKeptHeight || measured.paneSize == last.paneSize -> null

                else -> KeepsField(layout = layout, last = measured, hasKeptHeight = false)
            }
        }
    }
}

// Whether the same limits hold the height. The field's own text can still change a height that nothing binds.
private fun ScaffoldEditorMeasurement.hasLimitsOf(other: ScaffoldEditorMeasurement): Boolean =
    bindingLimit == other.bindingLimit && hasPossibleDependency == other.hasPossibleDependency
