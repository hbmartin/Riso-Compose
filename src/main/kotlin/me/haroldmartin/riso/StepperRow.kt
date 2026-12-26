@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign

internal data class StepperAction(val description: String, val onClick: () -> Unit, val isEnabled: Boolean = true)

// A value between the buttons that decrease and increase it.
@Composable
internal fun StepperRow(value: String, decrease: StepperAction, increase: StepperAction, style: TextStyle) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperButton(sign = "−", action = decrease)
        Text(
            text = value,
            // Announce each new value, since the buttons that change it don't.
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = style,
            textAlign = TextAlign.Center,
        )
        StepperButton(sign = "+", action = increase)
    }
}

@Composable
private fun StepperButton(sign: String, action: StepperAction) {
    RisoIconButton(
        onClick = action.onClick,
        contentDescription = action.description,
        enabled = action.isEnabled,
    ) {
        Text(text = sign, modifier = Modifier.clearAndSetSemantics {})
    }
}
