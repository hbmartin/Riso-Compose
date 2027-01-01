package me.haroldmartin.riso.showcase

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoStepper
import me.haroldmartin.riso.RisoSwitchRow

private const val SNOOZE_MINUTES = 5

@Composable
internal fun SettingsExample(volume: Boolean, onVolumeChange: (Boolean) -> Unit) {
    var isReady by rememberSaveable { mutableStateOf(true) }
    var minutes by rememberSaveable { mutableIntStateOf(SNOOZE_MINUTES) }
    RisoScaffold(
        primaryPane = {
            RisoSwitchRow(checked = isReady, onCheckedChange = { isReady = it }) { Text("Settings loaded") }
            RisoSwitchRow(checked = volume, enabled = isReady, onCheckedChange = onVolumeChange) {
                Text("Turn pages with volume keys")
            }
            RisoStepper(
                value = minutes,
                onValueChange = { minutes = it },
                valueRange = 1..60,
                label = "Snooze",
                enabled = isReady,
            ) { stringResource(R.string.minutes, it) }
        },
    )
}
