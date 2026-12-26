package me.haroldmartin.riso

import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.Window

// Hands a window a key the way Android's input stage does. From Android 9, that first offers it to the view that took
// the key's press while it was unhandled. The rest starts at the window's callback, its activity or dialog, which offers
// a key to the focused element and then, still unhandled, to the listeners.
internal fun Window.sendKey(event: KeyEvent): Boolean = hasTakenThePress(event) || callback.dispatchKeyEvent(event)

private fun Window.hasTakenThePress(event: KeyEvent): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    val root = checkNotNull(View::class.java.getMethod("getViewRootImpl").invoke(decorView))
    val manager = root.javaClass.getDeclaredField("mUnhandledKeyManager").apply { isAccessible = true }.get(root)
    manager.javaClass.getDeclaredMethod("preDispatch", KeyEvent::class.java).apply { isAccessible = true }
        .invoke(manager, event)
    val offer = manager.javaClass.getDeclaredMethod("preViewDispatch", KeyEvent::class.java)
    return offer.apply { isAccessible = true }.invoke(manager, event) as Boolean
}
