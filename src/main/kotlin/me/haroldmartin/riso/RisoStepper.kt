package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight

/**
 * Decrease and increase buttons around a formatted value. Every value the stepper reports lies in [valueRange], even
 * when [value] itself is outside it.
 *
 * @param value The current value.
 * @param onValueChange Called with the new value after a step.
 * @param valueRange The allowed values. Must not be empty.
 * @param modifier The modifier applied to the stepper.
 * @param step How much one click changes the value. Must be positive.
 * @param label The stepper's label, or `null` for none.
 * @param valueFormatter Formats the value for display.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    valueRange: IntRange,
    modifier: Modifier = Modifier,
    step: Int = 1,
    label: String? = null,
    valueFormatter: (Int) -> String = Int::toString,
) {
    require(step > 0) { "step must be positive" }
    require(!valueRange.isEmpty()) { "valueRange must not be empty" }
    val decrementDescription = stringResource(R.string.riso_decrease)
    val incrementDescription = stringResource(R.string.riso_increase)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        if (label != null) {
            Text(text = label, style = RisoTheme.typography.label, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RisoIconButton(
                onClick = { onValueChange(steppedValue(value = value, delta = -step, range = valueRange)) },
                enabled = value > valueRange.first,
                modifier = Modifier.semantics { contentDescription = decrementDescription },
            ) {
                Text("−")
            }
            Text(
                text = valueFormatter(value),
                modifier = Modifier.weight(1f),
                style = RisoTheme.typography.body,
            )
            RisoIconButton(
                onClick = { onValueChange(steppedValue(value = value, delta = step, range = valueRange)) },
                enabled = value < valueRange.last,
                modifier = Modifier.semantics { contentDescription = incrementDescription },
            ) {
                Text("+")
            }
        }
    }
}

// Steps in Long so the sum can't wrap around, then clamps to both ends of the range.
internal fun steppedValue(value: Int, delta: Int, range: IntRange): Int =
    (value.toLong() + delta).coerceIn(minimumValue = range.first.toLong(), maximumValue = range.last.toLong()).toInt()
