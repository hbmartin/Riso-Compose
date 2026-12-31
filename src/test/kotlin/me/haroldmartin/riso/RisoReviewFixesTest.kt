package me.haroldmartin.riso

import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// Distinct colors, so a test can tell which role a pixel or a Material color came from.
private val THEME_COLORS = RisoColors(
    background = Color(0xFFF0F0F0),
    surface = Color(0xFFFFFFFE),
    content = Color(0xFF102030),
    outline = Color(0xFF405060),
    disabled = Color(0xFF708090),
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoReviewFixesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dialogOpensWithoutTheWindowAnimationAndKeepsTheDim() {
        lateinit var window: Window
        composeRule.setContent {
            RisoTheme {
                RisoDialog(onDismissRequest = {}) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                }
            }
        }
        composeRule.runOnIdle {
            assertEquals(0, window.attributes.windowAnimations)
            assertTrue(window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0)
            assertTrue("dimAmount=${window.attributes.dimAmount}", window.attributes.dimAmount > 0f)
        }
    }

    @Test
    fun everyMaterialRoleUsesARisoColor() {
        lateinit var scheme: ColorScheme
        composeRule.setContent {
            RisoTheme(colors = THEME_COLORS) { scheme = MaterialTheme.colorScheme }
        }
        val allowed = with(THEME_COLORS) { setOf(background, surface, content, outline) }
        // Color is a value class, so each role's getter returns its packed Long.
        val roles = ColorScheme::class.java.methods.filter {
            it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == Long::class.java
        }
        assertTrue("found ${roles.size} roles", roles.size >= MATERIAL_ROLES)
        roles.forEach { role ->
            val color = Color((role.invoke(scheme) as Long).toULong())
            assertTrue("${role.name} is $color", color in allowed)
        }
        assertEquals(THEME_COLORS.content, scheme.primary)
        assertEquals(THEME_COLORS.surface, scheme.onPrimary)
        assertEquals(THEME_COLORS.surface, scheme.primaryFixed)
        assertEquals(THEME_COLORS.content, scheme.onPrimaryFixed)
        assertEquals(THEME_COLORS.surface, scheme.surfaceContainer)
        assertEquals(THEME_COLORS.content, scheme.onSurface)
        assertEquals(THEME_COLORS.outline, scheme.outlineVariant)
        assertNotEquals(scheme.primary, scheme.onPrimary)
        assertNotEquals(scheme.surfaceContainer, scheme.onSurface)
    }

    @Test
    fun selectedRadioDotUsesTheContentColor() {
        composeRule.setContent {
            RisoTheme(colors = THEME_COLORS) {
                RisoRadioButton(selected = true, onClick = {}, modifier = Modifier.testTag("radio"))
            }
        }
        val pixels = composeRule.onNodeWithTag("radio").pixels()
        assertEquals(THEME_COLORS.content, pixels[pixels.width / 2, pixels.height / 2])
    }

    @Test
    fun collapsedDisclosurePointsTowardTheEndInLtrAndRtl() {
        composeRule.setContent {
            RisoTheme {
                Row {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        RisoDisclosure(expanded = false, modifier = Modifier.testTag("ltr"), iconSize = 40.dp)
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        RisoDisclosure(expanded = false, modifier = Modifier.testTag("rtl"), iconSize = 40.dp)
                    }
                }
            }
        }
        // The triangle's base is its tallest column. In LTR the base is on the left; in RTL it mirrors to the right.
        val ltrColumns = composeRule.onNodeWithTag("ltr").pixels().darkPerColumn()
        assertTrue(ltrColumns.first { it > 0 } > ltrColumns.last { it > 0 })
        val rtlColumns = composeRule.onNodeWithTag("rtl").pixels().darkPerColumn()
        assertTrue(rtlColumns.last { it > 0 } > rtlColumns.first { it > 0 })
    }

    @Test
    fun rowLabelsStartTogetherInABoundedColumn() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(300.dp)) {
                    RisoCheckboxRow(checked = false, onCheckedChange = {}, modifier = Modifier.height(120.dp)) {
                        Text(text = "Short", modifier = Modifier.testTag("short"))
                    }
                    RisoCheckboxRow(checked = false, onCheckedChange = {}, modifier = Modifier.height(120.dp)) {
                        Text(
                            text = "A considerably longer checkbox label that has to wrap onto another line here",
                            modifier = Modifier.testTag("long"),
                        )
                    }
                }
            }
        }
        assertEquals(left("short"), left("long"), 0.5f)
        // Gap after mark keeps RisoThemeDefaults.spacing.small (8dp) rather than collapsing.
        val expectedMinLeft = with(composeRule.density) {
            (RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing) + RisoThemeDefaults.layout.checkboxSize + RisoThemeDefaults.spacing.small).toPx()
        }
        assertTrue("label left ${left("short")} < $expectedMinLeft", left("short") >= expectedMinLeft - 1f)
    }

    @Test
    fun shortLinkKeepsATouchTargetWide() {
        composeRule.setContent {
            RisoTheme {
                Box { RisoLink(text = "OK", onClick = {}, modifier = Modifier.testTag("link")) }
            }
        }
        val bounds = composeRule.onNodeWithTag("link").fetchSemanticsNode().boundsInRoot
        assertTrue("${bounds.width}px", bounds.width >= with(composeRule.density) { 48.dp.toPx() } - 0.5f)
    }

    @Test
    fun optionGroupScrollsToEveryOptionInABoundedHeight() {
        val options = (1..12).map { "Option $it" }
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(width = 200.dp, height = 120.dp)) {
                    RisoOptionGroup(
                        options = options,
                        selected = options.first(),
                        onSelectionChange = {},
                        optionLabel = { it },
                    )
                }
            }
        }
        options.forEach { option ->
            composeRule.onNode(isSelectable() and hasText(option)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun disabledGroupsDisableEveryOption() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoRadioGroup(options = listOf("A", "B"), selected = "A", onSelectionChange = {}, enabled = false) {
                        Text(it)
                    }
                    RisoOptionGroup(
                        options = listOf("C", "D"),
                        selected = "C",
                        onSelectionChange = {},
                        enabled = false,
                        optionLabel = { it },
                    )
                }
            }
        }
        listOf("A", "B", "C", "D").forEach { composeRule.onNode(isSelectable() and hasText(it)).assertIsNotEnabled() }
    }

    @Test
    fun disabledControlRowsAndOptionGroupDimTheirLabels() {
        var checkboxColor = Color.Unspecified
        var disclosureColor = Color.Unspecified
        var radioColor = Color.Unspecified
        composeRule.setContent {
            RisoTheme(colors = THEME_COLORS) {
                Column {
                    RisoCheckboxRow(checked = false, onCheckedChange = {}, enabled = false) {
                        checkboxColor = LocalContentColor.current
                        Text("Disabled checkbox")
                    }
                    RisoDisclosureRow(expanded = false, onExpandedChange = {}, enabled = false) {
                        disclosureColor = LocalContentColor.current
                        Text("Disabled disclosure")
                    }
                    RisoRadioGroup(options = listOf("A"), selected = "A", onSelectionChange = {}, enabled = false) {
                        radioColor = LocalContentColor.current
                        Text(it)
                    }
                    RisoOptionGroup(
                        options = listOf("C" to 1, "D" to 2),
                        selected = 1,
                        onSelectionChange = {},
                        enabled = false,
                        label = "Mode",
                        modifier = Modifier.testTag("disabledGroup"),
                    )
                }
            }
        }
        assertEquals(THEME_COLORS.disabled, checkboxColor)
        assertEquals(THEME_COLORS.disabled, disclosureColor)
        assertEquals(THEME_COLORS.disabled, radioColor)
        val groupLabelPixels = composeRule.onNode(hasText("Mode")).pixels()
        val hasDisabledPixel = (0 until groupLabelPixels.width).any { x ->
            (0 until groupLabelPixels.height).any { y -> groupLabelPixels[x, y] == THEME_COLORS.disabled }
        }
        assertTrue("disabled option group label should use disabled color", hasDisabledPixel)
    }

    @Test
    fun sizeTokensSetTheSizeOfEachMark() {
        val layout = RisoLayoutTokens(
            checkboxSize = 30.dp,
            radioButtonSize = 34.dp,
            switchWidth = 60.dp,
            switchHeight = 36.dp,
            switchThumbSize = 20.dp,
            glyphSize = 20.dp,
            disclosureSize = 12.dp,
            checkMarkSize = 14.dp,
        )
        composeRule.setContent {
            RisoTheme(colors = THEME_COLORS, layout = layout) {
                Column {
                    RisoCheckbox(checked = false, onCheckedChange = {}, modifier = Modifier.testTag("checkbox"))
                    RisoRadioButton(selected = false, onClick = {}, modifier = Modifier.testTag("radio"))
                    RisoSwitch(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("switch"))
                    RisoGlyph(glyph = RisoGlyphKind.Check, modifier = Modifier.testTag("glyph"))
                    RisoDisclosure(expanded = false, modifier = Modifier.testTag("disclosure"))
                    RisoCheckbox(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("checked"))
                }
            }
        }
        assertMarkSize("checkbox", width = 30.dp, height = 30.dp)
        assertMarkSize("radio", width = 34.dp, height = 34.dp)
        assertMarkSize("switch", width = 60.dp, height = 36.dp)
        assertColorSpan("switch", color = THEME_COLORS.content, width = 20.dp, height = 20.dp)
        composeRule.onNodeWithTag("glyph").assertSize(20.dp)
        composeRule.onNodeWithTag("disclosure").assertSize(12.dp)
        // Checked box inner check spans checkMarkSize (14dp) inside the 30dp outline.
        val checkedPixels = composeRule.onNodeWithTag("checked").pixels()
        val inset = with(composeRule.density) { 12.dp.roundToPx() }
        val innerCols = (inset until checkedPixels.width - inset).map { x ->
            (inset until checkedPixels.height - inset).count { y -> checkedPixels[x, y].isDark() }
        }
        val checkWidth = innerCols.indexOfLast { it > 0 } - innerCols.indexOfFirst { it > 0 } + 1
        assertEquals("checkMarkSize width", with(composeRule.density) { 14.dp.toPx() }, checkWidth.toFloat(), 2f)
    }

    private fun assertColorSpan(tag: String, color: Color, width: Dp, height: Dp) {
        val pixels = composeRule.onNodeWithTag(tag).pixels()
        val columns = (0 until pixels.width).map { x -> (0 until pixels.height).count { y -> pixels[x, y] == color } }
        val rows = (0 until pixels.height).map { y -> (0 until pixels.width).count { x -> pixels[x, y] == color } }
        with(composeRule.density) {
            // The filled thumb sits inside a 1dp outline, so its solid interior spans width - 2dp.
            val interior = (width - RisoThemeDefaults.borders.standard * 2).toPx()
            val interiorHeight = (height - RisoThemeDefaults.borders.standard * 2).toPx()
            assertEquals("$tag thumb width", interior, (columns.indexOfLast { it > 0 } - columns.indexOfFirst { it > 0 } + 1).toFloat(), 2f)
            assertEquals("$tag thumb height", interiorHeight, (rows.indexOfLast { it > 0 } - rows.indexOfFirst { it > 0 } + 1).toFloat(), 2f)
        }
    }

    @Test
    fun errorFieldShowsTheFallbackTextAndGlyphByDefault() {
        showErrorField(tokens = RisoFieldTokens())

        assertTrue(hasFallbackText())
        assertTrue(glyphPixels() > 0)
    }

    @Test
    fun themeCanTurnOffTheFallbackTextAndGlyph() {
        showErrorField(tokens = RisoFieldTokens(showErrorGlyph = false, showFallbackError = false))

        assertFalse(hasFallbackText())
        // Accessibility services still hear the error.
        composeRule.onNodeWithTag("field")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid input"))
        assertEquals(0, glyphPixels())
    }

    @Test
    fun aFieldOverridesTheThemeOnWhenThemeIsOff() {
        showErrorField(
            tokens = RisoFieldTokens(showErrorGlyph = false, showFallbackError = false),
            showErrorGlyph = true,
            showFallbackError = false,
        )

        assertFalse(hasFallbackText())
        assertTrue(glyphPixels() > 0)
    }

    @Test
    fun aFieldOverridesTheThemeOffWhenThemeIsOn() {
        showErrorField(
            tokens = RisoFieldTokens(showErrorGlyph = true, showFallbackError = true),
            showErrorGlyph = false,
            showFallbackError = true,
        )

        assertTrue(hasFallbackText())
        assertEquals(0, glyphPixels())
    }

    @Test
    fun blankSupportingTextStillShowsFallbackError() {
        composeRule.setContent {
            RisoTheme(colors = THEME_COLORS) {
                RisoTextField(
                    state = TextFieldState(),
                    modifier = Modifier.width(240.dp).testTag("field"),
                    isError = true,
                    supportingText = "   ",
                )
            }
        }
        assertTrue(hasFallbackText())
        composeRule.onNodeWithTag("field")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid input"))
    }

    @Test
    fun errorFieldKeepsItsTextInAnUnboundedRow() {
        var textWidth = 0
        composeRule.setContent {
            RisoTheme {
                textWidth = rememberTextMeasurer().measure(text = "Hello", style = RisoTheme.typography.body).size.width
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    RisoTextField(
                        state = TextFieldState("Hello"),
                        modifier = Modifier.testTag("field"),
                        isError = true,
                        showFallbackError = false,
                    )
                }
            }
        }
        val width = composeRule.onNodeWithTag("field").fetchSemanticsNode().boundsInRoot.width
        // The text, the box's padding on both sides, and the glyph with its gap.
        val chrome = with(composeRule.density) {
            (RisoThemeDefaults.spacing.small * 3 + RisoThemeDefaults.layout.glyphSize).toPx()
        }
        assertTrue("$width is narrower than its text", width >= textWidth + chrome - 1f)
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNode(hasSetTextAction(), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> assertTrue(getLayout(layouts)) }
        assertEquals(1, layouts.single().lineCount)
        assertFalse(layouts.single().didOverflowWidth)
    }

    @Test
    fun boundedTextFieldPropagatesWidthForEndAlignedText() {
        composeRule.setContent {
            RisoTheme(typography = RisoTypography(body = RisoThemeDefaults.typography.body.copy(textAlign = TextAlign.End))) {
                RisoTextField(
                    state = TextFieldState("42"),
                    modifier = Modifier.width(240.dp).testTag("field"),
                )
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNode(hasSetTextAction(), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> assertTrue(getLayout(layouts)) }
        val expectedInnerWidth = with(composeRule.density) { (240.dp - RisoThemeDefaults.spacing.small * 2).toPx() }
        assertEquals(expectedInnerWidth, layouts.single().size.width.toFloat(), 2f)
    }

    @Test
    fun errorGlyphHandlesNonSquareAndTinyBounds() {
        composeRule.setContent {
            RisoTheme {
                Row {
                    RisoGlyph(glyph = RisoGlyphKind.Error, modifier = Modifier.size(width = 8.dp, height = 24.dp))
                    RisoGlyph(glyph = RisoGlyphKind.Error, modifier = Modifier.size(2.dp), strokeWidth = 3.dp)
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun ellipsisGlyphDrawsThreeDotsIgnoresStrokeWidthAndHandlesNonSquareBounds() {
        val customColor = Color(0xFF102030)
        composeRule.setContent {
            RisoTheme {
                Row {
                    RisoGlyph(
                        glyph = RisoGlyphKind.Ellipsis,
                        modifier = Modifier.testTag("thin"),
                        color = customColor,
                        strokeWidth = 1.dp,
                    )
                    RisoGlyph(
                        glyph = RisoGlyphKind.Ellipsis,
                        modifier = Modifier.testTag("thick"),
                        color = customColor,
                        strokeWidth = 10.dp,
                    )
                    RisoGlyph(glyph = RisoGlyphKind.Ellipsis, modifier = Modifier.size(width = 8.dp, height = 24.dp))
                    RisoGlyph(glyph = RisoGlyphKind.Ellipsis, modifier = Modifier.size(2.dp))
                }
            }
        }

        val thin = composeRule.onNodeWithTag("thin").pixels()
        val thick = composeRule.onNodeWithTag("thick").pixels()
        assertTrue("filled ellipsis should ignore strokeWidth", thin.buffer.contentEquals(thick.buffer))
        val midY = thin.height / 2
        // Count distinct contiguous horizontal runs of colored pixels along the vertical centerline.
        var runs = 0
        var inRun = false
        for (x in 0 until thin.width) {
            val isColored = thin[x, midY] == customColor
            if (isColored && !inRun) runs++
            inRun = isColored
        }
        assertEquals("expected 3 ellipsis dots", 3, runs)
    }

    @Test
    fun disclosureRowInheritsInvertedSurfaceContentColor() {
        composeRule.setContent {
            RisoTheme {
                RisoSurface(backgroundColor = Color.Black, contentColor = Color.White, borderWidth = Dp.Unspecified) {
                    RisoDisclosureRow(
                        expanded = false,
                        onExpandedChange = {},
                        modifier = Modifier.width(200.dp).testTag("disclosure"),
                    ) { Text("Advanced") }
                }
            }
        }

        val pixels = composeRule.onNodeWithTag("disclosure").pixels()
        val depth = with(composeRule.density) { RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing).toPx() }.toInt()
        val markSize = with(composeRule.density) { RisoThemeDefaults.layout.disclosureSize.toPx() }.toInt()
        val whitePixels = (depth until depth + markSize).sumOf { x ->
            (0 until pixels.height).count { y -> pixels[x, y] == Color.White }
        }
        assertTrue("expected white disclosure triangle on inverted black surface", whitePixels > 0)
    }

    private fun showErrorField(
        tokens: RisoFieldTokens,
        showErrorGlyph: Boolean? = null,
        showFallbackError: Boolean? = null,
    ) {
        composeRule.setContent {
            RisoTheme(colors = THEME_COLORS, fields = tokens) {
                RisoTextField(
                    state = TextFieldState(),
                    modifier = Modifier.width(240.dp).testTag("field"),
                    isError = true,
                    showErrorGlyph = showErrorGlyph,
                    showFallbackError = showFallbackError,
                )
            }
        }
    }

    // The error text is announced as the field's error rather than on its own, so look for the line it adds below the
    // input box.
    private fun hasFallbackText(): Boolean {
        val height = composeRule.onNodeWithTag("field").fetchSemanticsNode().boundsInRoot.height
        return height > with(composeRule.density) { RisoThemeDefaults.layout.minimumTouchTarget.toPx() } + 1f
    }

    // Content-colored pixels in the trailing end region of the input box, inside its border.
    private fun glyphPixels(): Int {
        val pixels = composeRule.onNodeWithTag("field").pixels()
        val inset = with(composeRule.density) { 4.dp.roundToPx() }
        val boxHeight = with(composeRule.density) { RisoThemeDefaults.layout.minimumTouchTarget.roundToPx() }
        val trailingStart = (pixels.width - with(composeRule.density) {
            (RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small * 2).roundToPx()
        }).coerceAtLeast(inset)
        return (trailingStart until pixels.width - inset).sumOf { x ->
            (inset until boxHeight - inset).count { y -> pixels[x, y].isDark() }
        }
    }

    private fun assertMarkSize(tag: String, width: Dp, height: Dp) {
        val pixels = composeRule.onNodeWithTag(tag).pixels()
        val columns = pixels.darkPerColumn()
        val rows = (0 until pixels.height).map { y -> (0 until pixels.width).count { x -> pixels[x, y].isDark() } }
        with(composeRule.density) {
            assertEquals("$tag width", width.toPx(), (columns.indexOfLast { it > 0 } - columns.indexOfFirst { it > 0 } + 1).toFloat(), 1.5f)
            assertEquals("$tag height", height.toPx(), (rows.indexOfLast { it > 0 } - rows.indexOfFirst { it > 0 } + 1).toFloat(), 1.5f)
        }
    }

    private fun SemanticsNodeInteraction.assertSize(size: Dp) {
        val bounds = fetchSemanticsNode().boundsInRoot
        with(composeRule.density) {
            assertEquals(size.toPx(), bounds.width, 0.5f)
            assertEquals(size.toPx(), bounds.height, 0.5f)
        }
    }

    private fun left(tag: String): Float =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left

    private fun PixelMap.darkPerColumn(): List<Int> = (0 until width).map { x -> (0 until height).count { y -> this[x, y].isDark() } }

    private fun Color.isDark(): Boolean = alpha > 0.5f && red + green + blue < DARK_SUM

    private fun SemanticsNodeInteraction.pixels(): PixelMap = captureToImage().toPixelMap()
}

// Material 3 1.5.0 has 48 color roles.
private const val MATERIAL_ROLES = 48

// Below the outline's channels, which sum to about 0.94, so marks drawn in outline or content count as dark.
private const val DARK_SUM = 1.5f
