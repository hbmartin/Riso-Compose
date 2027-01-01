package me.haroldmartin.riso

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

// A window keeps one owner per physical key. Disabling or switching the target during a held press
// cannot move a second pager, even if focus moves or a newer explicit handler takes priority.
internal class PagingKeys {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var owners = emptyMap<Key, RisoPager>()

    fun clear() {
        owners = emptyMap()
    }

    fun onKey(event: KeyEvent, pager: RisoPager?): Boolean {
        val isForward = when (event.key) {
            Key.PageDown, Key.VolumeDown -> true
            Key.PageUp, Key.VolumeUp -> false
            else -> return false
        }
        return when (event.type) {
            KeyEventType.KeyDown -> press(event = event, pager = pager, isForward = isForward)
            KeyEventType.KeyUp -> release(event.key, pager)
            else -> false
        }
    }

    // An inner scroll must let the release bubble back through any handlers the press passed.
    private fun release(key: Key, pager: RisoPager?): Boolean {
        val owner = owners[key] ?: return false
        val isOwner = pager == null || pager === owner
        if (isOwner) owners -= key
        return isOwner
    }

    private fun press(event: KeyEvent, pager: RisoPager?, isForward: Boolean): Boolean {
        if (event.nativeKeyEvent.repeatCount == 0) owners -= event.key
        val owner = owners[event.key]
        if (owner != null && owner !== pager) return true
        val isTurn = !event.isPagingShortcut() && pager != null && pager.canTurn(isForward)
        if (isTurn) {
            owners += event.key to pager
            pager.turnPage(isForward)
        } else {
            owners -= event.key
        }
        return isTurn
    }
}

// Shortcuts pass on: Ctrl with any paging key, and Shift, Alt or Meta with a volume key. verticalScroll only leaves
// Page Up and Page Down alone with Ctrl, so passing them on with another modifier would scroll a raw viewport.
private fun KeyEvent.isPagingShortcut(): Boolean {
    val isPageKey = key == Key.PageDown || key == Key.PageUp
    return if (isPageKey) isCtrlPressed else isCtrlPressed || isAltPressed || isMetaPressed || isShiftPressed
}
