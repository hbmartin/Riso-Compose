package me.haroldmartin.riso

import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoSystemThemeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun systemThemeIsOptInAndUpdatesWhenAndroidChanges() {
        val night = mutableStateOf(false)
        lateinit var optedIn: RisoColors
        lateinit var default: RisoColors
        lateinit var scheme: ColorScheme
        composeRule.setContent {
            val configuration = Configuration(LocalConfiguration.current)
            val mode = if (night.value) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                RisoTheme(colors = RisoThemeDefaults.systemThemeColors()) {
                    optedIn = RisoTheme.colors
                    scheme = MaterialTheme.colorScheme
                }
                RisoTheme { default = RisoTheme.colors }
            }
        }
        composeRule.runOnIdle {
            assertEquals(RisoThemeDefaults.colors, optedIn)
            assertEquals(Color.Black, scheme.scrim)
            night.value = true
        }
        composeRule.runOnIdle {
            val dark = RisoThemeDefaults.darkColors
            assertEquals(dark, optedIn)
            assertEquals(RisoThemeDefaults.colors, default)
            assertEquals(dark.background, scheme.background)
            assertEquals(dark.surface, scheme.surface)
            assertEquals(dark.content, scheme.onSurface)
            assertEquals(Color.Black, scheme.scrim)
        }
    }

    @Test
    fun darkPresetReachesDialogContent() {
        var contentColor = Color.Unspecified
        val dark = RisoThemeDefaults.darkColors
        composeRule.setContent {
            RisoTheme(colors = dark) {
                RisoDialog(onDismissRequest = {}) {
                    contentColor = LocalContentColor.current
                }
            }
        }
        composeRule.runOnIdle { assertEquals(dark.content, contentColor) }
    }
}
