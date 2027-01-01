package me.haroldmartin.riso

import android.os.Build
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hides the status and navigation bars of the enclosing activity or dialog window while this is in the composition.
 * A swipe from the screen edge reveals the bars briefly.
 *
 * Several calls in the same window share the bars: they stay hidden until the last call leaves the composition. That
 * call restores the window's previous swipe behavior and shows again only the bars that were visible before the first
 * call hid them.
 *
 * A dialog owns its own request. A host without a window, such as a preview, is left alone.
 */
@Composable
public fun RisoHideSystemBars() {
    WindowEffect(key = Unit) { window, view ->
        val owner = Any()
        hideSystemBars(owner = owner, window = window, view = view)
        val restore = { restoreSystemBars(owner = owner, window = window, view = view) }
        restore
    }
}

// What the window's bars looked like before the first RisoHideSystemBars call hid them, and every call still hiding
// them. It lives in a tag on the window's decor view, so it goes away with the window.
private data class HiddenSystemBars(val previous: Previous, val owners: Set<Any>) {
    sealed interface Previous

    // From API 30 the platform controller reports the window's real behavior, and the insets its bars' visibility.
    data class ControllerState(val behavior: Int, val visibleTypes: Int) : Previous

    // Before API 30 the compat controller's behavior getter only knows what it set itself, so save the legacy flags.
    data class LegacyFlags(val flags: Int) : Previous
}

// The bars the helper hides, and the only ones it records and restores.
private val hiddenBarTypes = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars()

@Suppress("DEPRECATION")
private const val LEGACY_BAR_FLAGS = View.SYSTEM_UI_FLAG_FULLSCREEN or
    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
    View.SYSTEM_UI_FLAG_IMMERSIVE or
    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

@Suppress("DEPRECATION")
private const val LEGACY_HIDDEN_FLAGS = View.SYSTEM_UI_FLAG_FULLSCREEN or
    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

private fun hideSystemBars(owner: Any, window: Window, view: View) {
    val hidden = window.hiddenSystemBars() ?: HiddenSystemBars(
        previous = currentBars(window, view),
        owners = emptySet(),
    )
    if (owner in hidden.owners) return
    window.setHiddenSystemBars(hidden.copy(owners = hidden.owners + owner))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(hiddenBarTypes)
    } else {
        window.decorView.setLegacyBarFlags(LEGACY_HIDDEN_FLAGS)
    }
}

private fun restoreSystemBars(owner: Any, window: Window, view: View) {
    val hidden = window.hiddenSystemBars()?.takeIf { owner in it.owners } ?: return
    val remainingOwners = hidden.owners - owner
    if (remainingOwners.isNotEmpty()) {
        window.setHiddenSystemBars(hidden.copy(owners = remainingOwners))
    } else {
        window.setHiddenSystemBars(null)
        restoreBars(previous = hidden.previous, window = window, view = view)
    }
}

private fun restoreBars(previous: HiddenSystemBars.Previous, window: Window, view: View) {
    when (previous) {
        is HiddenSystemBars.ControllerState -> {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = previous.behavior
            if (previous.visibleTypes != 0) {
                controller.show(previous.visibleTypes)
            }
        }

        is HiddenSystemBars.LegacyFlags -> {
            window.decorView.setLegacyBarFlags(previous.flags)
        }
    }
}

private fun currentBars(window: Window, view: View): HiddenSystemBars.Previous =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HiddenSystemBars.ControllerState(
            behavior = WindowCompat.getInsetsController(window, view).systemBarsBehavior,
            visibleTypes = visibleBarTypes(window),
        )
    } else {
        HiddenSystemBars.LegacyFlags(window.decorView.legacyBarFlags())
    }

private fun Window.hiddenSystemBars(): HiddenSystemBars? =
    decorView.getTag(R.id.riso_hidden_system_bars) as? HiddenSystemBars

private fun Window.setHiddenSystemBars(hidden: HiddenSystemBars?) {
    decorView.setTag(R.id.riso_hidden_system_bars, hidden)
}

// Without insets to read yet, assume the bars were visible, as they are when a dialog opens.
private fun visibleBarTypes(window: Window): Int {
    val insets = ViewCompat.getRootWindowInsets(window.decorView) ?: return hiddenBarTypes
    return listOf(WindowInsetsCompat.Type.statusBars(), WindowInsetsCompat.Type.navigationBars())
        .filter(insets::isVisible)
        .fold(initial = 0) { types, type -> types or type }
}

@Suppress("DEPRECATION")
private fun View.legacyBarFlags(): Int = systemUiVisibility and LEGACY_BAR_FLAGS

// Replaces only the bar flags, leaving every other system UI flag as it was.
@Suppress("DEPRECATION")
private fun View.setLegacyBarFlags(flags: Int) {
    systemUiVisibility = systemUiVisibility and LEGACY_BAR_FLAGS.inv() or flags
}
