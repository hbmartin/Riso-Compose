package me.haroldmartin.riso.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.allCaps
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import me.haroldmartin.riso.RisoColorChoice
import me.haroldmartin.riso.RisoColorChooser
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.riso.RisoSearchField
import me.haroldmartin.riso.RisoStepper
import me.haroldmartin.riso.RisoTextField
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.displayName

private const val MAX_COPIES = 5
private const val RANDOM_COLOR = "random"
private val SHELF_CODE_CAPITALS = InputTransformation.allCaps(Locale(java.util.Locale.ROOT))

@Composable
internal fun ColumnScope.TextFieldDemo() {
    val requiredTitle = rememberTextFieldState()
    var shelfCode by rememberSaveable { mutableStateOf("") }
    RisoTextField(
        state = rememberTextFieldState("Field notes"),
        label = "Notebook title",
        supportingText = "Type a title",
        modifier = Modifier.fillMaxWidth(),
    )
    RisoTextField(
        state = requiredTitle,
        label = "Required title",
        supportingText = "Enter a title",
        isError = requiredTitle.text.isBlank(),
        modifier = Modifier.fillMaxWidth(),
    )
    // Transform before reporting so typing a over a selected A still moves the cursor past it.
    RisoTextField(
        value = shelfCode,
        onValueChange = { shelfCode = it },
        inputTransformation = SHELF_CODE_CAPITALS,
        label = "Shelf code",
        supportingText = "Shown in capitals",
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
internal fun ColumnScope.SearchFieldDemo() {
    val queryState = rememberTextFieldState()
    var lastSubmitted by rememberSaveable { mutableStateOf("") }
    RisoSearchField(
        state = queryState,
        label = "Search articles",
        onSearch = { lastSubmitted = it },
        onClear = {
            queryState.clearText()
            lastSubmitted = ""
        },
        modifier = Modifier.fillMaxWidth(),
        placeholder = "Title or topic",
    )
    Text(
        text = if (lastSubmitted.isEmpty()) "No search submitted" else "Last search: $lastSubmitted",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    RisoSearchField(
        state = rememberTextFieldState("Archived query"),
        label = "Disabled search",
        onSearch = {},
        onClear = {},
        modifier = Modifier.fillMaxWidth(),
        enabled = false,
    )
}

@Composable
internal fun ColumnScope.StepperDemo() {
    var copies by rememberSaveable { mutableIntStateOf(1) }
    RisoStepper(value = copies, onValueChange = { copies = it }, valueRange = 1..MAX_COPIES, label = "Copies")
}

@Composable
internal fun ColumnScope.ColorChooserDemo() {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val paletteColor = RisoPaletteColor.entries.firstOrNull { it.name == selected }
    val selection = when {
        paletteColor != null -> RisoColorChoice.Palette(paletteColor)
        selected == RANDOM_COLOR -> RisoColorChoice.Random
        else -> null
    }
    Text(
        text = when (selection) {
            is RisoColorChoice.Palette -> selection.value.displayName()
            RisoColorChoice.Random -> "Random color"
            null -> "Choose a color"
        },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (paletteColor != null) {
        Text(
            text = "Text in its content color",
            color = paletteColor.contentColor,
            modifier = Modifier.background(paletteColor.color).padding(RisoTheme.spacing.small),
        )
    }
    RisoColorChooser(
        selection = selection,
        onSelectionChange = { choice ->
            selected = when (choice) {
                is RisoColorChoice.Palette -> choice.value.name
                RisoColorChoice.Random -> RANDOM_COLOR
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    RisoColorChooser(
        selection = RisoColorChoice.Palette(RisoPaletteColor.BlueGray),
        onSelectionChange = {},
        modifier = Modifier.fillMaxWidth(),
        enabled = false,
    )
}
