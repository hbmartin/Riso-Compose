package me.haroldmartin.riso

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoSystemThemeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun everyTextStyleReachesTheMaterialTheme() {
        lateinit var typography: Typography
        composeRule.setContent {
            RisoTheme { typography = MaterialTheme.typography }
        }
        composeRule.runOnIdle {
            val riso = RisoThemeDefaults.typography
            assertEquals(riso.heading, typography.headlineMedium)
            assertEquals(riso.title, typography.titleLarge)
            assertEquals(riso.subheading, typography.titleMedium)
            assertEquals(riso.body, typography.bodyLarge)
            assertEquals(riso.label, typography.labelLarge)
            assertEquals(riso.supporting, typography.bodySmall)
        }
    }

    // A theme inside another changes what it names and nothing else.
    @Test
    fun aNestedThemeKeepsWhatItDoesNotName() {
        val outer = listOf(
            RisoThemeDefaults.darkColors,
            RisoTypography(body = RisoThemeDefaults.typography.body.copy(fontSize = 31.sp)),
            RisoSpacing(medium = 40.dp),
            RisoBorders(standard = 3.dp, strong = 5.dp),
            RisoShapes(control = RoundedCornerShape(9.dp)),
            RisoLayoutTokens(minimumTouchTarget = 56.dp),
            RisoFieldTokens(showErrorGlyph = false),
        )
        lateinit var nested: List<Any>
        lateinit var reset: RisoColors
        composeRule.setContent {
            RisoTheme(
                colors = outer[0] as RisoColors,
                typography = outer[1] as RisoTypography,
                spacing = outer[2] as RisoSpacing,
                borders = outer[3] as RisoBorders,
                shapes = outer[4] as RisoShapes,
                layout = outer[5] as RisoLayoutTokens,
                fields = outer[6] as RisoFieldTokens,
            ) {
                RisoTheme(paging = RisoTheme.paging.copy(keys = false)) {
                    nested = listOf(
                        RisoTheme.colors,
                        RisoTheme.typography,
                        RisoTheme.spacing,
                        RisoTheme.borders,
                        RisoTheme.shapes,
                        RisoTheme.layout,
                        RisoTheme.fields,
                        RisoTheme.paging,
                    )
                    RisoTheme(colors = RisoThemeDefaults.colors) { reset = RisoTheme.colors }
                }
            }
        }
        composeRule.runOnIdle {
            assertEquals(outer + RisoPaging(keys = false), nested)
            assertEquals(RisoThemeDefaults.colors, reset)
        }
    }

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
            val palette = setOf(dark.background, dark.surface, dark.content, dark.outline)
            allRolesOf(scheme).forEach { color ->
                assertTrue("material role $color not in dark palette $palette", color in palette)
            }
            night.value = false
        }
        composeRule.runOnIdle {
            assertEquals(RisoThemeDefaults.colors, optedIn)
            assertEquals(Color.Black, scheme.scrim)
        }
    }

    @Test
    fun darkPresetReachesDialogContentAndSurfaces() {
        var contentColor = Color.Unspecified
        var dialogColors: RisoColors? = null
        var dialogSurface = Color.Unspecified
        val dark = RisoThemeDefaults.darkColors
        composeRule.setContent {
            RisoTheme(colors = dark) {
                RisoDialog(onDismissRequest = {}, modifier = Modifier.testTag("dialog")) {
                    contentColor = LocalContentColor.current
                    dialogColors = RisoTheme.colors
                    dialogSurface = MaterialTheme.colorScheme.surface
                    Column(Modifier.fillMaxSize()) {}
                }
            }
        }
        composeRule.runOnIdle {
            assertEquals(dark.content, contentColor)
            assertEquals(dark, dialogColors)
            assertEquals(dark.surface, dialogSurface)
        }
        val pixels = composeRule.onNodeWithTag("dialog").captureToImage().toPixelMap()
        assertEquals(dark.outline, pixels[pixels.width / 2, 0])
        assertEquals(dark.surface, pixels[pixels.width / 2, pixels.height / 2])
    }

    @Test
    fun scrimColorHandlesCustomTransparentAndUnspecifiedColors() {
        val customDark = RisoColors(background = Color(0xFF102030), content = Color(0xFFF0F0F0))
        val equalLuminance = RisoColors(background = Color(0xFF808080), content = Color(0xFF808080))
        val transparentBg = RisoColors(background = Color.Transparent, content = Color(0xFF111111))
        val translucentBg = RisoColors(background = Color.Black.copy(alpha = 0.2f), content = Color.White)
        val unspecifiedBg = RisoColors(background = Color.Unspecified, content = Color(0xFF222222))
        val unspecifiedContent = RisoColors(background = Color(0xFF222222), content = Color.Unspecified)
        val bothUnspecified = RisoColors(background = Color.Unspecified, content = Color.Unspecified)
        val cieLabDark = RisoColors(
            background = Color(0xFF102030).convert(ColorSpaces.CieLab),
            content = Color.White.convert(ColorSpaces.CieLab),
        )
        val current = mutableStateOf(customDark)
        var scrim = Color.Unspecified
        composeRule.setContent {
            RisoTheme(colors = current.value) {
                scrim = MaterialTheme.colorScheme.scrim
            }
        }

        val cases = listOf(
            customDark to customDark.background,
            equalLuminance to equalLuminance.content,
            transparentBg to transparentBg.content,
            translucentBg to Color.Black,
            unspecifiedBg to unspecifiedBg.content,
            unspecifiedContent to unspecifiedContent.background,
            bothUnspecified to Color.Unspecified,
            cieLabDark to cieLabDark.background,
        )
        cases.forEach { (themeColors, expected) ->
            composeRule.runOnIdle { current.value = themeColors }
            composeRule.runOnIdle { assertEquals(expected, scrim) }
        }
    }

    @Test
    fun textFieldAndSwitchFillWithDarkSurface() {
        val dark = RisoThemeDefaults.darkColors
        composeRule.setContent {
            RisoTheme(colors = dark) {
                Column {
                    RisoTextField(
                        state = rememberTextFieldState(),
                        modifier = Modifier.width(200.dp).testTag("field"),
                    )
                    RisoSwitch(
                        checked = false,
                        onCheckedChange = {},
                        modifier = Modifier.testTag("switch"),
                    )
                }
            }
        }

        val fieldPixels = composeRule.onNodeWithTag("field").captureToImage().toPixelMap()
        assertEquals(dark.surface, fieldPixels[fieldPixels.width / 2, fieldPixels.height / 2])

        val switchPixels = composeRule.onNodeWithTag("switch").captureToImage().toPixelMap()
        assertEquals(dark.surface, switchPixels[switchPixels.width / 2, switchPixels.height / 2])
    }

    private fun allRolesOf(scheme: ColorScheme): List<Color> = listOf(
        scheme.primary,
        scheme.onPrimary,
        scheme.primaryContainer,
        scheme.onPrimaryContainer,
        scheme.inversePrimary,
        scheme.secondary,
        scheme.onSecondary,
        scheme.secondaryContainer,
        scheme.onSecondaryContainer,
        scheme.tertiary,
        scheme.onTertiary,
        scheme.tertiaryContainer,
        scheme.onTertiaryContainer,
        scheme.background,
        scheme.onBackground,
        scheme.surface,
        scheme.onSurface,
        scheme.surfaceVariant,
        scheme.onSurfaceVariant,
        scheme.surfaceTint,
        scheme.inverseSurface,
        scheme.inverseOnSurface,
        scheme.error,
        scheme.onError,
        scheme.errorContainer,
        scheme.onErrorContainer,
        scheme.outline,
        scheme.outlineVariant,
        scheme.scrim,
        scheme.surfaceBright,
        scheme.surfaceContainer,
        scheme.surfaceContainerHigh,
        scheme.surfaceContainerHighest,
        scheme.surfaceContainerLow,
        scheme.surfaceContainerLowest,
        scheme.surfaceDim,
        scheme.primaryFixed,
        scheme.primaryFixedDim,
        scheme.onPrimaryFixed,
        scheme.onPrimaryFixedVariant,
        scheme.secondaryFixed,
        scheme.secondaryFixedDim,
        scheme.onSecondaryFixed,
        scheme.onSecondaryFixedVariant,
        scheme.tertiaryFixed,
        scheme.tertiaryFixedDim,
        scheme.onTertiaryFixed,
        scheme.onTertiaryFixedVariant,
    )
}
