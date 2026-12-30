package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoButtonEmphasis
import me.haroldmartin.riso.RisoCard
import me.haroldmartin.riso.RisoDisclosure
import me.haroldmartin.riso.RisoDisclosureRow
import me.haroldmartin.riso.RisoExpandableSection
import me.haroldmartin.riso.RisoFloatingActionButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoMarkPosition
import me.haroldmartin.riso.RisoSurface
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme

@Composable
internal fun ColumnScope.ButtonDemo() {
    var message by rememberSaveable { mutableStateOf("Choose an action") }
    Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoButton(onClick = { message = "Standard action used" }) { Text("Standard") }
    RisoButton(
        onClick = { message = "Strong action used" },
        emphasis = RisoButtonEmphasis.Strong,
    ) { Text("Strong") }
    RisoButton(onClick = {}, enabled = false) { Text("Disabled") }
}

@Composable
internal fun ColumnScope.IconButtonDemo() {
    var isMarked by rememberSaveable { mutableStateOf(false) }
    Text(
        text = if (isMarked) "Marked" else "Unmarked",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoIconButton(onClick = { isMarked = true }, contentDescription = "Mark") {
            RisoGlyph(RisoGlyphKind.Check)
        }
        RisoIconButton(onClick = { isMarked = false }, contentDescription = "Clear mark", enabled = isMarked) {
            RisoGlyph(RisoGlyphKind.Close)
        }
    }
}

@Composable
internal fun ColumnScope.FloatingActionButtonDemo() {
    var notes by rememberSaveable { mutableIntStateOf(0) }
    Text("Notes added: $notes", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoFloatingActionButton(onClick = { notes++ }) { Text("Add note") }
}

@Composable
internal fun ColumnScope.LinkDemo() {
    var isShown by rememberSaveable { mutableStateOf(false) }
    RisoLink(text = if (isShown) "Hide details" else "Show details", onClick = { isShown = !isShown })
    if (isShown) Text("Details are visible.")
    RisoLink(text = "Disabled link", onClick = {}, enabled = false)
}

@Composable
internal fun ColumnScope.ActionRowDemo() {
    var message by rememberSaveable { mutableStateOf("Choose a row") }
    Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoActionRow(onClick = { message = "Start-marked row activated" }) { Text("Mark at start") }
    RisoActionRow(
        onClick = { message = "End-marked row activated" },
        markPosition = RisoMarkPosition.End,
    ) { Text("Mark at end") }
    RisoActionRow(onClick = {}, enabled = false) { Text("Disabled row") }
}

@Composable
internal fun ColumnScope.SurfaceDemo() {
    var isStrong by rememberSaveable { mutableStateOf(false) }
    RisoSwitchRow(checked = isStrong, onCheckedChange = { isStrong = it }) { Text("Strong outline") }
    RisoSurface(
        modifier = Modifier.fillMaxWidth(),
        borderWidth = if (isStrong) RisoTheme.borders.strong else RisoTheme.borders.standard,
    ) {
        Text("Outlined surface", Modifier.padding(RisoTheme.spacing.medium))
    }
}

@Composable
internal fun ColumnScope.CardDemo() {
    var isTapped by rememberSaveable { mutableStateOf(false) }
    RisoCard(onClick = { isTapped = !isTapped }, modifier = Modifier.fillMaxWidth()) {
        Text(if (isTapped) "Message changed. Tap to reset." else "Tap to change this message")
    }
    RisoCard(Modifier.fillMaxWidth()) {
        Text("Passive card", Modifier.padding(RisoTheme.spacing.medium))
    }
    RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) {
        Text("Disabled card")
    }
}

@Composable
internal fun ColumnScope.DisclosureDemo() {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    RisoSwitchRow(checked = isExpanded, onCheckedChange = { isExpanded = it }) { Text("Expanded") }
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoDisclosure(expanded = isExpanded)
        Text(if (isExpanded) "Expanded mark" else "Collapsed mark")
    }
}

@Composable
internal fun ColumnScope.DisclosureRowDemo() {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    RisoDisclosureRow(expanded = isExpanded, onExpandedChange = { isExpanded = it }) { Text("Details") }
    if (isExpanded) Text("The details are visible.")
    RisoDisclosureRow(expanded = false, onExpandedChange = {}, enabled = false) { Text("Disabled disclosure") }
}

@Composable
internal fun ColumnScope.ExpandableSectionDemo() {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    RisoExpandableSection(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        title = { Text("Notes") },
    ) {
        Text("This section starts collapsed.")
    }
    RisoExpandableSection(title = { Text("Summary") }, initiallyExpanded = true) {
        Text("This section starts expanded.")
    }
}

@Composable
internal fun ColumnScope.GlyphDemo() {
    var isStrong by rememberSaveable { mutableStateOf(true) }
    RisoSwitchRow(checked = isStrong, onCheckedChange = { isStrong = it }) { Text("Strong strokes") }
    val stroke = if (isStrong) RisoTheme.borders.strong else RisoTheme.borders.standard
    RisoGlyphKind.entries.forEach { glyph ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RisoGlyph(glyph, strokeWidth = stroke)
            Text(glyph.name)
        }
    }
}
