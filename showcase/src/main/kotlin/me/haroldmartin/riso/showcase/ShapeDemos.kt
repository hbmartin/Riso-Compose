package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoDayButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoStepper
import me.haroldmartin.riso.RisoTab
import me.haroldmartin.riso.RisoTabBar
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoTickRing
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private const val RING_TICKS = 12
private const val RING_START = 5

private enum class Place(val title: String, val glyph: RisoGlyphKind) {
    Notes("Notes", RisoGlyphKind.Edit),
    Calendar("Calendar", RisoGlyphKind.Calendar),
    Search("Search", RisoGlyphKind.Search),
}

@Composable
internal fun ColumnScope.DayButtonDemo() {
    var days by rememberSaveable { mutableStateOf(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)) }
    Text(
        text = if (days.isEmpty()) "Never rings" else "Rings on " + days.sorted().joinToString { it.inFull() },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Row {
        DayOfWeek.entries.forEach { day ->
            RisoDayButton(
                checked = day in days,
                onCheckedChange = { isOn -> days = if (isOn) days + day else days - day },
                contentDescription = day.inFull(),
                modifier = Modifier.weight(1f),
            ) {
                Text(day.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.ENGLISH))
            }
        }
    }
}

private fun DayOfWeek.inFull(): String = getDisplayName(TextStyle.FULL_STANDALONE, Locale.ENGLISH)

@Composable
internal fun ColumnScope.TabBarDemo() {
    var current by rememberSaveable { mutableStateOf(Place.Notes) }
    Text(
        text = "You are in ${current.title}",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    RisoTabBar {
        Place.entries.forEach { place ->
            RisoTab(
                selected = place == current,
                onClick = { current = place },
                icon = { RisoGlyph(place.glyph) },
            ) { Text(place.title) }
        }
    }
}

@Composable
internal fun ColumnScope.TickRingDemo() {
    var filled by rememberSaveable { mutableIntStateOf(RING_START) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoTickRing(filled = filled, modifier = Modifier.size(160.dp), count = RING_TICKS) { Text("$filled hours") }
        RisoStepper(value = filled, onValueChange = { filled = it }, valueRange = 0..RING_TICKS, label = "Hours left")
    }
}
