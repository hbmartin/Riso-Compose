package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoCheckbox
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoChoiceButton
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoRadioButton
import me.haroldmartin.riso.RisoRadioGroup
import me.haroldmartin.riso.RisoRadioRow
import me.haroldmartin.riso.RisoSwitch
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoToggleButton

private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
internal fun ColumnScope.CheckboxDemo() {
    var isChecked by rememberSaveable { mutableStateOf(false) }
    LabeledMark("Include notes") { label ->
        RisoCheckbox(checked = isChecked, onCheckedChange = { isChecked = it }, modifier = label)
    }
    LabeledMark("Required attachment", enabled = false) { label ->
        RisoCheckbox(checked = true, onCheckedChange = {}, enabled = false, modifier = label)
    }
}

@Composable
internal fun ColumnScope.CheckboxRowDemo() {
    var isChecked by rememberSaveable { mutableStateOf(true) }
    RisoCheckboxRow(checked = isChecked, onCheckedChange = { isChecked = it }) { Text("Include page numbers") }
    RisoCheckboxRow(checked = false, onCheckedChange = {}, enabled = false) { Text("Disabled checkbox row") }
}

@Composable
internal fun ColumnScope.SwitchDemo() {
    var isOn by rememberSaveable { mutableStateOf(false) }
    LabeledMark("Sync notes") { label ->
        RisoSwitch(checked = isOn, onCheckedChange = { isOn = it }, modifier = label)
    }
    LabeledMark("Sync attachments", enabled = false) { label ->
        RisoSwitch(checked = false, onCheckedChange = {}, enabled = false, modifier = label)
    }
}

@Composable
internal fun ColumnScope.SwitchRowDemo() {
    var isOn by rememberSaveable { mutableStateOf(true) }
    RisoSwitchRow(checked = isOn, onCheckedChange = { isOn = it }) { Text("Show annotations") }
    RisoSwitchRow(checked = true, onCheckedChange = {}, enabled = false) { Text("Disabled switch row") }
}

@Composable
internal fun ColumnScope.RadioButtonDemo() {
    var selected by rememberSaveable { mutableStateOf("Portrait") }
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        listOf("Portrait", "Landscape").forEach { option ->
            LabeledMark(option) { label ->
                RisoRadioButton(selected = selected == option, onClick = { selected = option }, modifier = label)
            }
        }
        LabeledMark("Automatic", enabled = false) { label ->
            RisoRadioButton(selected = false, onClick = {}, enabled = false, modifier = label)
        }
    }
}

@Composable
internal fun ColumnScope.RadioRowDemo() {
    var selected by rememberSaveable { mutableStateOf("One column") }
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        listOf("One column", "Two columns").forEach { option ->
            RisoRadioRow(selected = selected == option, onClick = { selected = option }) { Text(option) }
        }
        RisoRadioRow(selected = false, onClick = {}, enabled = false) { Text("Disabled radio row") }
    }
}

@Composable
internal fun ColumnScope.RadioGroupDemo() {
    var selected by rememberSaveable { mutableStateOf("Letter") }
    RisoRadioGroup(
        options = listOf("Letter", "A4", "A5"),
        selected = selected,
        onSelectionChange = { selected = it },
    ) {
        Text(it)
    }
    RisoRadioGroup(
        options = listOf("Disabled option"),
        selected = "Disabled option",
        onSelectionChange = {},
        enabled = false,
    ) {
        Text(it)
    }
}

@Composable
internal fun ColumnScope.ChoiceButtonDemo() {
    var selected by rememberSaveable { mutableStateOf("Standard margins") }
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        listOf("Standard margins", "Wide margins").forEach { option ->
            RisoChoiceButton(selected = selected == option, onClick = { selected = option }) { Text(option) }
        }
    }
    RisoChoiceButton(selected = true, onClick = {}, enabled = false) { Text("Disabled choice") }
}

@Composable
internal fun ColumnScope.ToggleButtonDemo() {
    var days by rememberSaveable { mutableStateOf(listOf("Mon", "Wed")) }
    Text(
        text = if (days.isEmpty()) "Never repeats" else "Repeats on " + WEEKDAYS.filter { it in days }.joinToString(),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        WEEKDAYS.forEach { day ->
            RisoToggleButton(
                checked = day in days,
                onCheckedChange = { isOn -> days = if (isOn) days + day else days - day },
            ) {
                Text(day)
            }
        }
    }
    RisoToggleButton(checked = true, onCheckedChange = {}, enabled = false) { Text("Disabled toggle") }
}

@Composable
internal fun ColumnScope.OptionGroupDemo() {
    var selected by rememberSaveable { mutableStateOf("Medium") }
    RisoOptionGroup(
        options = listOf("Small", "Medium", "Large"),
        selected = selected,
        onSelectionChange = { selected = it },
        label = "Print size",
        optionLabel = { it },
    )
    RisoOptionGroup(
        options = listOf("Normal" to 1, "Fine" to 2),
        selected = 1,
        onSelectionChange = {},
        label = "Fixed print quality",
        enabled = false,
    )
}

@Composable
private fun LabeledMark(text: String, enabled: Boolean = true, mark: @Composable (Modifier) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark(Modifier.semantics { contentDescription = text })
        Text(
            text = text,
            color = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
