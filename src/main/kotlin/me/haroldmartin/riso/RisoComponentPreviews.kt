@file:Suppress("MagicNumber")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview

@Preview(showBackground = true, widthDp = 480)
@Composable
private fun MonochromeComponentsPreview() {
    RisoTheme {
        ComponentGallery()
    }
}

@Preview(showBackground = true, widthDp = 900)
@Composable
private fun AccentComponentsPreview() {
    RisoTheme(accent = Color(0xFF546E7A)) {
        ComponentGallery()
    }
}

@Composable
private fun ComponentGallery() {
    var isChecked by remember { mutableStateOf(true) }
    var radio by remember { mutableStateOf("One") }
    var stepper by remember { mutableIntStateOf(2) }
    var choice by remember { mutableStateOf<RisoColorChoice>(RisoColorChoice.Random) }
    var speed by remember { mutableIntStateOf(1) }
    Column(
        modifier = Modifier.padding(RisoTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoButton(onClick = {}, emphasis = RisoButtonEmphasis.Strong) { Text("Strong action") }
        RisoButton(onClick = {}, enabled = false) { Text("Disabled action") }
        RisoSwitchRow(checked = isChecked, onCheckedChange = { isChecked = it }) { Text("Switch") }
        RisoCheckboxRow(checked = isChecked, onCheckedChange = { isChecked = it }) { Text("Checkbox") }
        RisoRadioGroup(
            options = listOf("One", "Two"),
            selected = radio,
            onSelectionChange = { radio = it },
        ) { option ->
            Text(option)
        }
        RisoStepper(
            value = stepper,
            onValueChange = { stepper = it },
            valueRange = 0..4,
            modifier = Modifier.fillMaxWidth(),
            label = "Stepper",
        )
        RisoColorChooser(selection = choice, onSelectionChange = { choice = it })
        RisoOptionGroup(
            options = listOf("Slow" to 1, "Fast" to 2),
            selected = speed,
            onSelectionChange = { speed = it },
            label = "Speed",
        )
        RisoTextField(state = rememberTextFieldState("B3/S23"), label = "Rule")
        Row(horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
            RisoGlyphs.entries.forEach { glyph -> RisoGlyph(glyph = glyph) }
        }
    }
}
