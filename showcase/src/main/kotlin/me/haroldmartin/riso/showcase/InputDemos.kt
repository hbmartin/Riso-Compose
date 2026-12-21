package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoCheckbox
import me.haroldmartin.riso.RisoCheckboxRow
import me.haroldmartin.riso.RisoChoiceButton
import me.haroldmartin.riso.RisoColorChoice
import me.haroldmartin.riso.RisoColorChooser
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.riso.RisoRadioButton
import me.haroldmartin.riso.RisoRadioGroup
import me.haroldmartin.riso.RisoRadioRow
import me.haroldmartin.riso.RisoStepper
import me.haroldmartin.riso.RisoSwitch
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.displayName

@Composable
internal fun CheckboxDemo() {
    var checked by rememberSaveable { mutableStateOf(false) }
    LabeledMark("Include notes") { label ->
        RisoCheckbox(checked = checked, onCheckedChange = { checked = it }, modifier = label)
    }
    LabeledMark("Required attachment") { label ->
        RisoCheckbox(checked = true, onCheckedChange = {}, enabled = false, modifier = label)
    }
}

@Composable
internal fun CheckboxRowDemo() {
    var checked by rememberSaveable { mutableStateOf(true) }
    RisoCheckboxRow(checked = checked, onCheckedChange = { checked = it }) { Text("Include page numbers") }
    RisoCheckboxRow(checked = false, onCheckedChange = {}, enabled = false) { Text("Disabled checkbox row") }
}

@Composable
internal fun SwitchDemo() {
    var on by rememberSaveable { mutableStateOf(false) }
    LabeledMark("Sync notes") { label ->
        RisoSwitch(checked = on, onCheckedChange = { on = it }, modifier = label)
    }
    LabeledMark("Sync attachments") { label ->
        RisoSwitch(checked = false, onCheckedChange = {}, enabled = false, modifier = label)
    }
}

@Composable
internal fun SwitchRowDemo() {
    var on by rememberSaveable { mutableStateOf(true) }
    RisoSwitchRow(checked = on, onCheckedChange = { on = it }) { Text("Show annotations") }
    RisoSwitchRow(checked = true, onCheckedChange = {}, enabled = false) { Text("Disabled switch row") }
}

@Composable
internal fun RadioButtonDemo() {
    var selected by rememberSaveable { mutableStateOf("Portrait") }
    listOf("Portrait", "Landscape").forEach { option ->
        LabeledMark(option) { label ->
            RisoRadioButton(selected = selected == option, onClick = { selected = option }, modifier = label)
        }
    }
    LabeledMark("Automatic") { label ->
        RisoRadioButton(selected = false, onClick = {}, enabled = false, modifier = label)
    }
}

@Composable
internal fun RadioRowDemo() {
    var selected by rememberSaveable { mutableStateOf("One column") }
    listOf("One column", "Two columns").forEach { option ->
        RisoRadioRow(selected = selected == option, onClick = { selected = option }) { Text(option) }
    }
    RisoRadioRow(selected = false, onClick = {}, enabled = false) { Text("Disabled radio row") }
}

@Composable
internal fun RadioGroupDemo() {
    var selected by rememberSaveable { mutableStateOf("Letter") }
    RisoRadioGroup(options = listOf("Letter", "A4", "A5"), selected = selected, onSelectionChange = { selected = it }) {
        Text(it)
    }
    RisoRadioGroup(options = listOf("Disabled option"), selected = "Disabled option", onSelectionChange = {}, enabled = false) {
        Text(it)
    }
}

@Composable
internal fun ChoiceButtonDemo() {
    var selected by rememberSaveable { mutableStateOf(false) }
    RisoChoiceButton(selected = selected, onClick = { selected = !selected }) { Text("Wide margins") }
    RisoChoiceButton(selected = true, onClick = {}, enabled = false) { Text("Disabled choice") }
}

@Composable
internal fun OptionGroupDemo() {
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
internal fun TextFieldDemo() {
    RisoTextField(
        state = rememberTextFieldState("Field notes"),
        label = "Notebook title",
        supportingText = "Type a title",
        modifier = Modifier.fillMaxWidth(),
    )
    RisoTextField(
        state = rememberTextFieldState(),
        label = "Required title",
        supportingText = "Enter a title",
        isError = true,
        modifier = Modifier.fillMaxWidth(),
    )
    RisoTextField(
        state = rememberTextFieldState("Archived"),
        label = "Disabled field",
        enabled = false,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun StepperDemo() {
    var copies by rememberSaveable { mutableIntStateOf(1) }
    RisoStepper(value = copies, onValueChange = { copies = it }, valueRange = 1..5, label = "Copies")
}

private const val RANDOM_COLOR = "random"

@Composable
internal fun ColorChooserDemo() {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val paletteColor = RisoPaletteColor.entries.firstOrNull { it.name == selected }
    val selection = when {
        paletteColor != null -> RisoColorChoice.Palette(paletteColor)
        selected == RANDOM_COLOR -> RisoColorChoice.Random
        else -> null
    }
    Text(
        when (selection) {
            is RisoColorChoice.Palette -> selection.value.displayName()
            RisoColorChoice.Random -> "Random color"
            null -> "Choose a color"
        },
    )
    RisoColorChooser(
        selection = selection,
        onSelectionChange = {
            selected = when (it) {
                is RisoColorChoice.Palette -> it.value.name
                RisoColorChoice.Random -> RANDOM_COLOR
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LabeledMark(text: String, mark: @Composable (Modifier) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark(Modifier.semantics { contentDescription = text })
        Text(text)
    }
}
