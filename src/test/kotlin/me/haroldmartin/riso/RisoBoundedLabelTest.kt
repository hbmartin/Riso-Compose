package me.haroldmartin.riso

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxxhdpi")
class RisoBoundedLabelTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun linkFitsInAShortToolbar() = checkLabel(height = 52.dp)

    @Test
    fun linkFitsInAStandardToolbar() = checkLabel(height = 56.dp)

    @Test
    fun linkFitsJustBelowTwoLines() = checkLabel(height = 60.dp)

    @Test
    fun checkboxLabelFitsAtMinimumHeight() = checkLabel(height = 48.dp, isCheckbox = true)

    private fun checkLabel(height: Dp, isCheckbox: Boolean = false) {
        val label = "Open settings"
        rule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f),
            ) {
                RisoTheme {
                    val style = RisoTheme.typography.body
                    val natural = rememberTextMeasurer().measure(text = label, style = style)
                    // Room for the unwrapped label but less than the two 3dp bands.
                    val width = with(LocalDensity.current) { natural.size.width.toDp() + 2.dp }
                    if (isCheckbox) {
                        val total = width + RisoTheme.spacing.large + RisoTheme.spacing.small
                        RisoCheckboxRow(false, {}, Modifier.width(total).height(height)) {
                            Text(text = label, style = style)
                        }
                    } else {
                        // The toolbar sets a maximum. The link itself has a range of possible heights.
                        Row(Modifier.height(height)) {
                            RisoLink(text = label, onClick = {}, modifier = Modifier.width(width))
                        }
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("missing label layout", getLayout(layouts))
            }
        assertFalse("last line clipped", layouts.single().didOverflowHeight)
        assertEquals("unnecessary line break", 1, layouts.single().lineCount)
    }
}
