package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isNotFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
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

private const val LONG_TEXT = "Count every printed page, the covers and both of the blank pages at the end included"

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cardHandlesTouchAndKeysAndRetainsFocusWhenContentChanges() {
        lateinit var input: InputModeManager
        val count = mutableIntStateOf(0)
        val enabled = mutableStateOf(true)
        var cardContentColor = Color.Unspecified
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                CompositionLocalProvider(LocalContentColor provides Color.Red) {
                    Column {
                        RisoCard(
                            onClick = { count.intValue++ },
                            modifier = Modifier.testTag("clickable"),
                            enabled = enabled.value,
                        ) {
                            cardContentColor = LocalContentColor.current
                            Text("Taps: " + count.intValue)
                        }
                        RisoCard(modifier = Modifier.testTag("passive")) { Text("Passive") }
                        RisoCard(onClick = {}, modifier = Modifier.testTag("tiny")) { Box(Modifier.size(1.dp)) }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("passive").assertHasNoClickAction().assert(isNotFocusable())
        composeRule.onNodeWithTag("tiny").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeRule.runOnIdle { assertEquals(RisoThemeDefaults.colors.content, cardContentColor) }

        val card = composeRule.onNodeWithTag("clickable")
        card.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performTouchInput { click(Offset(1f, 1f)) }
        card.assertTextEquals("Taps: 1")

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        card.requestFocus().assertIsFocused().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.DirectionCenter)
            pressKey(Key.Spacebar)
        }
        card.assertTextEquals("Taps: 4").assertIsFocused()

        composeRule.runOnIdle { enabled.value = false }
        card.assertIsNotEnabled().assert(isNotFocusable())
        card.performTouchInput { click() }
        card.performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Spacebar)
        }
        card.assertTextEquals("Taps: 4")
        composeRule.runOnIdle { assertEquals(RisoThemeDefaults.colors.disabled, cardContentColor) }
    }

    @Test
    fun childAndCardTakeTheirOwnClicksAndFocus() {
        lateinit var input: InputModeManager
        var cardClicks = 0
        var childClicks = 0
        val cardEnabled = mutableStateOf(true)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoCard(
                    onClick = { cardClicks++ },
                    modifier = Modifier.width(320.dp).testTag("card"),
                    enabled = cardEnabled.value,
                ) {
                    Text("Card label", modifier = Modifier.align(Alignment.CenterStart))
                    RisoButton(
                        onClick = { childClicks++ },
                        modifier = Modifier.align(Alignment.CenterEnd).testTag("child"),
                    ) { Text("Child action") }
                }
            }
        }

        val card = composeRule.onNodeWithTag("card")
        val child = composeRule.onNodeWithTag("child")

        child.performTouchInput { click() }
        composeRule.runOnIdle {
            assertEquals(1, childClicks)
            assertEquals(0, cardClicks)
        }
        card.performTouchInput { click(Offset(1f, centerY)) }
        composeRule.runOnIdle {
            assertEquals(1, childClicks)
            assertEquals(1, cardClicks)
        }

        child.performSemanticsAction(SemanticsActions.OnClick)
        card.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle {
            assertEquals(2, childClicks)
            assertEquals(2, cardClicks)
        }

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        child.requestFocus().assertIsFocused()
        card.assertIsNotFocused()
        child.performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle {
            assertEquals(3, childClicks)
            assertEquals(2, cardClicks)
        }

        composeRule.runOnIdle { cardEnabled.value = false }
        card.assertIsNotEnabled()
        child.performClick()
        composeRule.runOnIdle {
            assertEquals(4, childClicks)
            assertEquals(2, cardClicks)
        }
    }

    @Test
    @Config(qualifiers = "xxxhdpi")
    fun surfacesDrawAOnePixelHairlineOutline() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoSurface(modifier = Modifier.testTag("surface"), borderWidth = Dp.Hairline) {
                        Box(Modifier.size(48.dp))
                    }
                    RisoCard(modifier = Modifier.testTag("passive"), borderWidth = Dp.Hairline) {
                        Box(Modifier.size(48.dp))
                    }
                    RisoCard(onClick = {}, modifier = Modifier.testTag("clickable"), borderWidth = Dp.Hairline) {
                        Box(Modifier.size(48.dp))
                    }
                    RisoTheme(borders = RisoBorders(standard = Dp.Hairline)) {
                        RisoCard(onClick = {}, modifier = Modifier.testTag("themedHairline")) {
                            Box(Modifier.size(48.dp))
                        }
                    }
                }
            }
        }

        // At xxxhdpi (4px/dp), a 1px hairline occupies row 0 only while row 1 is surface fill.
        listOf("surface", "passive", "clickable", "themedHairline").forEach { tag ->
            val pixels = composeRule.onNodeWithTag(tag).captureToImage().toPixelMap()
            assertEquals("$tag hairline outline", RisoThemeDefaults.colors.outline, pixels[pixels.width / 2, 0])
            assertEquals("$tag surface inside hairline", RisoThemeDefaults.colors.surface, pixels[pixels.width / 2, 1])
        }
    }

    @Test
    fun customContentPaddingAndBorderEdgeCasesWorkCleanly() {
        val disabledColor = Color(0xFF708090)
        composeRule.setContent {
            RisoTheme(
                colors = RisoColors(disabled = disabledColor),
                layout = RisoLayoutTokens(minimumTouchTarget = 64.dp),
            ) {
                Column {
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.height(48.dp).testTag("compact"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("Compact label", modifier = Modifier.testTag("compactLabel"))
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.widthIn(min = 24.dp).testTag("minTarget"),
                    ) {
                        Box(Modifier.size(1.dp))
                    }
                    RisoSurface(
                        modifier = Modifier.testTag("unspecifiedSurface"),
                        borderWidth = Dp.Unspecified,
                    ) {
                        Box(Modifier.size(48.dp))
                    }
                    RisoCard(
                        modifier = Modifier.testTag("unspecifiedPassive"),
                        borderWidth = Dp.Unspecified,
                    ) {
                        Box(Modifier.size(48.dp))
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("unspecifiedClickable"),
                        borderWidth = Dp.Unspecified,
                    ) {
                        Text("Unspecified border")
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("negativeBorder"),
                        borderWidth = (-2).dp,
                    ) {
                        Text("Negative border")
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("disabledOutline"),
                        enabled = false,
                        borderWidth = 4.dp,
                    ) {
                        Text("Disabled")
                    }
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("compactLabel", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue(getLayout(layouts))
            }
        assertFalse("compact clickable card clipped body text", layouts.single().didOverflowHeight)

        composeRule.onNodeWithTag("minTarget").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp)
        composeRule.onNodeWithTag("unspecifiedClickable").assertWidthIsAtLeast(64.dp)

        listOf("unspecifiedSurface", "unspecifiedPassive", "unspecifiedClickable", "negativeBorder").forEach { tag ->
            val pixels = composeRule.onNodeWithTag(tag).captureToImage().toPixelMap()
            assertEquals("$tag should omit outline", Color.White, pixels[pixels.width / 2, 0])
        }

        val disabledPixels = composeRule.onNodeWithTag("disabledOutline").captureToImage().toPixelMap()
        assertEquals(disabledColor, disabledPixels[disabledPixels.width / 2, 1])
    }

    @Test
    fun smallCornersKeepDefaultSpacingAndExplicitPaddingOverridesLargeCorners() {
        composeRule.setContent {
            Column {
                listOf(
                    "square" to RoundedCornerShape(0.dp),
                    "smallRounded" to RoundedCornerShape(8.dp),
                    "smallCut" to CutCornerShape(8.dp),
                ).forEach { (tag, shape) ->
                    RisoTheme(shapes = RisoShapes(surface = shape)) {
                        RisoCard(onClick = {}, modifier = Modifier.testTag(tag)) {
                            Box(Modifier.size(24.dp).testTag("${tag}Content"))
                        }
                    }
                }
                RisoTheme(shapes = RisoShapes(surface = RoundedCornerShape(64.dp))) {
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("explicitOverride"),
                        contentPadding = PaddingValues(8.dp),
                    ) {
                        Box(Modifier.size(24.dp).testTag("explicitOverrideContent"))
                    }
                }
            }
        }

        listOf("square", "smallRounded", "smallCut").forEach { tag ->
            val outer = composeRule.onNodeWithTag(tag).getBoundsInRoot()
            val inner = composeRule.onNodeWithTag("${tag}Content", useUnmergedTree = true).getBoundsInRoot()
            assertEquals("$tag start padding", RisoThemeDefaults.spacing.medium.value, (inner.left - outer.left).value, 0.5f)
            assertEquals("$tag top padding", RisoThemeDefaults.spacing.medium.value, (inner.top - outer.top).value, 0.5f)
        }

        val outer = composeRule.onNodeWithTag("explicitOverride").getBoundsInRoot()
        val inner = composeRule.onNodeWithTag("explicitOverrideContent", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(8f, (inner.left - outer.left).value, 0.5f)
        assertEquals(8f, (inner.top - outer.top).value, 0.5f)
    }

    @Test
    fun largeFixedCornersClampToCardBoundsAndKeepContentVisible() {
        composeRule.setContent {
            Column {
                RisoTheme(shapes = RisoShapes(surface = RoundedCornerShape(100.dp))) {
                    RisoCard(onClick = {}, modifier = Modifier.width(200.dp).height(60.dp)) {
                        Text("Pill card", modifier = Modifier.testTag("pillLabel"))
                    }
                }
                RisoTheme(shapes = RisoShapes(surface = RoundedCornerShape(1000.dp))) {
                    RisoCard(onClick = {}, modifier = Modifier.size(160.dp)) {
                        Text("Huge rounded", modifier = Modifier.testTag("hugeRoundedLabel"))
                    }
                }
                RisoTheme(shapes = RisoShapes(surface = CutCornerShape(1000.dp))) {
                    RisoCard(onClick = {}, modifier = Modifier.size(160.dp)) {
                        Text("Huge cut", modifier = Modifier.testTag("hugeCutLabel"))
                    }
                }
            }
        }

        listOf("pillLabel", "hugeRoundedLabel", "hugeCutLabel").forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()
            assertTrue("$tag width collapsed: $bounds", (bounds.right - bounds.left) > 20.dp)
            assertTrue("$tag height collapsed: $bounds", (bounds.bottom - bounds.top) >= 20.dp)
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithTag(tag, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    assertTrue(getLayout(layouts))
                }
            assertFalse("$tag overflowed vertically", layouts.single().didOverflowHeight)
        }
    }

    @Test
    fun clickableCardMeasuresContentOnceWithoutIntrinsicQueriesAndAnswersIntrinsics() {
        val noIntrinsic = NoIntrinsicSize()
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(surface = RoundedCornerShape(64.dp))) {
                Column {
                    RisoCard(onClick = {}, modifier = Modifier.size(160.dp)) {
                        Layout(content = {}, measurePolicy = noIntrinsic)
                    }
                    RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                        Layout(content = {}, measurePolicy = noIntrinsic)
                    }
                    Box(modifier = Modifier.width(IntrinsicSize.Min).height(IntrinsicSize.Min)) {
                        RisoCard(onClick = {}, modifier = Modifier.testTag("compactIntrinsicCard")) {
                            Box(Modifier.size(40.dp))
                        }
                    }
                    Box(modifier = Modifier.width(IntrinsicSize.Min).height(IntrinsicSize.Min)) {
                        RisoCard(onClick = {}, modifier = Modifier.testTag("largeIntrinsicCard")) {
                            Box(Modifier.size(80.dp))
                        }
                    }
                }
            }
        }

        composeRule.runOnIdle { assertEquals(0, noIntrinsic.queries) }
        // A 40dp child clamps the 64dp corner down to half the card's height, keeping 16dp padding (72dp total).
        val compact = composeRule.onNodeWithTag("compactIntrinsicCard").getBoundsInRoot()
        assertEquals(72f, (compact.right - compact.left).value, 1f)
        // An 80dp child grows past the corner threshold and keeps the full 23dp corner clearance (126dp total).
        composeRule.onNodeWithTag("largeIntrinsicCard")
            .assertWidthIsAtLeast(120.dp)
            .assertHeightIsAtLeast(120.dp)
    }

    // Percentage corners take more padding the taller a card gets, so the height a card reports has to allow for the
    // padding it's then measured with.
    @Test
    fun percentageCornersKeepTextWholeInIntrinsicHeightRows() {
        val shapes = listOf(
            "circle" to CircleShape,
            "cut" to CutCornerShape(percent = 25),
            "one corner" to RoundedCornerShape(topStartPercent = 100),
        )
        val heights = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            Row(modifier = Modifier.verticalScroll(rememberScrollState())) {
                heights.forEach { (size, height) ->
                    Column {
                        shapes.forEach { (name, shape) ->
                            RisoTheme(shapes = RisoShapes(surface = shape)) {
                                Row(modifier = Modifier.width(150.dp).height(height)) {
                                    RisoCard(onClick = {}, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        Text(LONG_TEXT, modifier = Modifier.testTag("$size $name"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        heights.forEach { (size, _) ->
            shapes.forEach { (name, _) ->
                val layout = textLayout("$size $name")
                assertTrue("$size $name fits on one line", layout.lineCount > 1)
                assertFalse("$size $name overflows its height", layout.didOverflowHeight)
            }
        }
    }

    @Test
    fun percentageCornersKeepContentWholeAtItsIntrinsicSize() {
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(surface = CircleShape)) {
                Column {
                    Box(modifier = Modifier.width(IntrinsicSize.Min).height(IntrinsicSize.Min)) {
                        RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            Box(modifier = Modifier.size(100.dp).testTag("both"))
                        }
                    }
                    Box(modifier = Modifier.width(IntrinsicSize.Min).height(160.dp)) {
                        RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            Box(modifier = Modifier.size(80.dp).testTag("fixedHeight"))
                        }
                    }
                }
            }
        }

        val both = composeRule.onNodeWithTag("both", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(100f, (both.right - both.left).value, 0.5f)
        assertEquals(100f, (both.bottom - both.top).value, 0.5f)

        val fixedHeight = composeRule.onNodeWithTag("fixedHeight", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(80f, (fixedHeight.right - fixedHeight.left).value, 0.5f)
    }

    // The clearance above and below follows the card's own height, not the height it could have grown to.
    @Test
    fun largeCornersDontStretchAShortWrappingCard() {
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(surface = RoundedCornerShape(100.dp))) {
                Column {
                    RisoCard(onClick = {}, modifier = Modifier.width(300.dp).testTag("card")) {
                        Box(modifier = Modifier.fillMaxWidth().height(24.dp).testTag("content"))
                    }
                }
            }
        }

        // 24dp of content between 16dp above and below, and 34dp on each side (for 100dp corners inside 300dp width).
        val card = composeRule.onNodeWithTag("card").getBoundsInRoot()
        val content = composeRule.onNodeWithTag("content", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(56f, (card.bottom - card.top).value, 0.5f)
        assertEquals(16f, (content.top - card.top).value, 0.5f)
        assertEquals(34f, (content.left - card.left).value, 0.5f)
        assertEquals(232f, (content.right - content.left).value, 0.5f)
    }

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("$tag has no layout", getLayout(layouts))
            }
        return layouts.single()
    }
}
