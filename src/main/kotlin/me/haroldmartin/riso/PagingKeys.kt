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

// Turns Page Up, Page Down and the volume keys into page turns. Remembers the keys whose press turned a page, so their
// releases are consumed too.
@Suppress("NoCallbacksInFunctions")
internal class PagingKeys {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var turningKeys: Set<Key> = emptySet()

    fun clear() {
        turningKeys = emptySet()
    }

    // A key that can't turn the page goes on to the system, so the volume keys still change the volume.
    fun onKey(event: KeyEvent, canTurn: (Boolean) -> Boolean, turn: (Boolean) -> Unit): Boolean {
        val isForward = when (event.key) {
            Key.PageDown, Key.VolumeDown -> true
            Key.PageUp, Key.VolumeUp -> false
            else -> return false
        }
        return when (event.type) {
            KeyEventType.KeyDown -> {
                val isTurn = !event.isPagingShortcut() && canTurn(isForward)
                // Forget any earlier repeat of a key that passes on, so its release isn't swallowed.
                turningKeys = if (isTurn) turningKeys + event.key else turningKeys - event.key
                if (isTurn) turn(isForward)
                isTurn
            }

            KeyEventType.KeyUp -> {
                onRelease(event)
            }

            else -> {
                false
            }
        }
    }

    // Consumes the release of a key whose press already turned a page, even after key handling turns off.
    fun onRelease(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyUp) return false
        val isTurning = event.key in turningKeys
        turningKeys = turningKeys - event.key
        return isTurning
    }

    // When paging is turned off during a press we took, keep its repeats and release without turning another page.
    fun onKeyWhileDisabled(event: KeyEvent): Boolean = when (event.type) {
        KeyEventType.KeyDown -> {
            val isRepeat = event.nativeKeyEvent.repeatCount > 0
            // A fresh press can arrive after a system interruption dropped the previous release.
            if (!isRepeat) turningKeys = turningKeys - event.key
            isRepeat && event.key in turningKeys
        }

        KeyEventType.KeyUp -> {
            onRelease(event)
        }

        else -> {
            false
        }
    }
}

internal fun PagingKeys.onKey(event: KeyEvent, pager: RisoPager): Boolean =
    onKey(event = event, canTurn = pager::canTurn, turn = pager::turnPage)

// Shortcuts pass on: Ctrl with any paging key, and Shift, Alt or Meta with a volume key. verticalScroll only leaves
// Page Up and Page Down alone with Ctrl, so passing them on with another modifier would scroll a raw viewport.
private fun KeyEvent.isPagingShortcut(): Boolean {
    val isPageKey = key == Key.PageDown || key == Key.PageUp
    return if (isPageKey) isCtrlPressed else isCtrlPressed || isAltPressed || isMetaPressed || isShiftPressed
}
