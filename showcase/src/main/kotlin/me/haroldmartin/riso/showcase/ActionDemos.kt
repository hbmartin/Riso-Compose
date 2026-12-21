package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoButtonEmphasis
import me.haroldmartin.riso.RisoCard
import me.haroldmartin.riso.RisoDisclosure
import me.haroldmartin.riso.RisoDisclosureRow
import me.haroldmartin.riso.RisoExpandableSection
import me.haroldmartin.riso.RisoFloatingActionButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphs
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoMarkPosition
import me.haroldmartin.riso.RisoSurface
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme

@Composable
internal fun ButtonDemo() {
    var message by rememberSaveable { mutableStateOf("Choose an action") }
    Text(message)
    RisoButton(onClick = { message = "Standard action used" }) { Text("Standard") }
    RisoButton(
        onClick = { message = "Strong action used" },
        emphasis = RisoButtonEmphasis.Strong,
    ) { Text("Strong") }
    RisoButton(onClick = {}, enabled = false) { Text("Disabled") }
}

@Composable
internal fun IconButtonDemo() {
    var marked by rememberSaveable { mutableStateOf(false) }
    Text(if (marked) "Marked" else "Unmarked")
    Row(horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoIconButton(onClick = { marked = true }, contentDescription = "Mark") {
            RisoGlyph(RisoGlyphs.Check)
        }
        RisoIconButton(onClick = { marked = false }, contentDescription = "Clear mark", enabled = marked) {
            RisoGlyph(RisoGlyphs.Close)
        }
    }
}

@Composable
internal fun FloatingActionButtonDemo() {
    var notes by rememberSaveable { mutableIntStateOf(0) }
    Text("Notes added: $notes")
    RisoFloatingActionButton(onClick = { notes++ }) { Text("Add note") }
}

@Composable
internal fun LinkDemo() {
    var shown by rememberSaveable { mutableStateOf(false) }
    RisoLink(text = if (shown) "Hide details" else "Show details", onClick = { shown = !shown })
    if (shown) Text("Details are visible.")
    RisoLink(text = "Disabled link", onClick = {}, enabled = false)
}

@Composable
internal fun ActionRowDemo() {
    var message by rememberSaveable { mutableStateOf("Choose a row") }
    Text(message)
    RisoActionRow(onClick = { message = "Start-marked row activated" }) { Text("Mark at start") }
    RisoActionRow(
        onClick = { message = "End-marked row activated" },
        markPosition = RisoMarkPosition.End,
    ) { Text("Mark at end") }
    RisoActionRow(onClick = {}, enabled = false) { Text("Disabled row") }
}

@Composable
internal fun SurfaceDemo() {
    var strong by rememberSaveable { mutableStateOf(false) }
    RisoSwitchRow(checked = strong, onCheckedChange = { strong = it }) { Text("Strong outline") }
    RisoSurface(
        modifier = Modifier.fillMaxWidth(),
        borderWidth = if (strong) RisoTheme.borders.strong else RisoTheme.borders.standard,
    ) {
        Text("Outlined surface", Modifier.padding(RisoTheme.spacing.medium))
    }
}

@Composable
internal fun CardDemo() {
    var tapped by rememberSaveable { mutableStateOf(false) }
    RisoCard(onClick = { tapped = !tapped }, modifier = Modifier.fillMaxWidth()) {
        Text(if (tapped) "Message changed. Tap to reset." else "Tap to change this message")
    }
    RisoCard(Modifier.fillMaxWidth()) {
        Text("Passive card", Modifier.padding(RisoTheme.spacing.medium))
    }
    RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) {
        Text("Disabled card")
    }
}

@Composable
internal fun DisclosureDemo() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    RisoSwitchRow(checked = expanded, onCheckedChange = { expanded = it }) { Text("Expanded") }
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoDisclosure(expanded = expanded)
        Text(if (expanded) "Expanded mark" else "Collapsed mark")
    }
}

@Composable
internal fun DisclosureRowDemo() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    RisoDisclosureRow(expanded = expanded, onExpandedChange = { expanded = it }) { Text("Details") }
    if (expanded) Text("The details are visible.")
    RisoDisclosureRow(expanded = false, onExpandedChange = {}, enabled = false) { Text("Disabled disclosure") }
}

@Composable
internal fun ExpandableSectionDemo() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    RisoExpandableSection(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        title = { Text("Notes") },
    ) {
        Text("This section starts collapsed.")
    }
    RisoExpandableSection(title = { Text("Summary") }, initiallyExpanded = true) {
        Text("This section starts expanded.")
    }
}

@Composable
internal fun GlyphDemo() {
    var strong by rememberSaveable { mutableStateOf(true) }
    RisoSwitchRow(checked = strong, onCheckedChange = { strong = it }) { Text("Strong strokes") }
    val stroke = if (strong) RisoTheme.borders.strong else RisoTheme.borders.standard
    RisoGlyphs.entries.forEach { glyph ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RisoGlyph(glyph, strokeWidth = stroke)
            Text(glyph.name)
        }
    }
}
