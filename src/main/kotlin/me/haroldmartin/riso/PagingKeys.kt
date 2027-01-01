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
    fun holder(key: Key): PageTarget? = held[key]?.holder

    fun onKey(event: KeyEvent, pager: RisoPager?, holder: PageTarget? = null): Boolean {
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

    private fun press(event: KeyEvent, pager: RisoPager?, holder: PageTarget?, isForward: Boolean): Boolean {
        if (event.nativeKeyEvent.repeatCount == 0) held -= event.key
        val press = held[event.key]
        val isShortcut = event.isPagingShortcut()
        val isDifferentPager = press != null && press.pager !== pager
        val isTurn = !isShortcut && !isDifferentPager && pager != null && pager.canTurn(isForward)
        // A hold cannot switch to another pager. At the holder's edge an ordinary Compose parent could still
        // scroll by a raw viewport, so consume dedicated repeats there as well.
        val isHeldRepeat = press != null && !isShortcut && (isDifferentPager || event.isDedicatedPageKey())
        if (isTurn) {
            held += event.key to Held(pager = pager, holder = holder, hasPassed = press?.hasPassed == true)
            pager.turnPage(isForward)
        } else if (press != null && !isHeldRepeat) {
            held += event.key to press.copy(hasPassed = true)
        }
        return isTurn || isHeldRepeat
    }

    private data class Held(val pager: RisoPager, val holder: PageTarget?, val hasPassed: Boolean)
}

internal fun KeyEvent.isDedicatedPageKey(): Boolean = key == Key.PageUp || key == Key.PageDown

// Shortcuts pass on: Ctrl with any paging key, and Shift, Alt or Meta with a volume key. verticalScroll only leaves
// Page Up and Page Down alone with Ctrl, so passing them on with another modifier would scroll a raw viewport.
private fun KeyEvent.isPagingShortcut(): Boolean =
    if (isDedicatedPageKey()) isCtrlPressed else isCtrlPressed || isAltPressed || isMetaPressed || isShiftPressed
