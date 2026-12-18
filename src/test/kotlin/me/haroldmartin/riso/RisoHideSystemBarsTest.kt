package me.haroldmartin.riso

import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoHideSystemBarsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hidesInsideDialogAndDisposesCleanly() {
        val isShown = mutableStateOf(true)
        composeRule.setContent {
            RisoTheme {
                if (isShown.value) {
                    Dialog(onDismissRequest = {}) {
                        RisoHideSystemBars()
                        Text("Preview")
                    }
                }
            }
        }

        composeRule.onNodeWithText("Preview").assertIsDisplayed()
        composeRule.runOnIdle { isShown.value = false }
        composeRule.onNodeWithText("Preview").assertDoesNotExist()
    }

    @Test
    fun outsideDialogDoesNothing() {
        composeRule.setContent {
            RisoTheme {
                RisoHideSystemBars()
                Text("Screen")
            }
        }

        composeRule.onNodeWithText("Screen").assertIsDisplayed()
    }

    @Test
    fun leavingAnOpenDialogRestoresTheWindow() {
        val hides = mutableStateOf(true)
        val window = showDialog { if (hides.value) RisoHideSystemBars() }

        composeRule.runOnIdle {
            assertBarsHidden(window)
            hides.value = false
        }

        composeRule.runOnIdle { assertBarsRestored(window) }
    }

    @Test
    fun barsStayHiddenUntilTheLastCallLeaves() {
        val firstHides = mutableStateOf(true)
        val secondHides = mutableStateOf(true)
        val window = showDialog {
            if (firstHides.value) RisoHideSystemBars()
            if (secondHides.value) RisoHideSystemBars()
        }

        composeRule.runOnIdle { firstHides.value = false }
        composeRule.runOnIdle {
            assertBarsHidden(window)
            secondHides.value = false
        }

        composeRule.runOnIdle { assertBarsRestored(window) }
    }

    private fun showDialog(content: @Composable () -> Unit): Window {
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                Dialog(onDismissRequest = {}) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                    content()
                    Text("Preview")
                }
            }
        }
        composeRule.onNodeWithText("Preview").assertIsDisplayed()
        return composeRule.runOnIdle { window }
    }

    private fun assertBarsHidden(window: Window) {
        val controller = checkNotNull(window.insetsController)
        assertEquals(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE, controller.systemBarsBehavior)
        assertFalse(controller.requestsVisible(WindowInsets.Type.statusBars()))
        assertFalse(controller.requestsVisible(WindowInsets.Type.navigationBars()))
    }

    private fun assertBarsRestored(window: Window) {
        val controller = checkNotNull(window.insetsController)
        assertEquals(WindowInsetsController.BEHAVIOR_DEFAULT, controller.systemBarsBehavior)
        assertTrue(controller.requestsVisible(WindowInsets.Type.statusBars()))
        assertTrue(controller.requestsVisible(WindowInsets.Type.navigationBars()))
    }

    // getRequestedVisibleTypes() is hidden from the SDK, but Robolectric runs the real framework controller.
    private fun WindowInsetsController.requestsVisible(type: Int): Boolean {
        val requested = javaClass.getMethod("getRequestedVisibleTypes").invoke(this) as Int
        return requested and type != 0
    }
}
