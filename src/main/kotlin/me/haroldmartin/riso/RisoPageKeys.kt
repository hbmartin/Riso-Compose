package me.haroldmartin.riso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat

/**
 * Turns [pager]'s pages with the device's page buttons, even when nothing in it has focus.
 *
 * Compose sends keys to the focused element, and after a tap or a swipe there usually isn't one, so a list's own key
 * handling never hears a hardware button. This effect handles Page Up, Page Down and the volume keys that nothing else
 * in the window has handled. Call it once per screen, for the content the buttons should move. When several are
 * active, the one enabled last that can turn its page does.
 *
 * A key that can't turn the page passes through, so at either end a volume key still changes the volume. Keys reach
 * only the window that has input focus, so for a list inside a dialog, call this inside the dialog. On Android 8.0 and
 * 8.1 the window has to belong to an AndroidX `ComponentActivity`.
 *
 * Give each physical key press one owner. Because [RisoPageKeys] handles only unhandled events while a focused
 * [RisoPagedColumn] or scrolling pane has its own key handler, disable both paths together when a search field or
 * editor owns focus or when a modal dialog is open, and bind both paths to the same active pane in two-pane layouts.
 *
 * @param pager The state of the list or pane to move.
 * @param enabled Whether the keys turn pages.
 */
@Composable
public fun RisoPageKeys(pager: RisoPager, enabled: Boolean = true) {
    val view = LocalView.current
    val currentPager by rememberUpdatedState(pager)
    // Outlives the listener, so a key pressed before a change is still released here.
    val keys = remember(view) { PagingKeys() }
    // The listener added last hears a key first, so enabling this adds it again, after the others. A disabled one stays
    // for the releases it's still waiting for.
    DisposableEffect(view, enabled) {
        val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event ->
            val keyEvent = KeyEvent(event)
            if (enabled) keys.onKey(event = keyEvent, pager = currentPager) else keys.onRelease(keyEvent)
        }
        ViewCompat.addOnUnhandledKeyEventListener(view, listener)
        onDispose { ViewCompat.removeOnUnhandledKeyEventListener(view, listener) }
    }
}
