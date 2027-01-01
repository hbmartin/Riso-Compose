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

// A window keeps one holder per physical key: whatever first turns a page for a press has the key until its release.
// Disabling or switching the target during a held press cannot move a second pager, even if focus moves or a newer
// explicit handler takes priority, and neither can the holder reaching its last page.
internal class PagingKeys {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var held = emptyMap<Key, Held>()

    fun clear() {
        held = emptyMap()
    }

    // What a pressed key is turning pages for, as it was named when the press was taken. The key's repeats are the
    // holder's, whichever handler they come to.
    fun holder(key: Key): Any? = held[key]?.holder

    fun onKey(event: KeyEvent, pager: RisoPager?, holder: Any? = pager): Boolean {
        val isForward = when (event.key) {
            Key.PageDown, Key.VolumeDown -> true
            Key.PageUp, Key.VolumeUp -> false
            else -> return false
        }
        return when (event.type) {
            KeyEventType.KeyDown -> press(event = event, pager = pager, holder = holder, isForward = isForward)
            KeyEventType.KeyUp -> release(event.key, pager)
            else -> false
        }
    }

    // An inner scroll must let the release bubble back through any handlers the press passed. A press whose repeats
    // went on past the pager's last page has its release go on too, to whatever took those repeats.
    private fun release(key: Key, pager: RisoPager?): Boolean {
        val press = held[key] ?: return false
        val isOwner = pager == null || pager === press.pager
        if (isOwner || press.hasPassed) held -= key
        return isOwner && !press.hasPassed
    }

    private fun press(event: KeyEvent, pager: RisoPager?, holder: Any?, isForward: Boolean): Boolean {
        if (event.nativeKeyEvent.repeatCount == 0) held -= event.key
        val press = held[event.key]
        // The holder no longer takes the key, or has another pager now. Nothing else may turn for this press.
        if (press != null && press.pager !== pager) return true
        val isTurn = !event.isPagingShortcut() && pager != null && pager.canTurn(isForward)
        if (isTurn) {
            held += event.key to Held(pager = pager, holder = holder, hasPassed = press?.hasPassed == true)
            pager.turnPage(isForward)
        } else if (press != null) {
            held += event.key to press.copy(hasPassed = true)
        }
        return isTurn
    }

    private data class Held(val pager: RisoPager, val holder: Any?, val hasPassed: Boolean)
}

// Shortcuts pass on: Ctrl with any paging key, and Shift, Alt or Meta with a volume key. verticalScroll only leaves
// Page Up and Page Down alone with Ctrl, so passing them on with another modifier would scroll a raw viewport.
private fun KeyEvent.isPagingShortcut(): Boolean {
    val isPageKey = key == Key.PageDown || key == Key.PageUp
    return if (isPageKey) isCtrlPressed else isCtrlPressed || isAltPressed || isMetaPressed || isShiftPressed
}
