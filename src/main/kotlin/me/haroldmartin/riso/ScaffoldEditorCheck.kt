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

// The layout inputs that must stay put while the body tries two heights for the same focused pane.
internal data class ScaffoldEditorLayout(
    val field: ScaffoldEditor,
    val constraints: Constraints,
    val primaryFraction: Float?,
    val paneGap: Int,
    val padding: Int,
    val slotGap: Int,
    val dockedHeights: List<Int?>,
)

@Stable
internal class ScaffoldEditorCheck {
    private var check by mutableStateOf<Check?>(null)

    fun clear() {
        check = null
    }

    fun reservation(layout: ScaffoldEditorLayout): Int {
        val field = layout.field
        if (field.height == 0) return 0
        return when (val current = check?.takeIf { it.request.layout == layout }) {
            null -> field.height
            is Check.Pending -> current.request.offeredHeight
            is Check.Finished -> current.reservation(field)
        }
    }

    // Use the same measured docked slots for both choices and lay out the live pane only once per pass.
    fun keepsBars(layout: ScaffoldEditorLayout, fullPane: Int, smallerPane: Int): Boolean {
        val field = layout.field
        val measurement = field.measurement
        val current = check?.takeIf { it.request.layout == layout }
        val next = when (current) {
            is Check.TryWithBars -> current

            is Check.KeepField -> current.takeIf {
                it.request.fullPane == fullPane && it.request.smallerPane == smallerPane
            }

            is Check.Finished -> current.takeIf { it.stillApplies(measurement) }

            null -> null
        } ?: if (measurement.bindingLimit != null && smallerPane < fullPane) {
            Check.KeepField(
                Request(
                    layout = layout,
                    fullPane = fullPane,
                    smallerPane = smallerPane,
                    offeredHeight = field.height,
                ),
            )
        } else {
            null
        }
        check = next
        return next?.hasBars == true
    }

    @Composable
    fun Observe() {
        val pending = check as? Check.Pending
        LaunchedEffect(pending) {
            if (pending != null) {
                // Advance even when the lazy item doesn't report a new height. Leave time for a size callback
                // and the composition using it to run after the pane is measured.
                repeat(2) { withFrameNanos { } }
                if (check === pending) check = pending.finish(pending.request.layout.field.measurement)
            }
        }
    }

    private data class Request(
        val layout: ScaffoldEditorLayout,
        val fullPane: Int,
        val smallerPane: Int,
        val offeredHeight: Int,
    )

    private sealed class Check(val request: Request, val hasBars: Boolean) {
        sealed class Pending(request: Request, hasBars: Boolean) : Check(request, hasBars) {
            abstract fun finish(measurement: ScaffoldEditorMeasurement): Check
        }

        class KeepField(request: Request) : Pending(request, hasBars = false) {
            override fun finish(measurement: ScaffoldEditorMeasurement): Check =
                if (measurement.paneSize?.height == request.fullPane && measurement.bindingLimit != null) {
                    TryWithBars(request, original = measurement)
                } else {
                    Finished(request, accepted = measurement, hasBars = false)
                }
        }

        class TryWithBars(request: Request, private val original: ScaffoldEditorMeasurement) :
            Pending(request, hasBars = true) {
            override fun finish(measurement: ScaffoldEditorMeasurement): Check {
                val size = measurement.paneSize
                val isSmaller = size?.height == request.smallerPane && size.width == original.paneSize?.width &&
                    measurement.bindingLimit != null && measurement.height < original.height
                return Finished(request, accepted = if (isSmaller) measurement else original, hasBars = isSmaller)
            }
        }

        class Finished(request: Request, private val accepted: ScaffoldEditorMeasurement, hasBars: Boolean) :
            Check(request, hasBars) {
            private val paneHeight = if (hasBars) request.smallerPane else request.fullPane

            fun stillApplies(measured: ScaffoldEditorMeasurement): Boolean {
                val size = measured.paneSize
                val isStillVisible = hasBars && size?.width == accepted.paneSize?.width && measured.height <= paneHeight
                return size?.height != paneHeight || measured == accepted || isStillVisible
            }

            fun reservation(field: ScaffoldEditor): Int =
                if (hasBars || field.measurement.paneSize?.height != paneHeight) request.offeredHeight else field.height
        }
    }
}
