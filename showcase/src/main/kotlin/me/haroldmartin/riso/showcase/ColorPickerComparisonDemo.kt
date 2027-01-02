package me.haroldmartin.riso.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoColorChoice
import me.haroldmartin.riso.RisoColorChooser
import me.haroldmartin.riso.RisoExpandableSection
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.riso.RisoPaletteColor
import me.haroldmartin.riso.RisoRadioRow
import me.haroldmartin.riso.RisoSectionHeading
import me.haroldmartin.riso.RisoSegmentedControl
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.displayName
import me.haroldmartin.riso.risoClickable

private const val COMPACT_MARKER = 12
private const val LARGE_MARKER = 20
private const val TEXT_ONLY_DESTINATION = "Inbox (no color)"

// Minimum sRGB relative luminance at which black contrasts more than white.
private const val BLACK_CHECK_MIN_LUMINANCE = 0.1791288f

private enum class AccentSource(val label: String) {
    Todos("Todos"),
    Stock("Stock"),
    Candidate("Candidate"),
    ;

    fun fill(sample: AccentTrialColor): Color = when (this) {
        Todos -> sample.todosLight
        Stock -> sample.stockMatch.color
        Candidate -> sample.candidate
    }
}

@Composable
internal fun ColumnScope.ColorPickerComparisonDemo() {
    StockPicker()
    CandidatePicker()
    RisoSectionHeading("Compare accents")
    RisoExpandableSection(title = { Text("Large comparison tiles") }) { AccentTiles() }
    AccentRows()
}

@Composable
private fun ColumnScope.StockPicker() {
    var selected by rememberSaveable { mutableStateOf(RisoPaletteColor.Red) }
    RisoSectionHeading("Stock picker")
    PickerPreview(label = selected.displayName(), color = selected.color)
    RisoColorChooser(
        selection = RisoColorChoice.Palette(selected),
        onSelectionChange = { choice ->
            if (choice is RisoColorChoice.Palette) selected = choice.value
        },
        modifier = Modifier.fillMaxWidth(),
        showRandom = false,
    )
}

@Composable
private fun ColumnScope.CandidatePicker() {
    var selected by rememberSaveable { mutableStateOf(AccentTrialColor.Red) }
    RisoSectionHeading("Candidate picker")
    PickerPreview(label = selected.label, color = selected.candidate)
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        AccentTrialColor.entries.forEach { sample ->
            CandidateTile(sample = sample, isSelected = selected == sample, onClick = { selected = sample })
        }
    }
}

@Composable
private fun CandidateTile(sample: AccentTrialColor, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RisoTheme.shapes.control
    Swatch(
        color = sample.candidate,
        size = RisoTheme.layout.minimumTouchTarget,
        modifier = Modifier
            .risoClickable(role = Role.RadioButton, outline = shape, onClick = onClick)
            .semantics {
                contentDescription = sample.label
                selected = isSelected
            },
        borderWidth = if (isSelected) RisoTheme.borders.strong else RisoTheme.borders.standard,
    ) {
        if (isSelected) {
            RisoGlyph(
                glyph = RisoGlyphKind.Check,
                modifier = Modifier.size(RisoTheme.layout.checkMarkSize),
                color = if (sample.candidate.luminance() >= BLACK_CHECK_MIN_LUMINANCE) Color.Black else Color.White,
            )
        }
    }
}

@Composable
private fun PickerPreview(label: String, color: Color) {
    RisoListItem(
        title = {
            Row(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Swatch(color = color, size = COMPACT_MARKER.dp, shape = CircleShape)
                Text("Selected: $label")
            }
        },
        selected = true,
    )
}

@Composable
private fun ColumnScope.AccentTiles() {
    AccentTileColumns { source ->
        Text(source.label, style = RisoTheme.typography.supporting, textAlign = TextAlign.Center)
    }
    AccentTrialColor.entries.forEach { sample ->
        Text(sample.label)
        AccentTileColumns { source ->
            Swatch(color = source.fill(sample), size = RisoTheme.layout.minimumTouchTarget)
        }
    }
}

@Composable
private fun AccentTileColumns(content: @Composable (AccentSource) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentSource.entries.forEach { source ->
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { content(source) }
        }
    }
}

@Composable
private fun ColumnScope.AccentRows() {
    var source by rememberSaveable { mutableStateOf(AccentSource.Todos) }
    var markerSize by rememberSaveable { mutableIntStateOf(COMPACT_MARKER) }
    var areFillsHidden by rememberSaveable { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf<AccentTrialColor?>(AccentTrialColor.Red) }
    RisoSegmentedControl(
        options = AccentSource.entries,
        selected = source,
        onSelectionChange = { source = it },
        label = "Row colors",
    ) { it.label }
    RisoSegmentedControl(
        options = listOf(COMPACT_MARKER, LARGE_MARKER),
        selected = markerSize,
        onSelectionChange = { markerSize = it },
        label = "Marker size",
    ) { "$it dp" }
    RisoSwitchRow(checked = areFillsHidden, onCheckedChange = { areFillsHidden = it }) { Text("Hide marker fills") }
    Text(
        text = "Editor destination: ${destination?.label ?: TEXT_ONLY_DESTINATION}",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Column(modifier = Modifier.selectableGroup()) {
        AccentTrialColor.entries.forEach { sample ->
            RisoRadioRow(selected = destination == sample, onClick = { destination = sample }) {
                Box(modifier = Modifier.width(LARGE_MARKER.dp), contentAlignment = Alignment.Center) {
                    Swatch(
                        color = if (areFillsHidden) null else source.fill(sample),
                        size = markerSize.dp,
                        shape = CircleShape,
                    )
                }
                Text(sample.label)
            }
        }
        RisoRadioRow(selected = destination == null, onClick = { destination = null }) {
            Box(modifier = Modifier.width(LARGE_MARKER.dp))
            Text(TEXT_ONLY_DESTINATION)
        }
    }
}

@Composable
private fun Swatch(
    color: Color?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RisoTheme.shapes.control,
    borderWidth: Dp = RisoTheme.borders.standard,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color = color ?: Color.Transparent, shape = shape)
            .border(width = borderWidth, color = RisoTheme.colors.outline, shape = shape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
