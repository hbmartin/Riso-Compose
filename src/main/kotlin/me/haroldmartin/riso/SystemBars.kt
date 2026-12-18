package me.haroldmartin.riso

import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hides the status and navigation bars of the enclosing dialog's window while this is in the composition. A swipe from
 * the screen edge reveals the bars briefly.
 *
 * Several calls in the same dialog share the bars: they stay hidden until the last call leaves the composition. That
 * call restores the window's previous swipe behavior and shows again only the bars that were visible before the first
 * call hid them.
 *
 * Call it inside a `Dialog`'s content. Outside a dialog window it does nothing.
 */
@Composable
public fun RisoHideSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val owner = Any()
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(attachedView: View) {
                hideSystemBars(owner = owner, view = attachedView)
            }

            override fun onViewDetachedFromWindow(detachedView: View) = Unit
        }

        view.addOnAttachStateChangeListener(listener)
        if (view.isAttachedToWindow) {
            hideSystemBars(owner = owner, view = view)
        }

        onDispose {
            view.removeOnAttachStateChangeListener(listener)
            restoreSystemBars(owner = owner, view = view)
        }
    }
}

// What the window's bars looked like before the first RisoHideSystemBars call hid them, and every call still hiding
// them. It lives in a tag on the dialog's decor view, so it goes away with the window.
private data class HiddenSystemBars(val previousBehavior: Int, val previouslyVisibleTypes: Int, val owners: Set<Any>)

private fun hideSystemBars(owner: Any, view: View) {
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val controller = WindowCompat.getInsetsController(window, view)
    val hidden = window.hiddenSystemBars() ?: HiddenSystemBars(
        previousBehavior = controller.systemBarsBehavior,
        previouslyVisibleTypes = visibleSystemBarTypes(window),
        owners = emptySet(),
    )
    if (owner in hidden.owners) return
    window.setHiddenSystemBars(hidden.copy(owners = hidden.owners + owner))
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

private fun restoreSystemBars(owner: Any, view: View) {
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val hidden = window.hiddenSystemBars()?.takeIf { owner in it.owners } ?: return
    val remainingOwners = hidden.owners - owner
    if (remainingOwners.isNotEmpty()) {
        window.setHiddenSystemBars(hidden.copy(owners = remainingOwners))
    } else {
        window.setHiddenSystemBars(null)
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = hidden.previousBehavior
        if (hidden.previouslyVisibleTypes != 0) {
            controller.show(hidden.previouslyVisibleTypes)
        }
    }
}

private fun Window.hiddenSystemBars(): HiddenSystemBars? =
    decorView.getTag(R.id.riso_hidden_system_bars) as? HiddenSystemBars

private fun Window.setHiddenSystemBars(hidden: HiddenSystemBars?) {
    decorView.setTag(R.id.riso_hidden_system_bars, hidden)
}

// Without insets to read yet, assume the bars were visible, as they are when a dialog opens.
private fun visibleSystemBarTypes(window: Window): Int {
    val insets = ViewCompat.getRootWindowInsets(window.decorView) ?: return WindowInsetsCompat.Type.systemBars()
    return listOf(WindowInsetsCompat.Type.statusBars(), WindowInsetsCompat.Type.navigationBars())
        .filter(insets::isVisible)
        .fold(initial = 0) { types, type -> types or type }
}
