package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.ColumnScope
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
import me.haroldmartin.riso.RisoBanner
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.riso.RisoUndoBar

private const val SAMPLE_NOTES = 5

@Composable
internal fun ColumnScope.TopBarDemo() {
    var message by rememberSaveable { mutableStateOf("Choose an action") }
    Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoTopBar(title = "Groceries", onBack = { message = "Went back" }) {
        RisoIconButton(onClick = { message = "More options" }, contentDescription = "More options") {
            RisoGlyph(RisoGlyphKind.Ellipsis)
        }
    }
    RisoTopBar(title = "Settings")
}

@Composable
internal fun ColumnScope.BannerDemo() {
    var isOffline by rememberSaveable { mutableStateOf(true) }
    if (isOffline) {
        RisoBanner(message = "You're offline", glyph = RisoGlyphKind.Error) {
            RisoButton(onClick = { isOffline = false }) { Text("Try again") }
        }
    } else {
        RisoBanner(message = "Back online") {
            RisoButton(onClick = { isOffline = true }) { Text("Go offline") }
        }
    }
}

@Composable
internal fun ColumnScope.UndoBarDemo() {
    var notes by rememberSaveable { mutableIntStateOf(SAMPLE_NOTES) }
    var isUndoShown by rememberSaveable { mutableStateOf(false) }
    Text("Notes: $notes")
    RisoButton(
        onClick = {
            notes--
            isUndoShown = true
        },
        enabled = notes > 0,
    ) { Text("Delete a note") }
    if (isUndoShown) {
        RisoUndoBar(
            message = "Note deleted",
            onUndo = {
                notes++
                isUndoShown = false
            },
            onDismiss = { isUndoShown = false },
        )
    }
}
