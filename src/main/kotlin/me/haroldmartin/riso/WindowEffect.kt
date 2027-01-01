package me.haroldmartin.riso

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat

/**
 * Applies the enclosing window's background and contrasting system bar icons. Call once per window in
 * a shared theme wrapper. Leaving restores the previous appearance. [RisoTheme] alone has no window effects.
 *
 * @param colors The palette whose background to apply.
 */
@Composable
public fun RisoWindowColors(colors: RisoColors = RisoTheme.colors) {
    val background = colors.background
    WindowEffect(key = background) { window, view ->
        val controller = WindowCompat.getInsetsController(window, view)
        val previous = window.decorView.background
        val isLightStatus = controller.isAppearanceLightStatusBars
        val isLightNavigation = controller.isAppearanceLightNavigationBars
        val hasLegacyBarFlags = Build.VERSION.SDK_INT < Build.VERSION_CODES.R
        val barFlags = if (hasLegacyBarFlags) window.attributes.flags and BAR_FLAGS else 0
        val hasDarkIcons = checkColorFor(background) == Color.Black
        val drawable = background.toArgb().toDrawable()
        window.setBackgroundDrawable(drawable)
        // Compose reapplies the dialog's window shape (normally transparent) on parameter updates.
        // Restore the requested background before drawing, only if Compose replaced it.
        val observer = view.viewTreeObserver
        val dialogBackground = object : ViewTreeObserver.OnPreDrawListener {
            // Android can wrap the drawable for insets. Compare the installed background.
            @Suppress("AvoidVarsExceptWithDelegate")
            private var installed = window.decorView.background

            override fun onPreDraw(): Boolean {
                if (window.decorView.background !== installed) {
                    window.setBackgroundDrawable(drawable)
                    installed = window.decorView.background
                }
                return true
            }
        }
        if (view.parent is DialogWindowProvider) observer.addOnPreDrawListener(dialogBackground)
        controller.isAppearanceLightStatusBars = hasDarkIcons
        controller.isAppearanceLightNavigationBars = hasDarkIcons
        val restore = {
            if (observer.isAlive) observer.removeOnPreDrawListener(dialogBackground)
            window.setBackgroundDrawable(previous)
            controller.isAppearanceLightStatusBars = isLightStatus
            controller.isAppearanceLightNavigationBars = isLightNavigation
            // Before Android 11, asking for dark icons also stops a bar being translucent and has the window draw
            // behind it. Taking the icons back leaves that as it is, so put back what the window had.
            if (hasLegacyBarFlags) window.setFlags(barFlags, BAR_FLAGS)
        }
        restore
    }
}

// The translucent flags are deprecated, and still what a window on Android 10 or older may have.
@Suppress("DEPRECATION")
private const val BAR_FLAGS = WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
    WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION or
    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS

private tailrec fun Context.activityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.activityWindow()
    else -> null
}

// Capture the actual window at attach time. By disposal the parent may already be gone.
@Composable
internal fun WindowEffect(key: Any, install: (Window, View) -> () -> Unit) {
    val view = LocalView.current
    val current = rememberUpdatedState(install)
    DisposableEffect(key1 = view, key2 = key) {
        val listener = object : View.OnAttachStateChangeListener {
            @Suppress("AvoidVarsExceptWithDelegate")
            private var restore: (() -> Unit)? = null

            override fun onViewAttachedToWindow(attachedView: View) {
                if (restore != null) return
                val window = (view.parent as? DialogWindowProvider)?.window
                    ?: view.context.activityWindow()?.takeIf { it.decorView === view.rootView }
                restore = window?.let { current.value(it, view) }
            }

            override fun onViewDetachedFromWindow(detachedView: View) {
                restore?.invoke()
                restore = null
            }
        }
        view.addOnAttachStateChangeListener(listener)
        if (view.isAttachedToWindow) listener.onViewAttachedToWindow(view)
        onDispose {
            view.removeOnAttachStateChangeListener(listener)
            listener.onViewDetachedFromWindow(view)
        }
    }
}
