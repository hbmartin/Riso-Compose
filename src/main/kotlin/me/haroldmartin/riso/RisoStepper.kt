package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight

/**
 * Decrease and increase buttons around a formatted value. Every value the stepper reports lies in [valueRange], even
 * when [value] itself is outside it. Accessibility services hear each new value when it changes.
 *
 * @param value The current value.
 * @param onValueChange Called with the new value after a step.
 * @param valueRange The allowed values. Must not be empty.
 * @param modifier The modifier applied to the stepper.
 * @param step How much one click changes the value. Must be positive.
 * @param label The stepper's label, or `null` or blank for none. Accessibility services hear it in the buttons'
 * descriptions.
 * @param enabled Whether either action can be used, subject to the range limits.
 * @param valueFormatter Formats the value for display.
 */
@Composable
public fun RisoStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    valueRange: IntRange,
    modifier: Modifier = Modifier,
    step: Int = 1,
    label: String? = null,
    enabled: Boolean = true,
    valueFormatter: @Composable (Int) -> String = { it.toString() },
) {
    require(step > 0) { "step must be positive" }
    require(!valueRange.isEmpty()) { "valueRange must not be empty" }
    val visibleLabel = label?.takeIf { it.isNotBlank() }
    val decrementDescription = if (visibleLabel == null) {
        stringResource(R.string.riso_decrease)
    } else {
        stringResource(R.string.riso_decrease_named, visibleLabel)
    }
    val incrementDescription = if (visibleLabel == null) {
        stringResource(R.string.riso_increase)
    } else {
        stringResource(R.string.riso_increase_named, visibleLabel)
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        if (visibleLabel != null) {
            Text(text = visibleLabel, style = RisoTheme.typography.label, fontWeight = FontWeight.Bold)
        }
        StepperRow(
            value = valueFormatter(value),
            decrease = StepperAction(
                description = decrementDescription,
                onClick = { onValueChange(steppedValue(value = value, delta = -step, range = valueRange)) },
                isEnabled = enabled && value > valueRange.first,
            ),
            increase = StepperAction(
                description = incrementDescription,
                onClick = { onValueChange(steppedValue(value = value, delta = step, range = valueRange)) },
                isEnabled = enabled && value < valueRange.last,
            ),
            style = RisoTheme.typography.body,
        )
    }
}

// Steps in Long so the sum can't wrap around, then clamps to both ends of the range.
internal fun steppedValue(value: Int, delta: Int, range: IntRange): Int =
    (value.toLong() + delta).coerceIn(minimumValue = range.first.toLong(), maximumValue = range.last.toLong()).toInt()
