package me.haroldmartin.riso

import android.os.Build
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val ITEMS = List(20) { index -> "Row $index" }

// Sends keys to the window, as a device does, with nothing in it focused: after a tap, Compose has no focused element
// to give a hardware button's key to.
@RunWith(AndroidJUnit4::class)
class RisoPageKeysTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val state = RisoPagedListState()
    private var taps = 0
    private var isEnabled by mutableStateOf(true)

    @Test
    fun pageAndVolumeKeysTurnPagesWithoutFocus() {
        showList()

        composeRule.onNodeWithText("Row 1").performClick()
        composeRule.runOnIdle { assertEquals(1, taps) }
        composeRule.onNode(isFocused()).assertDoesNotExist()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFirstItem(8)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_PAGE_UP))
        assertFirstItem(0)
    }

    // Before Android 9 the window doesn't offer unhandled keys to its views. AndroidX does it from ComponentActivity.
    @Test
    @Config(sdk = [26])
    fun keysTurnPagesWithoutFocusOnTheOldestAndroid() {
        showList()

        assertTrue(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(4)
        assertTrue(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFirstItem(0)
    }

    @Test
    fun aKeyThatCannotTurnThePagePassesOn() {
        showList()

        assertFalse(press(KeyEvent.KEYCODE_VOLUME_UP))
        assertFalse(press(KeyEvent.KEYCODE_A))
        assertFalse(press(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON))
        assertFirstItem(0)

        isEnabled = false
        composeRule.waitForIdle()
        assertFalse(press(KeyEvent.KEYCODE_PAGE_DOWN))
        assertFirstItem(0)
    }

    @Test
    fun queuedKeysEachTurnAPage() {
        showList()

        composeRule.runOnUiThread {
            repeat(3) { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_PAGE_DOWN) }
            send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_PAGE_DOWN)
        }

        assertFirstItem(12)
    }

    private fun showList() {
        composeRule.setContent {
            RisoTheme {
                RisoPageKeys(pager = state, enabled = isEnabled)
                Column(modifier = Modifier.height(200.dp)) {
                    RisoPagedColumn(items = ITEMS, itemKey = { it }, state = state, pageButtons = false) { item ->
                        Text(
                            text = item,
                            modifier = Modifier.fillMaxWidth().height(50.dp).risoClickable(onClick = { taps++ }),
                        )
                    }
                }
            }
        }
        assertFirstItem(0)
    }

    private fun assertFirstItem(index: Int) {
        composeRule.runOnIdle { assertEquals(index, state.position?.firstIndex) }
        composeRule.onNodeWithText("Row $index").assertExists()
    }

    private fun press(keyCode: Int, metaState: Int = 0): Boolean = composeRule.runOnUiThread {
        val isHandled = send(KeyEvent.ACTION_DOWN, keyCode, metaState)
        assertEquals("the release goes where the press went", isHandled, send(KeyEvent.ACTION_UP, keyCode, metaState))
        isHandled
    }

    // Hands the window a key the way Android's input stage does. From Android 9, that first offers it to the view that
    // took the key's press while it was unhandled. The rest starts at the activity, which offers a key to the focused
    // element and then, still unhandled, to the listeners.
    private fun send(action: Int, keyCode: Int, metaState: Int = 0): Boolean {
        val event = KeyEvent(0L, 0L, action, keyCode, 0, metaState)
        return hasTakenThePress(event) || composeRule.activity.dispatchKeyEvent(event)
    }

    private fun hasTakenThePress(event: KeyEvent): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val root = checkNotNull(View::class.java.getMethod("getViewRootImpl").invoke(composeRule.activity.window.decorView))
        val manager = root.javaClass.getDeclaredField("mUnhandledKeyManager").apply { isAccessible = true }.get(root)
        val offer = manager.javaClass.getDeclaredMethod("preViewDispatch", KeyEvent::class.java)
        return offer.apply { isAccessible = true }.invoke(manager, event) as Boolean
    }
}
