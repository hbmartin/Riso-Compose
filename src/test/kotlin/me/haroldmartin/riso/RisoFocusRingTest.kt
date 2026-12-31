package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val FRAME_PADDING = 16.dp

// Where a ring's bands sit inside a control's edge: a black band, then a white band just inside it.
private data class Ring(val inset: Dp, val black: Dp = 2.dp, val white: Dp = 1.dp) {
    val depth: Dp
        get() = inset + black + white
}

// Along a borderless control's edge, and with the default borders, inset 3dp past an outlined control's outline.
private val EDGE_RING = Ring(inset = 0.dp)
private val INSET_RING = Ring(inset = 3.dp)

private fun displayP3(red: Float, green: Float, blue: Float) =
    Color(red = red, green = green, blue = blue, colorSpace = ColorSpaces.DisplayP3)

// Each test checks where the ring's two bands are and how wide, then the pixels focus changes by at least 3:1, the way
// WCAG measures a focus indicator, on whatever the control and its host paint. Those have to cover a whole 1dp band
// all around. Focus must not change the control's content, and moving focus on has to restore every pixel. At
// xxxhdpi every quarter-dp edge, like a 0.25dp outline's, falls on a pixel boundary.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxxhdpi")
class RisoFocusRingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colors = mutableStateOf(RisoColors())
    private val borders = mutableStateOf(RisoBorders())
    private val shapes = mutableStateOf(RisoShapes())

    @Test
    fun linkShowsRingAlongItsEdgeOnlyWhileFocused() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
        }
    }

    // A link barely wider than its glyph still has room for both bands, which never cover the glyph.
    @Test
    fun ringFitsAroundANarrowLink() {
        assertRingFollowsFocus(ring = EDGE_RING, host = Color.Black) { focusModifier ->
            RisoLink(text = "I", onClick = {}, modifier = focusModifier, color = Color.White)
        }
    }

    // A thin theme outline makes neither band thinner, and the ring stays clear of the link's text.
    @Test
    fun ringLeavesALinksTextAloneWithThinOutlines() {
        borders.value = RisoBorders(standard = 0.25.dp, strong = 2.dp)
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
        }
    }

    // A borderless control's ring has square corners even in a theme of pill-shaped controls, so it never curves in
    // over the text at the corners of two full lines.
    @Test
    fun ringLeavesTwoLinesOfLinkTextAloneWithPillShapes() {
        shapes.value = RisoShapes(control = RoundedCornerShape(percent = 50))
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoLink(text = "WWW\nWWW", onClick = {}, modifier = focusModifier)
        }
    }

    // Soft wrapping can consume the full available width even if the link has room to grow taller.
    @Test
    fun ringClearsSoftWrappedLinkText() {
        val text = "Weekly news and weather"
        assertRingFollowsFocus(
            ring = EDGE_RING,
            beforeFocus = { assertTextLaysOutInLines(text = text, lines = 2) },
        ) { modifier ->
            RisoLink(text = text, onClick = {}, modifier = modifier.width(128.dp))
        }
    }

    @Test
    @Config(qualifiers = "w480dp-h800dp-xxxhdpi")
    fun ringClearsSoftWrappedLinkAtLargeFontScaleInRtl() {
        val text = "افتح الإعدادات لتغيير طريقة عرض الإشعارات على الشاشة"
        assertRingFollowsFocus(ring = EDGE_RING) { modifier ->
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f),
            ) {
                RisoLink(text = text, onClick = {}, modifier = modifier.width(280.dp))
            }
        }
    }

    // A caller's size that leaves the text too little room for the ring's: the text keeps its room, so before any focus
    // it lays out in its own two lines. The ring still draws both bands at the edge, and only here may it overlap the
    // text's edge.
    @Test
    fun boundedLinkKeepsItsTextBeforeFocus() {
        val text = "Page\nWWW"
        assertRingFollowsFocus(
            ring = EDGE_RING,
            ringClearsContent = false,
            beforeFocus = { assertTextLaysOutInLines(text = text, lines = 2) },
        ) { focusModifier ->
            RisoLink(text = text, onClick = {}, modifier = focusModifier.size(48.dp))
        }
    }

    private fun assertTextLaysOutInLines(text: String, lines: Int) {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("the text has no layout", getLayout(layouts))
            }
        assertEquals("lines of text", lines, layouts.single().lineCount)
        assertFalse("the text overflows its height", layouts.single().didOverflowHeight)
    }

    @Test
    fun ringLeavesADayButtonsDiscAlone() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoDayButton(checked = true, onCheckedChange = {}, contentDescription = "Monday", modifier = focusModifier) {
                Text("M")
            }
        }
    }

    @Test
    fun ringLeavesATabsPillAndLabelAlone() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoTabBar {
                RisoTab(
                    selected = true,
                    onClick = {},
                    icon = { RisoGlyph(glyph = RisoGlyphKind.Edit) },
                    modifier = focusModifier,
                ) { Text("Notes") }
            }
        }
    }

    @Test
    fun strongButtonShowsRingInsideItsOwnOutline() {
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier, emphasis = RisoButtonEmphasis.Strong) {
                Text("Save")
            }
        }
    }

    @Test
    fun tightCardDoesNotClipTheRing() {
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoCard {
                RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
            }
        }
    }

    @Test
    fun weightedLabelKeepsBothBandsClear() = checkRowEdges(LayoutDirection.Ltr, weighted = true)

    @Test
    fun fillingLabelKeepsBothBandsClearInRtl() = checkRowEdges(LayoutDirection.Rtl, weighted = false)

    // An end mark moves the ellipsis to the far edge, where both the mark and label must stay clear of the ring.
    @Test
    fun actionRowWithAnEndMarkKeepsBothBandsClearInLtr() = checkActionRowEndEdges(LayoutDirection.Ltr, weighted = true)

    @Test
    fun actionRowWithAnEndMarkKeepsBothBandsClearInRtl() = checkActionRowEndEdges(LayoutDirection.Rtl, weighted = false)

    private fun checkActionRowEndEdges(direction: LayoutDirection, weighted: Boolean) {
        borders.value = RisoBorders(standard = 2.dp, strong = 3.dp)
        val ring = Ring(inset = 0.dp, black = 3.dp, white = 2.dp)
        val focus = showFocusable(host = Color.White) { modifier ->
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoActionRow(onClick = {}, modifier = modifier.width(180.dp), markPosition = RisoMarkPosition.End) {
                    val size = if (weighted) Modifier.weight(1f) else Modifier.fillMaxWidth()
                    Text("Pattern", modifier = size.testTag("label"))
                }
            }
        }
        val row = composeRule.onNodeWithTag("control")
        val label = composeRule.onNodeWithTag("label", useUnmergedTree = true)
        val before = label.fetchSemanticsNode().boundsInRoot
        val unfocused = row.pixels()
        focus.focusControl()
        val focused = row.pixels()
        assertRingDrawn(row, unfocused, ring)
        // Check the entire interior inside the ring depth so decorative Canvas marks (the ellipsis) are covered too.
        val inset = with(composeRule.density) { ceil(ring.depth.toPx()).toInt() }
        val interiorChanged = (inset until focused.width - inset).sumOf { x ->
            (inset until focused.height - inset).count { y -> focused[x, y] != unfocused[x, y] }
        }
        assertEquals("pixels focus changed inside the row interior", 0, interiorChanged)
        assertEquals(before, label.fetchSemanticsNode().boundsInRoot)
        composeRule.runOnIdle { focus.other.requestFocus() }
        assertEquals(before, label.fetchSemanticsNode().boundsInRoot)
        assertTrue(unfocused.buffer.contentEquals(row.pixels().buffer))
    }

    private fun checkRowEdges(direction: LayoutDirection, weighted: Boolean) {
        borders.value = RisoBorders(standard = 2.dp, strong = 3.dp)
        val focus = showFocusable(host = Color.White) { modifier ->
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoCheckboxRow(false, {}, modifier.width(180.dp)) {
                    val size = if (weighted) Modifier.weight(1f) else Modifier.fillMaxWidth()
                    Text("Calendar", modifier = size.testTag("label"))
                }
            }
        }
        val row = composeRule.onNodeWithTag("control")
        val label = composeRule.onNodeWithTag("label", useUnmergedTree = true)
        val before = label.fetchSemanticsNode().boundsInRoot
        val outer = row.fetchSemanticsNode().boundsInRoot
        // The ring's 5dp, and the room that keeps a row's content clear of the outline of a selected list item.
        val space = with(composeRule.density) { borders.value.rowInset(spacing = RisoThemeDefaults.spacing).toPx() }
        val end = if (direction == LayoutDirection.Ltr) outer.right - before.right else before.left - outer.left
        assertEquals(space, end, 1f)
        val unfocused = row.pixels()
        focus.focusControl()
        assertRingDrawn(row, unfocused, Ring(inset = 0.dp, black = 3.dp, white = 2.dp))
        assertEquals(before, label.fetchSemanticsNode().boundsInRoot)
        composeRule.runOnIdle { focus.other.requestFocus() }
        assertEquals(before, label.fetchSemanticsNode().boundsInRoot)
        assertTrue(unfocused.buffer.contentEquals(row.pixels().buffer))
    }

    @Test
    fun ringStandsOutOnABlackCard() {
        colors.value = RisoColors(surface = Color.Black)
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoCard {
                Box(modifier = Modifier.padding(FRAME_PADDING)) {
                    RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
                }
            }
        }
    }

    @Test
    fun clickableCardRingClearsItsThickOutlineInDarkMode() {
        colors.value = RisoThemeDefaults.darkColors
        assertRingFollowsFocus(ring = Ring(inset = 17.dp), host = Color.Black) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.width(160.dp), borderWidth = 16.dp) {
                Text("Details")
            }
        }
    }

    @Test
    fun clickableCardRingClearsContentOnRoundedSurfaceWithThickOutline() {
        shapes.value = RisoShapes(surface = RoundedCornerShape(16.dp))
        assertRingFollowsFocus(ring = Ring(inset = 9.dp)) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.width(140.dp), borderWidth = 8.dp) {
                Text("Details")
            }
        }
    }

    @Test
    fun clickableCardRingFollowsFocusInLightMode() {
        assertRingFollowsFocus(ring = INSET_RING) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.width(140.dp)) {
                Text("Details")
            }
        }
    }

    @Test
    fun clickableCardRingFollowsFocusWithHairlineBorderWidth() {
        assertRingFollowsFocus(
            ring = INSET_RING,
            beforeFocus = {
                val pixels = composeRule.onNodeWithTag("control").pixels()
                assertEquals("hairline outline", RisoThemeDefaults.colors.outline, pixels[pixels.width / 2, 0])
                assertEquals("surface inside hairline", RisoThemeDefaults.colors.surface, pixels[pixels.width / 2, 1])
            },
        ) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.width(140.dp), borderWidth = Dp.Hairline) {
                Text("Details")
            }
        }
    }

    @Test
    fun clickableCardRingFollowsFocusWithUnspecifiedBorderWidth() {
        assertRingFollowsFocus(
            ring = INSET_RING,
            beforeFocus = {
                val pixels = composeRule.onNodeWithTag("control").pixels()
                assertEquals("no outline", RisoThemeDefaults.colors.surface, pixels[pixels.width / 2, 0])
            },
        ) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.width(140.dp), borderWidth = Dp.Unspecified) {
                Text("Details")
            }
        }
    }

    @Test
    fun clickableCardRingClearsFillingContentInsideLargeRoundedCorners() =
        checkFilledCardRing(RoundedCornerShape(64.dp))

    @Test
    fun clickableCardRingClearsFillingContentInsideLargeCutCorners() = checkFilledCardRing(CutCornerShape(32.dp))

    @Test
    fun clickableCardRingClearsFillingContentInsideFixedCircleShape() = checkFilledCardRing(CircleShape)

    @Test
    fun clickableCardRingClearsFillingContentInsideClampedHugeCorners() =
        checkFilledCardRing(RoundedCornerShape(1000.dp))

    @Test
    fun clickableCardRingClearsFillingContentInsideLargeCutCornersWithThickOutline() {
        checkFilledCardRing(shape = CutCornerShape(32.dp), borderWidth = 8.dp, ring = Ring(inset = 9.dp))
    }

    @Test
    fun clickableCardCutCornerBandsMeetFlushWithNoGap() {
        shapes.value = RisoShapes(surface = CutCornerShape(32.dp))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(160.dp)) {
                Text("Details", modifier = Modifier.fillMaxSize().background(Color.Gray))
            }
        }
        focus.focusControl()
        val focused = composeRule.onNodeWithTag("control").pixels()
        // Walk inward along the top-left 45-degree diagonal across the black band into the white halo.
        val diagonal = (64..86).map { coord -> focused[coord, coord] }
        val lastBlack = diagonal.indexOfLast { pixel -> contrastRatio(pixel, Color.Black) < BAND_COLOR_TOLERANCE }
        val firstWhiteAfterBlack = diagonal.drop(lastBlack + 1)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.White) < BAND_COLOR_TOLERANCE }
        assertTrue("black band missing on cut diagonal", lastBlack >= 0)
        assertTrue(
            "expected flush transition from black to white on cut diagonal, gap=$firstWhiteAfterBlack",
            firstWhiteAfterBlack in 0..1,
        )
    }

    @Test
    fun clickableCardTinyCutCornerWithThickOutlinePreservesOutlineAndBands() {
        shapes.value = RisoShapes(surface = CutCornerShape(2.dp))
        colors.value = RisoColors(outline = Color.Blue)
        val ring = Ring(inset = 9.dp)
        assertRingFollowsFocus(ring = ring) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(width = 140.dp, height = 96.dp), borderWidth = 8.dp) {
                Text("Details")
            }
        }
    }

    @Test
    fun clickableCardCutCornerDiamondStaysConcentricAndFlush() {
        shapes.value = RisoShapes(surface = CutCornerShape(percent = 50))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(120.dp)) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Gray))
            }
        }
        focus.focusControl()
        val focused = composeRule.onNodeWithTag("control").pixels()
        // Walk from the top diamond apex straight downward into the black band, white halo, and gray interior.
        val centerX = focused.width / 2
        val column = (0 until focused.height / 2).map { y -> focused[centerX, y] }
        val firstBlack = column.indexOfFirst { pixel -> contrastRatio(pixel, Color.Black) < BAND_COLOR_TOLERANCE }
        // First black pixel is the card's 1dp outline; look past the surface gap for the focus ring's black band.
        val ringBlackStart = column.drop(firstBlack + 12)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.Black) < BAND_COLOR_TOLERANCE }
            .let { idx -> if (idx >= 0) firstBlack + 12 + idx else -1 }
        assertTrue("diamond focus ring black band missing at top apex", ringBlackStart >= 0)
        val ringBlackEnd = column.drop(ringBlackStart)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.Black) >= BAND_COLOR_TOLERANCE }
            .let { idx -> if (idx >= 0) ringBlackStart + idx - 1 else -1 }
        val firstWhiteAfterBlack = column.drop(ringBlackEnd + 1)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.White) < BAND_COLOR_TOLERANCE }
        assertTrue(
            "expected flush diamond black-to-white transition, gap=$firstWhiteAfterBlack",
            firstWhiteAfterBlack in 0..1,
        )
    }

    @Test
    fun clickableCardCutCornerMirrorsRtl() {
        val rtlCut = CutCornerShape(topStart = 32.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
        val cornerDepth = with(composeRule.density) { 4.dp.roundToPx() }
        val cutPixels = renderRtlFocusedCard(rtlCut)
        assertTrue(
            "CutCornerShape top-left stays square in RTL",
            contrastRatio(cutPixels[cornerDepth, cornerDepth], Color.Black) < BAND_COLOR_TOLERANCE,
        )
        assertTrue(
            "CutCornerShape top-right is cut in RTL",
            contrastRatio(cutPixels[cutPixels.width - 1 - cornerDepth, cornerDepth], Color.White) < BAND_COLOR_TOLERANCE,
        )
    }

    @Test
    fun clickableCardAbsoluteCutCornerDoesNotMirrorRtl() {
        val rtlAbsolute = AbsoluteCutCornerShape(topLeft = 32.dp, topRight = 0.dp, bottomRight = 0.dp, bottomLeft = 0.dp)
        val cornerDepth = with(composeRule.density) { 4.dp.roundToPx() }
        val absolutePixels = renderRtlFocusedCard(rtlAbsolute)
        assertTrue(
            "AbsoluteCutCornerShape top-left stays cut in RTL",
            contrastRatio(absolutePixels[cornerDepth, cornerDepth], Color.White) < BAND_COLOR_TOLERANCE,
        )
        assertTrue(
            "AbsoluteCutCornerShape top-right stays square in RTL",
            contrastRatio(
                absolutePixels[absolutePixels.width - 1 - cornerDepth, cornerDepth],
                Color.Black,
            ) < BAND_COLOR_TOLERANCE,
        )
    }

    private fun renderRtlFocusedCard(shape: CornerBasedShape): PixelMap {
        lateinit var inputModeManager: InputModeManager
        val requester = FocusRequester()
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RisoTheme(shapes = RisoShapes(surface = shape)) {
                    Box(modifier = Modifier.background(Color.White).padding(FRAME_PADDING)) {
                        RisoCard(
                            onClick = {},
                            modifier = Modifier.size(160.dp).focusRequester(requester).testTag("rtlCard"),
                        ) {
                            Text("RTL")
                        }
                    }
                }
            }
        }
        composeRule.runOnIdle {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            requester.requestFocus()
        }
        return composeRule.onNodeWithTag("rtlCard").assertIsFocused().pixels()
    }

    @Test
    fun clickableCardCutCornerDiagonalHasNoBackgroundSeamOnRedSurface() {
        colors.value = RisoColors(surface = Color.Red)
        shapes.value = RisoShapes(surface = CutCornerShape(32.dp))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(160.dp)) {
                Box(modifier = Modifier.fillMaxSize())
            }
        }
        focus.focusControl()
        val focused = composeRule.onNodeWithTag("control").pixels()
        val diagonal = (60..92).map { coord -> focused[coord, coord] }
        val lastBlack = diagonal.indexOfLast { pixel -> contrastRatio(pixel, Color.Black) < BAND_COLOR_TOLERANCE }
        val firstWhite = diagonal.drop(lastBlack + 1)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.White) < BAND_COLOR_TOLERANCE }
            .let { idx -> if (idx >= 0) lastBlack + 1 + idx else -1 }
        assertTrue("expected both black and white bands on red cut diagonal", lastBlack >= 0 && firstWhite > lastBlack)
        for (index in lastBlack..firstWhite) {
            val pixel = diagonal[index]
            val chroma = maxOf(abs(pixel.red - pixel.green), abs(pixel.green - pixel.blue))
            assertTrue("red surface bled into black/white seam at index $index: $pixel", chroma < 0.05f)
        }
    }

    @Test
    fun publicRingFollowsAFocusTargetOfTheCallersOwn() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            Text(
                text = "Drag me",
                modifier = focusModifier.risoFocusRing().focusable().risoFocusRingPadding(),
            )
        }
    }

    @Test
    fun publicRingSitsInsideAnOutlineOfTheCallersOwn() {
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            Box(
                modifier = focusModifier
                    .risoFocusRing(outline = RisoTheme.shapes.control)
                    .focusable()
                    .border(RisoTheme.borders.strong, RisoTheme.colors.outline, RisoTheme.shapes.control)
                    .size(80.dp),
            )
        }
    }

    // The focused element is often inside the control, as with a text field, rather than on the same modifier chain.
    @Test
    fun publicRingFollowsAFocusTargetInsideTheControl() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            Box(modifier = focusModifier.semantics(mergeDescendants = true) {}.risoFocusRing().size(80.dp)) {
                Box(modifier = Modifier.fillMaxSize().focusable())
            }
        }
    }

    @Test
    fun genericHexagonShapeDrawsConcentricFocusRing() {
        val hexagon = GenericShape { size, _ ->
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val radius = minOf(centerX, centerY)
            for (index in 0 until 6) {
                val angle = (PI / 3.0 * index - PI / 6.0).toFloat()
                val x = centerX + radius * cos(angle)
                val y = centerY + radius * sin(angle)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        val focus = showFocusable(host = Color.White) { modifier ->
            Box(
                modifier = modifier
                    .size(120.dp)
                    .risoClickable(outline = hexagon, outlineWidth = 1.dp, onClick = {})
                    .clip(hexagon)
                    .background(Color.Gray)
                    .border(1.dp, Color.Black, hexagon),
            )
        }
        val unfocused = composeRule.onNodeWithTag("control").pixels()
        focus.focusControl()
        val focused = composeRule.onNodeWithTag("control").pixels()
        // Check horizontal middle (vertical hexagon walls at x = center ± radius * cos(30°)) and top apex.
        val centerX = focused.width / 2
        val topColumn = (0 until focused.height / 2).map { y -> focused[centerX, y] }
        val ringBlack = topColumn.drop(14)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.Black) < BAND_COLOR_TOLERANCE }
            .let { idx -> if (idx >= 0) 14 + idx else -1 }
        val ringWhite = topColumn.drop(ringBlack + 1)
            .indexOfFirst { pixel -> contrastRatio(pixel, Color.White) < BAND_COLOR_TOLERANCE }
        assertTrue("hexagon top apex missing black ring band", ringBlack >= 0)
        assertTrue("hexagon top apex missing white halo band", ringWhite >= 0)
        composeRule.runOnIdle { focus.other.requestFocus() }
        assertTrue(unfocused.buffer.contentEquals(composeRule.onNodeWithTag("control").pixels().buffer))
    }

    // Compose shrinks a corner only when it and the other corner on its side don't both fit, so a lone corner can be as
    // large as the card is tall.
    @Test
    fun clickableCardRingClearsFillingContentInsideOneFullHeightCorner() {
        shapes.value = RisoShapes(surface = RoundedCornerShape(topStart = 60.dp))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(width = 200.dp, height = 60.dp)) {
                Text("Details", modifier = Modifier.fillMaxSize().background(Color.Gray))
            }
        }
        val control = composeRule.onNodeWithTag("control")
        val unfocused = control.pixels()
        focus.focusControl()
        val focused = control.pixels()

        assertFalse("no ring drawn", unfocused.buffer.contentEquals(focused.buffer))
        assertContentUnchanged(control = control, unfocused = unfocused, focused = focused)
        composeRule.runOnIdle { focus.other.requestFocus() }
        assertTrue(unfocused.buffer.contentEquals(control.pixels().buffer))
    }

    // A lone full-height rounded corner would exceed the shrunk box height if shrunk as a RoundRect, causing Skia to
    // clamp the radius and pull the ring into the outline. Routing to concentric path bands keeps the gap and both
    // ring bands intact along the 45-degree arc diagonal.
    @Test
    fun loneFullHeightRoundedCornerKeepsBothBandsClearOfThickOutline() {
        colors.value = RisoColors(surface = Color.Gray)
        shapes.value = RisoShapes(surface = RoundedCornerShape(topStart = 60.dp))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(width = 200.dp, height = 60.dp), borderWidth = 8.dp) {
                Box(modifier = Modifier.size(12.dp))
            }
        }
        val control = composeRule.onNodeWithTag("control")
        val unfocused = control.pixels()
        focus.focusControl()
        val focused = control.pixels()

        val radiusPx = with(composeRule.density) { 60.dp.toPx() }
        fun diagonalPixel(distanceFromOuterArc: Dp): Color {
            val radial = radiusPx - with(composeRule.density) { distanceFromOuterArc.toPx() }
            val coord = (radiusPx - radial * sqrt(0.5f)).roundToInt()
            return focused[coord, coord]
        }

        // 8dp outline, 1dp gray gap (8..9dp), 2dp black band (9..11dp), 1dp white halo (11..12dp), then gray surface.
        assertTrue("outline", contrastRatio(diagonalPixel(4.dp), Color.Black) < BAND_COLOR_TOLERANCE)
        assertTrue("gap past outline", contrastRatio(diagonalPixel(8.5.dp), Color.Gray) < BAND_COLOR_TOLERANCE)
        assertTrue("black ring band", contrastRatio(diagonalPixel(10.dp), Color.Black) < BAND_COLOR_TOLERANCE)
        assertTrue("white halo band", contrastRatio(diagonalPixel(11.5.dp), Color.White) < BAND_COLOR_TOLERANCE)
        assertTrue("surface inside halo", contrastRatio(diagonalPixel(13.5.dp), Color.Gray) < BAND_COLOR_TOLERANCE)

        composeRule.runOnIdle { focus.other.requestFocus() }
        assertTrue(unfocused.buffer.contentEquals(control.pixels().buffer))
    }

    // Inside the inset, only corners that share a side can overlap on it, and only then does stroking the bands scale
    // the corners down. Two large top corners don't overlap across a wide box, however short it is.
    @Test
    fun ringBandsAreStrokedUnlessCornersOverlapOnASharedSide() {
        fun ringInside(shape: Shape) = buildFocusRing(
            shape = shape,
            spec = FocusRingSpec(
                size = Size(width = 200f, height = 48f),
                layoutDirection = LayoutDirection.Ltr,
                density = Density(1f),
                inset = 3f,
                ring = 2f,
                halo = 1f,
                minimumRing = 2f,
                minimumHalo = 1f,
            ),
        )

        fun outlineOf(outline: (Size) -> RoundRect) = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
                Outline.Rounded(outline(size))
        }

        val topCorners = ringInside(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
        assertTrue("top corners: $topCorners", topCorners is CachedFocusRing.Stroked)
        val leftCorners = ringInside(
            outlineOf { size ->
                RoundRect(rect = size.toRect(), topLeft = CornerRadius(36f), bottomLeft = CornerRadius(24f))
            },
        )
        assertTrue("left corners: $leftCorners", leftCorners is CachedFocusRing.Filled)
        val rightCorners = ringInside(
            outlineOf { size ->
                RoundRect(rect = size.toRect(), topRight = CornerRadius(36f), bottomRight = CornerRadius(24f))
            },
        )
        assertTrue("right corners: $rightCorners", rightCorners is CachedFocusRing.Filled)
    }

    // A lone cut corner larger than half the card keeps its full size when unpaired on its side.
    @Test
    fun clickableCardRingClearsFillingContentInsideOneLargeCutCorner() {
        shapes.value = RisoShapes(surface = CutCornerShape(topStart = 100.dp))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(160.dp)) {
                Text("Details", modifier = Modifier.fillMaxSize().background(Color.Gray))
            }
        }
        val control = composeRule.onNodeWithTag("control")
        val unfocused = control.pixels()
        focus.focusControl()
        val focused = control.pixels()

        assertFalse("no ring drawn", unfocused.buffer.contentEquals(focused.buffer))
        assertContentUnchanged(control = control, unfocused = unfocused, focused = focused)
        composeRule.runOnIdle { focus.other.requestFocus() }
        assertTrue(unfocused.buffer.contentEquals(control.pixels().buffer))
    }

    // A custom shape can outline less than the control, and the ring sits inside that outline without changing anything
    // outside it.
    @Test
    fun clickableCardRingStaysInsideAnInsetRectangularOutline() {
        val inset = 12.dp
        val insetPx = with(composeRule.density) { inset.toPx() }
        shapes.value = RisoShapes(surface = InsetRectangleShape(insetPx))
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoCard(
                onClick = {},
                modifier = modifier.size(width = 160.dp, height = 120.dp),
                contentPadding = PaddingValues(inset + INSET_RING.depth),
            ) {
                Text("Details")
            }
        }
        val control = composeRule.onNodeWithTag("control")
        val unfocused = control.pixels()
        focus.focusControl()
        val focused = control.pixels()
        val ring = Ring(inset = inset + INSET_RING.inset)

        assertBands(focused = focused, ring = ring)
        assertCornersDrawn(focused = focused, ring = ring)
        assertStandsOut(unfocused = unfocused, focused = focused, ring = ring)
        assertContentUnchanged(control = control, unfocused = unfocused, focused = focused)

        val outerMargin = floor(insetPx).toInt()
        val outsideChanged = (0 until focused.width).sumOf { x ->
            (0 until focused.height).count { y ->
                val isOutside = x < outerMargin || x >= focused.width - outerMargin ||
                    y < outerMargin || y >= focused.height - outerMargin
                isOutside && focused[x, y] != unfocused[x, y]
            }
        }
        assertEquals("pixels focus changed outside the inset outline", 0, outsideChanged)

        composeRule.runOnIdle { focus.other.requestFocus() }
        assertTrue(unfocused.buffer.contentEquals(control.pixels().buffer))
    }

    // An inset outline can leave less room than the thinnest bands take. Both bands shrink to share it, so the ring
    // never draws only one of them and never disappears.
    @Test
    fun tinyInsetOutlineShrinksBothBands() {
        colors.value = RisoColors(surface = Color.Gray, outline = Color.Blue)
        // 120dp minus 2 * 55.5dp leaves a 9dp outline, with 1.5dp on each side past the ring's 3dp inset.
        val outlineInset = 55.5.dp
        shapes.value = RisoShapes(surface = InsetRectangleShape(with(composeRule.density) { outlineInset.toPx() }))
        val ring = Ring(inset = outlineInset + INSET_RING.inset, black = 1.dp, white = 0.5.dp)
        assertRingFollowsFocus(ring = ring) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(120.dp)) {
                Box(modifier = Modifier.size(4.dp))
            }
        }
    }

    // Outlines this heavy leave a 48dp button 10dp on each side past the ring's inset, less than bands as wide as the
    // outlines take. The bands keep their minimum widths instead, which also leaves most of the label showing.
    @Test
    fun heavyThemeOutlinesKeepBothBandsInsideAButton() {
        borders.value = RisoBorders(standard = 6.dp, strong = 8.dp)
        assertRingFollowsFocus(ring = Ring(inset = 14.dp), ringClearsContent = false) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Text("Save") }
        }
    }

    // Slightly lighter outlines leave 11dp on each side: enough for the center line of the white band, but not for all
    // of it, so at the outlines' widths the band would meet itself across the middle and cover the label.
    @Test
    fun bandsThatOnlyPartlyFitKeepTheirMinimumWidths() {
        borders.value = RisoBorders(standard = 6.dp, strong = 7.dp)
        assertRingFollowsFocus(ring = Ring(inset = 13.dp), ringClearsContent = false) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Text("Save") }
        }
    }

    // The same outlines around a dark control, where only the white band shows.
    @Test
    fun heavyThemeOutlinesKeepTheWhiteBandOnADarkButton() {
        colors.value = RisoThemeDefaults.darkColors
        borders.value = RisoBorders(standard = 6.dp, strong = 8.dp)
        assertRingFollowsFocus(ring = Ring(inset = 14.dp), host = Color.Black, ringClearsContent = false) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Text("Save") }
        }
    }

    // When ring + halo equals the available room exactly (12dp each on a 48dp button), full-width bands would meet
    // across the middle with 0dp left for the label, so both drop to their minimum widths instead.
    @Test
    fun bandsThatExactlyFillTheRoomKeepTheirMinimumWidths() {
        borders.value = RisoBorders(standard = 4.dp, strong = 8.dp)
        assertRingFollowsFocus(ring = Ring(inset = 12.dp), ringClearsContent = false) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Text("Save") }
        }
    }

    // CutCornerShape produces Outline.Generic; heavy outlines must shrink its bands too so the black band never
    // overpaints the white halo or covers the label.
    @Test
    fun heavyThemeOutlinesKeepBothBandsInsideACutCornerButton() {
        shapes.value = RisoShapes(control = CutCornerShape(4.dp))
        borders.value = RisoBorders(standard = 6.dp, strong = 8.dp)
        assertRingFollowsFocus(ring = Ring(inset = 14.dp), ringClearsContent = false) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Text("Save") }
        }
    }

    // With strong = 10dp and standard = 6dp on a 48dp cut-corner button, ring (10dp) exceeds the 8dp of room; without
    // shrinking Outline.Generic, the filled black band overpaints the white halo completely on dark surfaces.
    @Test
    fun heavyThemeOutlinesKeepTheWhiteBandOnADarkCutCornerButton() {
        colors.value = RisoThemeDefaults.darkColors
        shapes.value = RisoShapes(control = CutCornerShape(4.dp))
        borders.value = RisoBorders(standard = 6.dp, strong = 10.dp)
        assertRingFollowsFocus(ring = Ring(inset = 16.dp), host = Color.Black, ringClearsContent = false) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Box(modifier = Modifier.size(4.dp)) }
        }
    }

    // A tiny inset Outline.Generic also shrinks both bands proportionally instead of letting the black band swallow
    // the white halo.
    @Test
    fun tinyInsetCutCornerOutlineShrinksBothBands() {
        colors.value = RisoThemeDefaults.darkColors
        val outlineInset = 55.5.dp
        val insetPx = with(composeRule.density) { outlineInset.toPx() }
        shapes.value = RisoShapes(surface = InsetCutCornerShape(insetPx = insetPx, cornerPx = 4f))
        val ring = Ring(inset = outlineInset + INSET_RING.inset, black = 1.dp, white = 0.5.dp)
        assertRingFollowsFocus(ring = ring, host = Color.Black) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(120.dp)) {
                Box(modifier = Modifier.size(4.dp))
            }
        }
    }

    // The ring's geometry is cached, but a shape that reads state still redraws the ring when that state changes —
    // including after its control moves in the tree.
    @Test
    fun ringFollowsAShapeThatReadsState() {
        val insetPx = mutableStateOf(0f)
        val isMoved = mutableStateOf(false)
        val shape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
                Outline.Rounded(RoundRect(rect = size.toRect().deflate(insetPx.value), cornerRadius = CornerRadius(8f)))
        }
        val focus = showFocusable(host = Color.White) { modifier ->
            Movable(isMoved = isMoved.value) {
                Box(modifier = modifier.size(80.dp).risoClickable(outline = shape, onClick = {}))
            }
        }
        val control = composeRule.onNodeWithTag("control")
        focus.focusControl()
        assertBands(focused = control.pixels(), ring = INSET_RING)

        composeRule.runOnIdle { insetPx.value = with(composeRule.density) { 10.dp.toPx() } }
        val shifted = control.pixels()
        assertBands(focused = shifted, ring = Ring(inset = 13.dp))
        val oldRingDepth = with(composeRule.density) { 4.dp.roundToPx() }
        shifted.sides(oldRingDepth).forEach { (side, pixel) ->
            assertTrue("old ring still visible on $side side: $pixel", contrastRatio(pixel, Color.White) < BAND_COLOR_TOLERANCE)
        }

        // Move the control and verify stateful shape updates still redraw the ring afterwards.
        composeRule.runOnIdle { isMoved.value = true }
        focus.focusControl()
        assertBands(focused = control.pixels(), ring = Ring(inset = 13.dp))
        composeRule.runOnIdle { insetPx.value = with(composeRule.density) { 16.dp.toPx() } }
        val movedShifted = control.pixels()
        assertBands(focused = movedShifted, ring = Ring(inset = 19.dp))
        val previousRingDepth = with(composeRule.density) { 14.dp.roundToPx() }
        movedShifted.sides(previousRingDepth).forEach { (side, pixel) ->
            assertTrue(
                "pre-move ring still visible on $side side: $pixel",
                contrastRatio(pixel, Color.White) < BAND_COLOR_TOLERANCE,
            )
        }
    }

    // The gray fill covers the whole padded box so either band (black or white halo) registers a diff if it encroaches.
    private fun checkFilledCardRing(
        shape: CornerBasedShape,
        borderWidth: Dp = RisoThemeDefaults.borders.standard,
        ring: Ring = INSET_RING,
    ) {
        shapes.value = RisoShapes(surface = shape)
        assertRingFollowsFocus(ring = ring) { modifier ->
            RisoCard(onClick = {}, modifier = modifier.size(160.dp), borderWidth = borderWidth) {
                Text("Details", modifier = Modifier.fillMaxSize().background(Color.Gray))
            }
        }
    }

    // The host paints black inside a white card, which Riso can't know about.
    @Test
    fun ringStandsOutOnAHostBackgroundInsideACard() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoCard {
                Box(modifier = Modifier.background(Color.Black).padding(FRAME_PADDING)) {
                    RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
                }
            }
        }
    }

    @Test
    fun ringStandsOutOnATranslucentLightButton() {
        colors.value = RisoColors(surface = Color.White.copy(alpha = 0.9f), outline = Color.White)
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    @Test
    fun ringStandsOutWithATranslucentOutline() {
        colors.value = RisoColors(surface = Color.Black.copy(alpha = 0.6f), outline = Color.Black.copy(alpha = 0.1f))
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // Wide-gamut colors that an sRGB window clips: the ring has to stand out on the fill as it's actually drawn.
    @Test
    fun ringStandsOutOnWideGamutColors() {
        colors.value = RisoColors(
            surface = displayP3(red = 0.47f, green = 0.02f, blue = 0.13f),
            outline = displayP3(red = 1f, green = 0.26f, blue = 0.2f),
        )
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // Android blends a translucent fill in the window's color space, not in the colors' own.
    @Test
    fun ringStandsOutOnATranslucentFillOverALinearHost() {
        colors.value = RisoColors(surface = Color.Black.copy(alpha = 0.75f))
        assertRingFollowsFocus(ring = INSET_RING, host = Color.White.convert(ColorSpaces.LinearSrgb)) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // Only the white band can show on a black button, and a thin theme outline mustn't make it thinner than 1dp.
    @Test
    fun ringStandsOutOnADarkButtonWithThinOutlines() {
        colors.value = RisoColors(surface = Color.Black, content = Color.White, outline = Color.White)
        borders.value = RisoBorders(standard = 0.25.dp, strong = 2.dp)
        assertRingFollowsFocus(ring = Ring(inset = 2.25.dp)) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // Only the black band can show on a white button, and a thin strong outline mustn't make it thinner than 2dp.
    @Test
    fun ringStandsOutOnALightButtonWithAThinStrongOutline() {
        borders.value = RisoBorders(standard = 1.dp, strong = 0.5.dp)
        assertRingFollowsFocus(ring = Ring(inset = 1.5.dp)) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // An edge the caller draws around a borderless control goes on a wrapper with padding, so the ring sits inside it.
    @Test
    fun ringStandsOutInsideACallerDrawnEdge() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            Box(modifier = Modifier.border(2.dp, Color.Black).padding(2.dp)) {
                RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
            }
        }
    }

    // A rounded clip around a borderless control goes on a wrapper whose padding is at least a third of the clip's
    // corner radius, so the control's square ring sits whole inside the clip, even in a theme of round controls.
    @Test
    fun ringStandsOutInsideARoundedClipWithRoom() {
        shapes.value = RisoShapes(control = CircleShape)
        assertRingFollowsFocus(ring = EDGE_RING, wholeCorners = true) { focusModifier ->
            Box(modifier = Modifier.clip(CircleShape).padding(12.dp)) {
                RisoLink(text = "?", onClick = {}, modifier = focusModifier.size(48.dp))
            }
        }
    }

    // A new label rebuilds the field's labelled block but leaves the input box in place, so a focused field keeps its
    // ring.
    @Test
    fun textFieldKeepsItsRingWhenItsLabelChanges() {
        val label = mutableStateOf("Page count")
        val focus = showFocusable(host = Color.White) { focusModifier ->
            RisoTextField(state = rememberTextFieldState(), label = label.value, modifier = focusModifier.width(200.dp))
        }
        focus.focusControl()
        assertBands(focused = inputBoxPixels(), ring = INSET_RING)

        composeRule.runOnIdle { label.value = "Chapter count" }

        composeRule.onNodeWithTag("control").assertIsFocused()
        assertBands(focused = inputBoxPixels(), ring = INSET_RING)
    }

    @Test
    fun textFieldGainsItsRingAfterItsLabelChanges() = checkFieldRingAfterItsLabelChanges(isFocusedFirst = false)

    @Test
    fun textFieldLosesItsRingAfterItsLabelChanges() = checkFieldRingAfterItsLabelChanges(isFocusedFirst = true)

    // Compose stops observing what a control's cached drawing read once the control moves in the tree, so the ring has
    // to follow focus changes that come after a move too.
    private fun checkFieldRingAfterItsLabelChanges(isFocusedFirst: Boolean) {
        val label = mutableStateOf("Page count")
        val focus = showFocusable(host = Color.White) { focusModifier ->
            RisoTextField(state = rememberTextFieldState(), label = label.value, modifier = focusModifier.width(200.dp))
        }
        // Robolectric often captures a new text field before its window first draws. Focusing the button draws it.
        focus.focusOther()
        val unfocused = inputBoxPixels()
        if (isFocusedFirst) {
            focus.focusControl()
            assertBands(focused = inputBoxPixels(), ring = INSET_RING)
        }

        composeRule.runOnIdle { label.value = "Chapter count" }

        // Only the input box moves. The field itself stays, and keeps its focus.
        if (!isFocusedFirst) {
            assertTrue("ring drawn before focus", unfocused.buffer.contentEquals(inputBoxPixels().buffer))
            focus.focusControl()
        }
        assertBands(focused = inputBoxPixels(), ring = INSET_RING)
        composeRule.runOnIdle { focus.other.requestFocus() }
        composeRule.onNodeWithTag("control").assertIsNotFocused()
        assertTrue("ring still drawn after focus moved on", unfocused.buffer.contentEquals(inputBoxPixels().buffer))
    }

    @Test
    fun buttonGainsItsRingAfterItMoves() = checkButtonRingAfterItMoves(isFocusedFirst = false)

    @Test
    fun buttonLosesItsRingAfterItMoves() = checkButtonRingAfterItMoves(isFocusedFirst = true)

    private fun checkButtonRingAfterItMoves(isFocusedFirst: Boolean) {
        val isMoved = mutableStateOf(false)
        val focus = showFocusable(host = Color.White) { focusModifier ->
            Movable(isMoved = isMoved.value) {
                RisoButton(onClick = {}, modifier = focusModifier.width(80.dp)) { Text("Go") }
            }
        }
        val control = composeRule.onNodeWithTag("control")
        val unfocused = control.pixels()
        if (isFocusedFirst) {
            focus.focusControl()
            assertBands(focused = control.pixels(), ring = INSET_RING)
        }

        composeRule.runOnIdle { isMoved.value = true }

        // Moving in the tree takes the button's focus away.
        control.assertIsNotFocused()
        assertTrue("ring drawn without focus", unfocused.buffer.contentEquals(control.pixels().buffer))
        focus.focusControl()
        assertBands(focused = control.pixels(), ring = INSET_RING)
        composeRule.runOnIdle { focus.other.requestFocus() }
        control.assertIsNotFocused()
        assertTrue("ring still drawn after focus moved on", unfocused.buffer.contentEquals(control.pixels().buffer))
    }

    // Switching between one and two panes keeps a control in place, so its focus ring stays drawn and resizes with it.
    @Test
    @Config(qualifiers = "w480dp-h800dp-xxxhdpi")
    fun buttonKeepsAndResizesItsRingWhenThePaneArrangementChanges() {
        val layoutMode = mutableStateOf(RisoLayoutMode.SinglePane)
        val focus = showFocusable(host = Color.White) { focusModifier ->
            RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 150.dp, paneGap = 12.dp)) {
                RisoAdaptivePaneLayout(
                    modifier = Modifier.size(width = 200.dp, height = 64.dp),
                    layoutMode = layoutMode.value,
                    primaryPane = { RisoButton(onClick = {}, modifier = focusModifier.fillMaxWidth()) { Text("Go") } },
                    secondaryPane = { Text("Details") },
                )
            }
        }
        val control = composeRule.onNodeWithTag("control")
        val unfocusedSingle = control.pixels()
        focus.focusControl()
        assertRingDrawn(control = control, unfocused = unfocusedSingle, ring = INSET_RING)

        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.TwoPane }
        val focusedTwoPane = control.assertIsFocused().pixels()
        assertTrue(
            "expected button to narrow in two-pane mode (${focusedTwoPane.width} >= ${unfocusedSingle.width})",
            focusedTwoPane.width < unfocusedSingle.width,
        )
        assertBands(focused = focusedTwoPane, ring = INSET_RING)
        composeRule.runOnIdle { focus.other.requestFocus() }
        val blurredTwoPane = control.assertIsNotFocused().pixels()
        assertStandsOut(unfocused = blurredTwoPane, focused = focusedTwoPane, ring = INSET_RING)
        assertContentUnchanged(control = control, unfocused = blurredTwoPane, focused = focusedTwoPane)

        focus.focusControl()
        composeRule.runOnIdle { layoutMode.value = RisoLayoutMode.SinglePane }
        val focusedSingle = control.assertIsFocused().pixels()
        assertEquals(unfocusedSingle.width, focusedSingle.width)
        assertRingDrawn(control = control, unfocused = unfocusedSingle, ring = INSET_RING)
        composeRule.runOnIdle { focus.other.requestFocus() }
        control.assertIsNotFocused()
        assertTrue("ring still drawn after focus moved on", unfocusedSingle.buffer.contentEquals(control.pixels().buffer))
    }

    // The input box is the field's bottom touch target when there's no supporting text below it.
    private fun inputBoxPixels(): PixelMap {
        val image = composeRule.onNodeWithTag("control").captureToImage()
        val height = with(composeRule.density) { 48.dp.roundToPx() }
        return image.toPixelMap(startY = image.height - height, height = height)
    }

    @Test
    fun outlineInANonRgbColorSpaceStillDrawsTheRing() {
        colors.value = RisoColors(outline = Color.Black.convert(ColorSpaces.CieLab))
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    @Test
    fun ringSurvivesAThemeChangeWhileFocused() {
        val focus = showFocusable(host = Color.White) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
        focus.focusControl()

        composeRule.runOnIdle { colors.value = RisoColors(outline = Color.Red) }

        val control = composeRule.onNodeWithTag("control")
        val focused = control.assertIsFocused().pixels()
        assertBands(focused = focused, ring = INSET_RING)
        composeRule.runOnIdle { focus.other.requestFocus() }
        val blurred = control.assertIsNotFocused().pixels()
        assertStandsOut(unfocused = blurred, focused = focused, ring = INSET_RING)
    }

    @Test
    fun ringUsesTheCurrentShapeAndWidthsUntilBlur() {
        val focus = showFocusable(host = Color.White) { modifier ->
            RisoButton(onClick = {}, modifier = modifier) { Text("Save") }
        }
        val control = composeRule.onNodeWithTag("control")
        focus.focusControl()
        assertBands(control.pixels(), INSET_RING)

        composeRule.runOnIdle {
            borders.value = RisoBorders(standard = 2.dp, strong = 3.dp)
            shapes.value = RisoShapes(control = RoundedCornerShape(0.dp))
        }
        val ring = Ring(inset = 5.dp, black = 3.dp, white = 2.dp)
        val focused = control.assertIsFocused().pixels()
        assertBands(focused, ring)
        assertCornersDrawn(focused, ring)

        composeRule.runOnIdle { focus.other.requestFocus() }
        val blurred = control.assertIsNotFocused().pixels()
        assertStandsOut(unfocused = blurred, focused = focused, ring = ring)
        focus.focusControl()
        composeRule.runOnIdle { focus.other.requestFocus() }
        assertTrue(blurred.buffer.contentEquals(control.pixels().buffer))
    }

    @Test
    fun ringStandsOutOnADarkSwatch() {
        assertSwatchRingStandsOut(swatch = "Black", outline = RisoColors().outline)
    }

    @Test
    fun ringStandsOutOnASwatchMatchingTheOutline() {
        assertSwatchRingStandsOut(swatch = "Red", outline = RisoPaletteColor.Red.color)
    }

    private fun assertSwatchRingStandsOut(swatch: String, outline: Color) {
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme(colors = RisoColors(outline = outline)) {
                RisoColorChooser(selection = null, onSelectionChange = {})
            }
        }
        val unfocused = composeRule.onNodeWithContentDescription(swatch).pixels()
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription(swatch).requestFocus().assertIsFocused()

        assertRingDrawn(
            control = composeRule.onNodeWithContentDescription(swatch),
            unfocused = unfocused,
            ring = INSET_RING,
        )
    }

    private fun assertRingFollowsFocus(
        ring: Ring,
        host: Color = Color.White,
        ringClearsContent: Boolean = true,
        wholeCorners: Boolean = false,
        beforeFocus: () -> Unit = {},
        control: @Composable (Modifier) -> Unit,
    ) {
        val focus = showFocusable(host = host, control = control)
        beforeFocus()
        val unfocused = composeRule.onNodeWithTag("control").pixels()
        focus.focusControl()

        assertRingDrawn(
            control = composeRule.onNodeWithTag("control"),
            unfocused = unfocused,
            ring = ring,
            ringClearsContent = ringClearsContent,
        )
        if (wholeCorners) assertCornersDrawn(focused = composeRule.onNodeWithTag("control").pixels(), ring = ring)

        composeRule.runOnIdle { focus.other.requestFocus() }
        composeRule.onNodeWithTag("control").assertIsNotFocused()

        assertTrue(
            "ring still drawn after focus moved on",
            unfocused.buffer.contentEquals(composeRule.onNodeWithTag("control").pixels().buffer),
        )
    }

    private fun assertRingDrawn(
        control: SemanticsNodeInteraction,
        unfocused: PixelMap,
        ring: Ring,
        ringClearsContent: Boolean = true,
    ) {
        val focused = control.pixels()
        assertBands(focused = focused, ring = ring)
        assertStandsOut(unfocused = unfocused, focused = focused, ring = ring)
        if (ringClearsContent) assertContentUnchanged(control = control, unfocused = unfocused, focused = focused)
    }

    // At the middle of each side, every pixel wholly inside a band has the band's color, give or take the antialiasing
    // where a narrow control's rounded corners meet.
    private fun assertBands(focused: PixelMap, ring: Ring) = with(composeRule.density) {
        val bands = listOf(
            Triple("black", Color.Black, ring.inset to ring.inset + ring.black),
            Triple("white", Color.White, ring.inset + ring.black to ring.depth),
        )
        bands.forEach { (name, color, span) ->
            val depths = ceil(span.first.toPx()).toInt() until floor(span.second.toPx()).toInt()
            assertFalse("the $name band covers no whole pixel", depths.isEmpty())
            depths.forEach { depth ->
                focused.sides(depth).forEach { (side, pixel) ->
                    assertTrue(
                        "$name band, $side side, ${depth}px deep, is $pixel",
                        contrastRatio(pixel, color) < BAND_COLOR_TOLERANCE,
                    )
                }
            }
        }
    }

    // A square ring is black right into each corner, so a clip that cuts the corners shows here.
    private fun assertCornersDrawn(focused: PixelMap, ring: Ring) = with(composeRule.density) {
        val depths = ceil(ring.inset.toPx()).toInt() until floor((ring.inset + ring.black).toPx()).toInt()
        depths.forEach { depth ->
            listOf(
                "top start" to focused[depth, depth],
                "top end" to focused[focused.width - 1 - depth, depth],
                "bottom start" to focused[depth, focused.height - 1 - depth],
                "bottom end" to focused[focused.width - 1 - depth, focused.height - 1 - depth],
            ).forEach { (corner, pixel) ->
                assertTrue(
                    "black band, $corner corner, ${depth}px deep, is $pixel",
                    contrastRatio(pixel, Color.Black) < BAND_COLOR_TOLERANCE,
                )
            }
        }
    }

    private fun PixelMap.sides(depth: Int): List<Pair<String, Color>> = listOf(
        "top" to this[width / 2, depth],
        "bottom" to this[width / 2, height - 1 - depth],
        "start" to this[depth, height / 2],
        "end" to this[width - 1 - depth, height / 2],
    )

    // Counts the pixels focus changes by WCAG's 3:1. They have to cover most of the white band (up to 1dp wide), all
    // around: the narrower of the two bands, and the only one that shows on a dark control.
    private fun assertStandsOut(unfocused: PixelMap, focused: PixelMap, ring: Ring) {
        val changed = (0 until focused.width).sumOf { x ->
            (0 until focused.height).count { y ->
                contrastRatio(focused[x, y], unfocused[x, y]) >= MINIMUM_FOCUS_CONTRAST
            }
        }
        val band = with(composeRule.density) {
            val offset = (ring.inset + ring.black).toPx() * 2
            val width = minOf(a = 1.dp, b = ring.white).toPx() * 2
            val outerWidth = (focused.width - offset).coerceAtLeast(minimumValue = 0f)
            val outerHeight = (focused.height - offset).coerceAtLeast(minimumValue = 0f)
            val innerWidth = (outerWidth - width).coerceAtLeast(minimumValue = 0f)
            val innerHeight = (outerHeight - width).coerceAtLeast(minimumValue = 0f)
            outerWidth * outerHeight - innerWidth * innerHeight
        }
        assertTrue("expected non-empty white band area, got $band", band > 0f)
        assertTrue(
            "focus changes $changed pixels by 3:1 or more; the white band covers $band",
            changed >= band * MINIMUM_BAND_COVERAGE,
        )
    }

    // The ring never covers the control's text, so focus leaves every pixel of it alone. The text nodes are merged into
    // the control, so they're found among its unmerged descendants.
    private fun assertContentUnchanged(control: SemanticsNodeInteraction, unfocused: PixelMap, focused: PixelMap) {
        val id = control.fetchSemanticsNode().id
        val node = composeRule.onNode(SemanticsMatcher("id $id") { node -> node.id == id }, useUnmergedTree = true)
            .fetchSemanticsNode()
        val origin = node.boundsInRoot.topLeft
        node.children
            .flatMap { child -> child.selfAndDescendants() }
            .filter { text -> text.config.contains(SemanticsProperties.Text) }
            .map { text -> text.boundsInRoot.translate(-origin).roundToIntRect() }
            .forEach { bounds ->
                assertTrue("text bounds are empty at $bounds", bounds.width > 0 && bounds.height > 0)
                val changed = (bounds.left until bounds.right).sumOf { x ->
                    (bounds.top until bounds.bottom).count { y -> focused[x, y] != unfocused[x, y] }
                }
                assertEquals("pixels focus changes inside the text at $bounds", 0, changed)
            }
    }

    private fun SemanticsNode.selfAndDescendants(): List<SemanticsNode> =
        listOf(this) + children.flatMap { child -> child.selfAndDescendants() }

    private fun showFocusable(host: Color, control: @Composable (Modifier) -> Unit): Focus {
        val focus = Focus(control = FocusRequester(), other = FocusRequester())
        composeRule.setContent {
            focus.inputModeManager = LocalInputModeManager.current
            RisoTheme(colors = colors.value, borders = borders.value, shapes = shapes.value) {
                Row(
                    modifier = Modifier.background(host).padding(FRAME_PADDING),
                    horizontalArrangement = Arrangement.spacedBy(FRAME_PADDING),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    control(Modifier.focusRequester(focus.control).testTag("control"))
                    RisoButton(onClick = {}, modifier = Modifier.focusRequester(focus.other)) { Text("Other") }
                }
            }
        }
        return focus
    }

    // Moves the content to another parent, the way an app's own movable content does, keeping its state and its nodes.
    @Composable
    private fun Movable(isMoved: Boolean, content: @Composable () -> Unit) {
        val movable = remember { movableContentOf { body: @Composable () -> Unit -> body() } }
        if (isMoved) {
            Row { movable(content) }
        } else {
            Box { movable(content) }
        }
    }

    private fun Focus.focusControl() {
        composeRule.runOnIdle {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            control.requestFocus()
        }
        composeRule.onNodeWithTag("control").assertIsFocused()
    }

    private fun Focus.focusOther() {
        composeRule.runOnIdle {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            other.requestFocus()
        }
        composeRule.onNodeWithTag("control").assertIsNotFocused()
    }

    private fun SemanticsNodeInteraction.pixels(): PixelMap = captureToImage().toPixelMap()

    private class InsetRectangleShape(private val insetPx: Float) :
        CornerBasedShape(
            topStart = ZeroCornerSize,
            topEnd = ZeroCornerSize,
            bottomEnd = ZeroCornerSize,
            bottomStart = ZeroCornerSize,
        ) {
        override fun createOutline(
            size: Size,
            topStart: Float,
            topEnd: Float,
            bottomEnd: Float,
            bottomStart: Float,
            layoutDirection: LayoutDirection,
        ): Outline = Outline.Rectangle(size.toRect().deflate(insetPx))

        override fun copy(
            topStart: CornerSize,
            topEnd: CornerSize,
            bottomEnd: CornerSize,
            bottomStart: CornerSize,
        ): CornerBasedShape = this
    }

    private class InsetCutCornerShape(private val insetPx: Float, private val cornerPx: Float) :
        CornerBasedShape(
            topStart = ZeroCornerSize,
            topEnd = ZeroCornerSize,
            bottomEnd = ZeroCornerSize,
            bottomStart = ZeroCornerSize,
        ) {
        override fun createOutline(
            size: Size,
            topStart: Float,
            topEnd: Float,
            bottomEnd: Float,
            bottomStart: Float,
            layoutDirection: LayoutDirection,
        ): Outline {
            val rect = size.toRect().deflate(insetPx)
            val cut = minOf(a = cornerPx, b = minOf(a = rect.width, b = rect.height) / 2f)
            val path = Path().apply {
                moveTo(x = rect.left + cut, y = rect.top)
                lineTo(x = rect.right - cut, y = rect.top)
                lineTo(x = rect.right, y = rect.top + cut)
                lineTo(x = rect.right, y = rect.bottom - cut)
                lineTo(x = rect.right - cut, y = rect.bottom)
                lineTo(x = rect.left + cut, y = rect.bottom)
                lineTo(x = rect.left, y = rect.bottom - cut)
                lineTo(x = rect.left, y = rect.top + cut)
                close()
            }
            return Outline.Generic(path)
        }

        override fun copy(
            topStart: CornerSize,
            topEnd: CornerSize,
            bottomEnd: CornerSize,
            bottomStart: CornerSize,
        ): CornerBasedShape = this
    }

    private class Focus(val control: FocusRequester, val other: FocusRequester) {
        lateinit var inputModeManager: InputModeManager
    }

    private companion object {
        // WCAG's minimum contrast for a focus indicator against the colors next to it.
        const val MINIMUM_FOCUS_CONTRAST = 3f

        // The most a band's pixel may differ from the band's color.
        const val BAND_COLOR_TOLERANCE = 1.2f

        // The share of a full band that has to change, leaving room for the ring's rounded corners.
        const val MINIMUM_BAND_COVERAGE = 0.9f
    }
}
