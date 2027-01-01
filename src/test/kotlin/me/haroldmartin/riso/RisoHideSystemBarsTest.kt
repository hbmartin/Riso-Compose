package me.haroldmartin.riso

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class RisoHideSystemBarsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
    fun activityWindowRespondsToThePaletteAndRestoresBarsAfterDisposal() {
        val visible = mutableStateOf(true)
        val ink = mutableStateOf(false)
        val window = composeRule.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val previous = bars.isAppearanceLightStatusBars
        val previousNavigation = bars.isAppearanceLightNavigationBars
        composeRule.runOnUiThread { window.setBackgroundDrawable(ColorDrawable(Color.Magenta.toArgb())) }
        val background = window.decorView.background
        composeRule.setContent {
            RisoTheme(colors = if (ink.value) RisoThemeDefaults.darkColors else RisoThemeDefaults.colors) {
                if (visible.value) {
                    RisoHideSystemBars()
                    RisoWindowColors()
                }
                Text("Screen")
            }
        }
        composeRule.runOnIdle {
            assertBarsHidden(window)
            assertTrue(bars.isAppearanceLightStatusBars)
            assertTrue(bars.isAppearanceLightNavigationBars)
            ink.value = true
        }
        composeRule.runOnIdle {
            assertFalse(bars.isAppearanceLightStatusBars)
            assertFalse(bars.isAppearanceLightNavigationBars)
            visible.value = false
        }
        composeRule.runOnIdle {
            assertEquals(previous, bars.isAppearanceLightStatusBars)
            assertEquals(previousNavigation, bars.isAppearanceLightNavigationBars)
            assertSame(background, window.decorView.background)
            assertBarsRestored(window)
        }
    }

    // Before Android 11, asking for dark icons also stops a bar being translucent, and taking them back doesn't undo it.
    @Test
    @Config(sdk = [29])
    @Suppress("DEPRECATION")
    fun windowColorsPutBackTheBarFlagsOfAnOlderAndroid() {
        val visible = mutableStateOf(true)
        val window = composeRule.activity.window
        val translucent = WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
        val mask = translucent or WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
        composeRule.runOnUiThread { window.setFlags(translucent, mask) }
        composeRule.setContent {
            RisoTheme {
                if (visible.value) RisoWindowColors()
                Text("Screen")
            }
        }
        composeRule.runOnIdle {
            assertEquals(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS, window.attributes.flags and mask)
            visible.value = false
        }
        composeRule.runOnIdle { assertEquals(translucent, window.attributes.flags and mask) }
    }

    @Test
    @Config(sdk = [30])
    @Suppress("DEPRECATION")
    fun windowColorsPreserveHostBarFlagChangesOnAndroid11() {
        val visible = mutableStateOf(true)
        val window = composeRule.activity.window
        val flag = WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
        composeRule.runOnUiThread { window.clearFlags(flag) }
        composeRule.setContent {
            RisoTheme {
                if (visible.value) RisoWindowColors()
                Text("Screen")
            }
        }
        composeRule.runOnIdle {
            window.addFlags(flag)
            assertEquals(flag, window.attributes.flags and flag)
            visible.value = false
        }
        composeRule.runOnIdle { assertEquals(flag, window.attributes.flags and flag) }
    }

    @Test
    fun aDialogOwnsItsOwnPaletteAndVisibilityWithoutChangingTheActivity() {
        val activity = composeRule.activity.window
        val previous = activity.decorView.background
        val custom = Color(0xFF242424)
        val show = mutableStateOf(false)
        val applyColors = mutableStateOf(false)
        lateinit var modal: Window
        composeRule.setContent {
            RisoTheme {
                RisoHideSystemBars()
                if (applyColors.value) RisoWindowColors()
                if (show.value) {
                    Dialog(onDismissRequest = {}) {
                        modal = (LocalView.current.parent as DialogWindowProvider).window
                        RisoTheme(colors = RisoColors(background = custom)) {
                            RisoWindowColors()
                            Text("Dialog")
                        }
                    }
                }
            }
        }
        composeRule.runOnIdle {
            assertTrue(previous === activity.decorView.background)
            show.value = true
            applyColors.value = true
        }
        composeRule.runOnIdle {
            assertBarsHidden(activity)
            assertBarsRestored(modal)
            assertEquals(custom.toArgb(), (modal.decorView.background as ColorDrawable).color)
            assertEquals(Color.White.toArgb(), (activity.decorView.background as ColorDrawable).color)
            show.value = false
        }
        composeRule.runOnIdle {
            assertBarsHidden(activity)
            assertEquals(Color.White.toArgb(), (activity.decorView.background as ColorDrawable).color)
        }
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

    @Test
    fun restoresTheBehaviorTheWindowAlreadyHad() {
        val hides = mutableStateOf(false)
        val window = showDialog { if (hides.value) RisoHideSystemBars() }
        val controller = checkNotNull(window.insetsController)

        composeRule.runOnIdle {
            controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hides.value = true
        }
        composeRule.runOnIdle {
            assertBarsHidden(window)
            hides.value = false
        }

        composeRule.runOnIdle {
            assertEquals(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE, controller.systemBarsBehavior)
        }
    }

    @Test
    fun touchesOnlyTheStatusAndNavigationBars() {
        val hides = mutableStateOf(false)
        val window = showDialog { if (hides.value) RisoHideSystemBars() }
        val controller = checkNotNull(window.insetsController)
        val captionBarBefore = composeRule.runOnIdle { controller.requestsVisible(WindowInsets.Type.captionBar()) }

        composeRule.runOnIdle { hides.value = true }
        composeRule.runOnIdle {
            assertEquals(captionBarBefore, controller.requestsVisible(WindowInsets.Type.captionBar()))
            hides.value = false
        }

        composeRule.runOnIdle {
            assertEquals(captionBarBefore, controller.requestsVisible(WindowInsets.Type.captionBar()))
        }
    }

    @Test
    fun leavesABarTheWindowAlreadyHidHidden() {
        val hides = mutableStateOf(false)
        val window = showDialog { if (hides.value) RisoHideSystemBars() }
        val controller = checkNotNull(window.insetsController)

        composeRule.runOnIdle {
            controller.hide(WindowInsets.Type.navigationBars())
            hides.value = true
        }
        composeRule.runOnIdle { hides.value = false }

        composeRule.runOnIdle {
            assertTrue(controller.requestsVisible(WindowInsets.Type.statusBars()))
            assertFalse(controller.requestsVisible(WindowInsets.Type.navigationBars()))
        }
    }

    // Before API 30 the bars are system UI visibility flags, which the compat controller's behavior getter can't read.
    @Suppress("DEPRECATION")
    @Test
    @Config(sdk = [Build.VERSION_CODES.Q])
    fun restoresImmersiveFlagsTheWindowAlreadyHadBeforeApi30() {
        val hides = mutableStateOf(false)
        val window = showDialog { if (hides.value) RisoHideSystemBars() }
        val decorView = window.decorView
        val preconfigured = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE

        composeRule.runOnIdle {
            decorView.systemUiVisibility = preconfigured
            hides.value = true
        }
        composeRule.runOnIdle {
            val hidden = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            assertEquals(hidden, decorView.systemUiVisibility and hidden)
            assertEquals(0, decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_IMMERSIVE)
            hides.value = false
        }

        composeRule.runOnIdle { assertEquals(preconfigured, decorView.systemUiVisibility) }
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
