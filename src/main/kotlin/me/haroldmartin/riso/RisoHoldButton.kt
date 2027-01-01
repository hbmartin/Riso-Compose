package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_STEPS = 4
private const val HOLD_DURATION = 1_000L

/**
 * A touch hold with a progress strip that fills in four steps over one second by default.
 * Releasing early, dragging away or disabling cancels the hold.
 * Keyboard and accessibility clicks activate immediately. Use [RisoConfirmationDialog] for a consequence
 * that needs explicit confirmation from every input method.
 *
 * @param label The localized instruction, such as “Hold to stop”.
 * @param onClick Called once at completion, without waiting for release.
 * @param modifier Applied to the button and its touch target.
 * @param enabled Whether the action is available.
 * @param durationMillis Time to complete a hold, in milliseconds. Defaults to one second.
 * @param segments Number of discrete progress steps. Defaults to four.
 */
@Composable
public fun RisoHoldButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    durationMillis: Long = HOLD_DURATION,
    segments: Int = HOLD_STEPS,
) {
    require(segments > 0 && durationMillis >= segments) { "Each segment needs at least one millisecond" }
    val activate by rememberUpdatedState(onClick)
    var completed by remember(enabled, durationMillis, segments) { mutableIntStateOf(0) }
    Box(modifier = modifier.width(IntrinsicSize.Max)) {
        RisoButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
            ) {
                Text(text = label)
                HoldProgress(completed = completed, segments = segments)
            }
        }
        // Only pointer input hits this overlay. The real button underneath owns focus, semantics and keys.
        if (enabled) {
            Box(
                modifier = Modifier.matchParentSize().pointerInput(durationMillis, segments) {
                    coroutineScope {
                        awaitEachGesture {
                            awaitFirstDown().consume()
                            val timer = launch {
                                runHold(durationMillis, segments) { completed = it }
                                activate()
                            }
                            try {
                                waitForUpOrCancellation()?.consume()
                            } finally {
                                timer.cancel()
                                completed = 0
                            }
                        }
                    }
                },
            )
        }
    }
}

@Suppress("NoCallbacksInFunctions")
private suspend fun runHold(duration: Long, segments: Int, progress: (Int) -> Unit) {
    for (step in 1..segments) {
        val extra = if (step <= duration % segments) 1L else 0L
        delay(duration / segments + extra)
        progress(step)
    }
}

@Composable
internal fun HoldProgress(completed: Int, segments: Int) {
    val ink = LocalContentColor.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        repeat(segments) { index ->
            val mark = if (index < completed) {
                Modifier.background(ink)
            } else {
                Modifier.border(RisoTheme.borders.standard, ink)
            }
            Box(modifier = Modifier.weight(1f).height(RisoTheme.spacing.small).then(mark))
        }
    }
}
