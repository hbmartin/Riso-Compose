package me.haroldmartin.riso

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hides the status and navigation bars of the enclosing dialog's window while this is in the composition, and shows
 * them again when it leaves. A swipe from the screen edge reveals the bars briefly.
 *
 * Call it inside a `Dialog`'s content. Outside a dialog window it does nothing.
 */
@Composable
@Suppress("AvoidVarsExceptWithDelegate")
public fun RisoHideSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        var controller: WindowInsetsControllerCompat? = null

        fun hideSystemBars(attachedView: View) {
            val window = (attachedView.parent as? DialogWindowProvider)?.window ?: return
            controller = WindowCompat.getInsetsController(window, attachedView).also { insetsController ->
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(attachedView: View) {
                hideSystemBars(attachedView)
            }

            override fun onViewDetachedFromWindow(detachedView: View) = Unit
        }

        view.addOnAttachStateChangeListener(listener)
        if (view.isAttachedToWindow) {
            hideSystemBars(view)
        }

        onDispose {
            view.removeOnAttachStateChangeListener(listener)
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
