package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoDatePicker
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.riso.RisoPinField
import me.haroldmartin.riso.RisoSearchPicker
import me.haroldmartin.riso.RisoSecureTextField
import me.haroldmartin.riso.RisoSegmentedControl
import me.haroldmartin.riso.RisoSelectField
import me.haroldmartin.riso.RisoSurface
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoTimePicker
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val RIGHT_PIN = "1234"
private val timeZones = ZoneId.getAvailableZoneIds().sorted()

@Composable
internal fun ColumnScope.DatePickerDemo() {
    var date by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    Text(date?.let { "Chosen: $it" } ?: "No date chosen")
    RisoDatePicker(date = date, onDateChange = { date = it })
}

@Composable
internal fun ColumnScope.TimePickerDemo() {
    var time by rememberSaveable { mutableStateOf(LocalTime.parse("09:30")) }
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var is24Hour by rememberSaveable { mutableStateOf(false) }
    RisoActionRow(onClick = { isOpen = true }) { Text("Reminder at $time") }
    RisoSwitchRow(checked = is24Hour, onCheckedChange = { is24Hour = it }) { Text("24-hour times") }
    if (isOpen) {
        var draft by rememberSaveable { mutableStateOf(time) }
        RisoPickerDialog(
            onDismissRequest = { isOpen = false },
            title = "Reminder",
            primaryPane = { RisoTimePicker(time = draft, onTimeChange = { draft = it }, is24Hour = is24Hour) },
            dismiss = RisoPickerAction(label = "Cancel", onClick = { isOpen = false }),
            confirm = RisoPickerAction(
                label = "Set",
                onClick = {
                    time = draft
                    isOpen = false
                },
            ),
        )
    }
}

@Composable
internal fun ColumnScope.PinFieldDemo() {
    val pin = rememberTextFieldState()
    val isWrong = pin.text.length == RIGHT_PIN.length && !pin.text.contentEquals(RIGHT_PIN)
    RisoPinField(
        state = pin,
        label = "PIN",
        isError = isWrong,
        supportingText = when {
            isWrong -> "Wrong PIN. It's $RIGHT_PIN."
            pin.text.contentEquals(RIGHT_PIN) -> "Unlocked"
            else -> "Enter 4 digits"
        },
    )
}

@Composable
internal fun ColumnScope.SecureTextFieldDemo() {
    var isRevealed by rememberSaveable { mutableStateOf(false) }
    RisoSecureTextField(
        state = rememberTextFieldState("correct horse"),
        modifier = Modifier.fillMaxWidth(),
        isRevealed = isRevealed,
        label = "Password",
    )
    RisoCheckboxRow(checked = isRevealed, onCheckedChange = { isRevealed = it }) { Text("Show password") }
}

@Composable
internal fun ColumnScope.SegmentedControlDemo() {
    var selected by rememberSaveable { mutableStateOf("Open") }
    RisoSegmentedControl(
        options = listOf("Open", "Done", "All"),
        selected = selected,
        onSelectionChange = { selected = it },
        label = "Show todos",
    ) { it }
    RisoSegmentedControl(options = listOf("Day", "Week"), selected = "Day", onSelectionChange = {}, enabled = false) {
        it
    }
}

// Every time zone the device knows, which is hundreds: the picker opens on the page of the chosen one.
@Composable
internal fun ColumnScope.SearchPickerDemo() {
    var zone by rememberSaveable { mutableStateOf("Europe/Berlin") }
    Text("Time zone: $zone")
    RisoSurface(modifier = Modifier.fillMaxWidth().height(440.dp)) {
        RisoSearchPicker(
            options = timeZones,
            selected = zone,
            onSelectionChange = { zone = it },
            label = "Search time zones",
            modifier = Modifier.fillMaxSize().padding(RisoTheme.spacing.small),
            placeholder = "A region or a city",
        ) { it }
    }
}

@Composable
internal fun ColumnScope.SelectFieldDemo() {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    RisoSelectField(
        options = List(size = 30) { "Notebook ${it + 1}" },
        selected = selected,
        onSelectionChange = { selected = it },
        label = "Notebook",
        placeholder = "Choose a notebook",
    ) { it }
}
