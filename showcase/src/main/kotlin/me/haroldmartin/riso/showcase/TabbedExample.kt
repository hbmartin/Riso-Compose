package me.haroldmartin.riso.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTab
import me.haroldmartin.riso.RisoTabBar
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoTopBar
import me.haroldmartin.riso.RisoUndoBar

// The outer layout consumes insets once. Each screen owns its content and any transient bottom bar.
@Composable
internal fun TabbedExample(onClose: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var isVolumeEnabled by rememberSaveable { mutableStateOf(false) }
    val screens = rememberSaveableStateHolder()
    val tabs = listOf(
        RisoTab("Home", icon = { RisoGlyph(RisoGlyphKind.Clock) }),
        RisoTab("Notes", icon = { RisoGlyph(RisoGlyphKind.Edit) }),
        RisoTab("Settings", icon = { RisoGlyph(RisoGlyphKind.Settings) }),
    )
    val back = { if (index == 0) onClose() else index = 0 }
    BackHandler(onBack = back)
    RisoTheme(colors = RisoTheme.colors, paging = RisoTheme.paging.copy(volumeKeys = isVolumeEnabled)) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            RisoTopBar(title = tabs[index].label, onBack = back)
            Box(modifier = Modifier.weight(1f)) {
                screens.SaveableStateProvider(index) {
                    when (index) {
                        0 -> HomeScreen()
                        1 -> ListEditorExample()
                        else -> SettingsExample(volume = isVolumeEnabled, onVolumeChange = { isVolumeEnabled = it })
                    }
                }
            }
            RisoTabBar(tabs = tabs, selectedIndex = index, onSelect = { index = it })
        }
    }
}

@Composable
private fun HomeScreen() {
    var isHidden by rememberSaveable { mutableStateOf(false) }
    RisoScaffold(
        primaryPane = {
            if (isHidden) {
                Text("No reminders")
            } else {
                Text("Morning reminder")
                RisoButton(onClick = { isHidden = true }) { Text("Remove") }
            }
        },
        bottomBar = {
            if (isHidden) RisoUndoBar(message = "Reminder removed", onUndo = { isHidden = false })
        },
    )
}
