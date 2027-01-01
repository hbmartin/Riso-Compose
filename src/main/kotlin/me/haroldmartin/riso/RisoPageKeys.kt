@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat

/**
 * Chooses which [pager] gets unhandled page keys. A single list or pane already pages after a tap.
 * Use this for custom routing, such as two independent lists. Focused controls get the first chance.
 * While any registration exists in the window, automatic routing yields to these registrations, even if
 * all are disabled. The last enabled registration that can turn a page wins.
 *
 * At the edge the key passes through. Volume paging requires [RisoPaging.volumeKeys]. Call inside a dialog
 * to affect only its window. On Android 8 the host must be an AndroidX ComponentActivity.
 *
 * @param pager The state of the list or pane to move.
 * @param enabled Whether this registration handles keys. Defaults to the theme's hardware paging switch.
 */
@Composable
public fun RisoPageKeys(pager: RisoPager, enabled: Boolean = RisoTheme.paging.keys) {
    rememberPageTarget(pager = pager, paging = RisoTheme.paging.copy(keys = enabled), isExplicit = true)
}

// A pane can host its own list or scroll instead of the scaffold's scroll.
@Suppress("CompositionLocalAllowlist")
internal val LocalPageTarget = staticCompositionLocalOf { true }

@Composable
internal fun rememberPageTarget(
    pager: RisoPager,
    paging: RisoPaging,
    isExplicit: Boolean = false,
    isAutomatic: Boolean = true,
): PageTarget {
    val view = LocalView.current
    val current by rememberUpdatedState(pager)
    val options by rememberUpdatedState(paging)
    val isEligible by rememberUpdatedState(isAutomatic && LocalPageTarget.current)
    val target = remember(key1 = view, key2 = isExplicit) {
        PageTarget(
            view = view,
            isExplicit = isExplicit,
            pager = { current },
            paging = { options },
            isEligible = { isEligible },
        )
    }
    // Swapping pagers leaves priority alone. Re-enabling moves a registration to the front.
    DisposableEffect(target) {
        val window = view.rootView.pageKeys()
        window.add(target)
        onDispose { window.remove(target) }
    }
    if (isExplicit && paging.keys) {
        DisposableEffect(target) {
            view.rootView.pageKeys().prioritize(target)
            onDispose {}
        }
    }
    return target
}

internal class PageTarget(
    val view: View,
    val isExplicit: Boolean,
    val pager: () -> RisoPager,
    val paging: () -> RisoPaging,
    val isEligible: () -> Boolean,
) {
    fun focused(event: KeyEvent): Boolean = view.rootView.pageKeys().dispatch(event, this)

    fun accepts(event: KeyEvent): Boolean {
        val isVolume = event.key == Key.VolumeUp || event.key == Key.VolumeDown
        val config = paging()
        return config.keys && (!isVolume || config.volumeKeys)
    }
}

private fun View.pageKeys(): WindowPageKeys =
    getTag(R.id.riso_page_keys) as? WindowPageKeys ?: WindowPageKeys(this).also { setTag(R.id.riso_page_keys, it) }

// The decor view owns pending presses, including across a focus or enabled-state change. Keeping only one
// listener also makes AndroidX's pre-28 dispatch order agree with Android's own.
@Suppress("AvoidVarsExceptWithDelegate")
private class WindowPageKeys(private val root: View) {
    private var targets = emptyList<PageTarget>()
    private val keys = PagingKeys()
    private var focusedEvent: android.view.KeyEvent? = null
    private val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event -> dispatch(KeyEvent(event)) }

    private val windowFocus = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
        if (!hasFocus) {
            keys.clear()
            focusedEvent = null
        }
    }

    fun add(target: PageTarget) {
        if (targets.isEmpty()) {
            root.viewTreeObserver.addOnWindowFocusChangeListener(windowFocus)
            ViewCompat.addOnUnhandledKeyEventListener(root, listener)
        }
        targets += target
    }

    fun prioritize(target: PageTarget) {
        targets = targets - target + target
    }

    fun remove(target: PageTarget) {
        targets -= target
        if (targets.isEmpty()) {
            root.viewTreeObserver.removeOnWindowFocusChangeListener(windowFocus)
            ViewCompat.removeOnUnhandledKeyEventListener(root, listener)
            root.setTag(R.id.riso_page_keys, null)
        }
    }

    fun dispatch(event: KeyEvent, focused: PageTarget? = null): Boolean = when {
        !event.isPagingKey() -> false
        event.type == KeyEventType.KeyUp -> keys.onKey(event, pager = focused?.pager())
        else -> keys.onKey(event, pager = resolve(event, focused))
    }

    private fun resolve(event: KeyEvent, focused: PageTarget?): RisoPager? {
        if (focused != null) {
            // Suppress only the fallback for this dispatch. Android can recycle the native event.
            focusedEvent = event.nativeKeyEvent
            root.post { focusedEvent = null }
        }
        val isEditing = root.findFocus()?.onCheckIsTextEditor() == true
        val target = focused ?: unhandled(event)
        return target?.takeIf { !isEditing && it.accepts(event) }?.pager()
    }

    private fun unhandled(event: KeyEvent): PageTarget? {
        val isForward = event.key == Key.PageDown || event.key == Key.VolumeDown
        val explicit = targets.filter { it.isExplicit }
        return when {
            explicit.isNotEmpty() -> explicit.lastOrNull { it.accepts(event) && it.pager().canTurn(isForward) }
            focusedEvent === event.nativeKeyEvent -> null
            else -> targets.singleOrNull { it.isEligible() && it.view.isShown && it.hasPages() }
        }
    }

    private fun PageTarget.hasPages(): Boolean = pager().hasNext || pager().hasPrevious
}

private fun KeyEvent.isPagingKey(): Boolean =
    key == Key.PageDown || key == Key.PageUp || key == Key.VolumeDown || key == Key.VolumeUp
