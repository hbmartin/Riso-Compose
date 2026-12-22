package me.haroldmartin.riso

import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingClearanceTest {
    private val defaultBorders = RisoBorders()
    private val densities = listOf(0.75f, 1f, 1.5f, 2.625f, 3f, 4f).map { density -> Density(density) }

    @Test
    fun zeroCornersMatchRingDepthWithoutPhantomPadding() {
        val shapes = listOf(
            RoundedCornerShape(0.dp),
            AbsoluteRoundedCornerShape(0.dp),
            CutCornerShape(0.dp),
            AbsoluteCutCornerShape(0.dp),
            CutCornerShape(ZeroCornerSize),
            CustomCornerShape(0.dp),
        )
        val borderConfigs = listOf(
            defaultBorders to 1.dp,
            RisoBorders(standard = 10.dp, strong = 10.dp) to 10.dp,
            RisoBorders(standard = 0.25.dp, strong = 2.dp) to 8.dp,
        )

        densities.forEach { density ->
            borderConfigs.forEach { (borders, outlineWidth) ->
                val expectedPx = with(density) {
                    ceil((borders.outlineRingInset(outlineWidth) + borders.ringDepth()).toPx()).toInt()
                }
                shapes.forEach { shape ->
                    assertEquals(
                        "zero corner $shape at density=${density.density}",
                        expectedPx,
                        borders.ringClearancePx(shape = shape, outlineWidth = outlineWidth, density = density),
                    )
                }
            }
        }
    }

    @Test
    fun roundedAndCutClearanceMatchesExactGeometryAcrossDensities() {
        val halfDiagonal = sqrt(0.5f)
        val outlineWidth = 1.dp
        densities.forEach { density ->
            val depthPx = with(density) { (defaultBorders.outlineRingInset(outlineWidth) + defaultBorders.ringDepth()).toPx() }
            val haloPx = with(density) { defaultBorders.haloWidth().toPx() }
            listOf(16.dp, 20.dp, 24.dp, 32.dp, 40.dp, 41.dp, 64.dp).forEach { cornerDp ->
                val cornerPx = with(density) { cornerDp.toPx() }
                val expectedRounded = ceil(maxOf(depthPx, cornerPx - (cornerPx - depthPx) * halfDiagonal)).toInt()
                val expectedCut = ceil(maxOf(depthPx, cornerPx * 0.5f + depthPx * halfDiagonal)).toInt()
                val expectedCustom = ceil(
                    maxOf(depthPx, cornerPx * 0.5f + depthPx + haloPx * (0.5f * halfDiagonal - 0.5f)),
                ).toInt()

                assertEquals(
                    "RoundedCornerShape($cornerDp) at ${density.density}",
                    expectedRounded,
                    defaultBorders.ringClearancePx(RoundedCornerShape(cornerDp), outlineWidth, density),
                )
                assertEquals(
                    "AbsoluteRoundedCornerShape($cornerDp) at ${density.density}",
                    expectedRounded,
                    defaultBorders.ringClearancePx(AbsoluteRoundedCornerShape(cornerDp), outlineWidth, density),
                )
                assertEquals(
                    "CutCornerShape($cornerDp) at ${density.density}",
                    expectedCut,
                    defaultBorders.ringClearancePx(CutCornerShape(cornerDp), outlineWidth, density),
                )
                assertEquals(
                    "AbsoluteCutCornerShape($cornerDp) at ${density.density}",
                    expectedCut,
                    defaultBorders.ringClearancePx(AbsoluteCutCornerShape(cornerDp), outlineWidth, density),
                )
                assertEquals(
                    "CustomCornerShape($cornerDp) at ${density.density}",
                    expectedCustom,
                    defaultBorders.ringClearancePx(CustomCornerShape(cornerDp), outlineWidth, density),
                )
            }
        }
    }

    @Test
    fun asymmetricPixelAndThresholdCornersResolveCleanly() {
        val xxxhdpi = Density(4f)
        val asymmetricRounded = RoundedCornerShape(topStart = 64.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(64.dp), 1.dp, xxxhdpi),
            defaultBorders.ringClearance(asymmetricRounded, 1.dp, xxxhdpi),
        )

        val pxCorner = RoundedCornerShape(CornerSize(256f))
        assertEquals(
            defaultBorders.ringClearancePx(RoundedCornerShape(64.dp), 1.dp, xxxhdpi),
            defaultBorders.ringClearancePx(pxCorner, 1.dp, xxxhdpi),
        )

        // Default spacing (16.dp) clears rounded corners up to 40dp and concentric cut corners up to 23dp.
        assertTrue(defaultBorders.ringClearance(RoundedCornerShape(40.dp), 1.dp, xxxhdpi) <= 16.dp)
        assertTrue(defaultBorders.ringClearance(RoundedCornerShape(41.dp), 1.dp, xxxhdpi) > 16.dp)
        assertTrue(defaultBorders.ringClearance(CutCornerShape(23.dp), 1.dp, xxxhdpi) <= 16.dp)
        assertTrue(defaultBorders.ringClearance(CutCornerShape(24.dp), 1.dp, xxxhdpi) > 16.dp)

        // Custom non-concentric cut corner at 32dp needs 21.8536dp -> 22.dp (not the old 22.25dp bug).
        assertEquals(22.dp, defaultBorders.ringClearance(CustomCornerShape(32.dp), 1.dp, Density(1f)))
        assertEquals(22.dp, defaultBorders.ringClearance(CustomCornerShape(32.dp), 1.dp, xxxhdpi))
    }

    @Test
    fun largeAndPercentageCornersClampToBoundsAndResolveWhenFixed() {
        val mdpi = Density(1f)

        // 1000dp rounded corner on a 160dp card clamps to 80dp -> 28dp clearance (56dp total < 160dp).
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(80.dp), 1.dp, mdpi),
            defaultBorders.ringClearance(RoundedCornerShape(1000.dp), 1.dp, mdpi, maxBoundPx = 160f),
        )
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(80.dp), 1.dp, mdpi),
            defaultBorders.ringClearance(RoundedCornerShape(Dp.Infinity), 1.dp, mdpi, maxBoundPx = 160f),
        )
        // 100dp rounded corner on a 200x60dp card clamps to 30dp -> 14dp <= 16dp default spacing.
        assertTrue(defaultBorders.ringClearance(RoundedCornerShape(100.dp), 1.dp, mdpi, maxBoundPx = 60f) <= 16.dp)

        // Percentage corners stay at ring depth when size is unknown, and resolve accurately when fixed.
        assertEquals(6.dp, defaultBorders.ringClearance(CircleShape, 1.dp, mdpi))
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(80.dp), 1.dp, mdpi),
            defaultBorders.ringClearance(CircleShape, 1.dp, mdpi, maxBoundPx = 160f, fixedSize = Size(160f, 160f)),
        )
        assertEquals(
            defaultBorders.ringClearance(CutCornerShape(40.dp), 1.dp, mdpi),
            defaultBorders.ringClearance(
                CutCornerShape(percent = 25),
                1.dp,
                mdpi,
                maxBoundPx = 160f,
                fixedSize = Size(160f, 160f),
            ),
        )
    }

    @Test
    fun unspecifiedNegativeAndInfiniteInputsNeverProduceNanOrOverflow() {
        val mdpi = Density(1f)
        val weirdBorders = listOf(
            RisoBorders(standard = Dp.Unspecified, strong = Dp.Unspecified),
            RisoBorders(standard = (-5).dp, strong = (-3).dp),
            RisoBorders(standard = (-5).dp, strong = 2.dp),
            RisoBorders(standard = Dp.Infinity, strong = Dp.Infinity),
        )
        val weirdOutlineWidths = listOf(Dp.Unspecified, 0.dp, Dp.Hairline, (-4).dp, 4.dp, Dp.Infinity)

        weirdBorders.forEach { borders ->
            weirdOutlineWidths.forEach { outlineWidth ->
                val inset = borders.outlineRingInset(outlineWidth)
                val clearance = borders.ringClearance(RoundedCornerShape(32.dp), outlineWidth, mdpi)
                assertTrue("non-finite inset $inset for $borders / $outlineWidth", inset.value.isFinite() && inset >= 0.dp)
                assertTrue(
                    "non-finite clearance $clearance for $borders / $outlineWidth",
                    clearance.value.isFinite() && clearance >= 0.dp,
                )
            }
        }

        // Negative standard border must not collapse outlineRingInset below a positive borderWidth.
        assertEquals(4.dp, RisoBorders(standard = (-5).dp, strong = 2.dp).outlineRingInset(4.dp))

        // One NaN corner must not poison the remaining valid corners.
        val nanCorner = object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float = Float.NaN
        }
        val mixedShape = RoundedCornerShape(
            topStart = nanCorner,
            topEnd = CornerSize(64.dp),
            bottomEnd = CornerSize(-10f),
            bottomStart = CornerSize(Float.POSITIVE_INFINITY),
        )
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(64.dp), 1.dp, mdpi),
            defaultBorders.ringClearance(mixedShape, 1.dp, mdpi),
        )
    }

    @Test
    fun concentricCutPolygonKeepsBandsFlushHandlesClampingAndMirrorsRtl() {
        val mdpi = Density(1f)
        val size = Size(160f, 160f)

        // Black (offset 4, width 2) inner diagonal x+y and white (offset 5.5, width 1) outer diagonal x+y match.
        val black = concentricCutPolygon(CutCornerShape(32.dp), size, 4f, LayoutDirection.Ltr, mdpi)
        val white = concentricCutPolygon(CutCornerShape(32.dp), size, 5.5f, LayoutDirection.Ltr, mdpi)
        assertEquals(8, black.size)
        assertEquals(8, white.size)
        val blackTopLeftSum = black.minOf { vertex -> vertex.x + vertex.y }
        val whiteTopLeftSum = white.minOf { vertex -> vertex.x + vertex.y }
        val blackInnerSum = blackTopLeftSum + 2f / sqrt(2f)
        val whiteOuterSum = whiteTopLeftSum - 1f / sqrt(2f)
        assertEquals(blackInnerSum, whiteOuterSum, 1e-4f)

        // Full diamond clamps cleanly to 4 vertices without self-intersection or inversion.
        val diamond = concentricCutPolygon(CutCornerShape(percent = 50), size, 10f, LayoutDirection.Ltr, mdpi)
        assertEquals(4, diamond.size)
        assertEquals(10f * sqrt(2f), diamond.minOf { vertex -> vertex.x }, 1e-4f)

        // Oversized offset returns an empty polygon instead of degenerate vertices.
        assertTrue(concentricCutPolygon(CutCornerShape(32.dp), size, 80f, LayoutDirection.Ltr, mdpi).isEmpty())
        assertTrue(concentricCutPolygon(CutCornerShape(32.dp), size, Float.NaN, LayoutDirection.Ltr, mdpi).isEmpty())

        // CutCornerShape mirrors topStart in RTL; AbsoluteCutCornerShape does not.
        val rtlCut = concentricCutPolygon(
            CutCornerShape(topStart = 32.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
            size,
            4f,
            LayoutDirection.Rtl,
            mdpi,
        )
        assertTrue("top-left stays square in RTL", Offset(4f, 4f) in rtlCut)
        assertTrue("top-right is cut in RTL", Offset(156f, 4f) !in rtlCut)

        val rtlAbsolute = concentricCutPolygon(
            AbsoluteCutCornerShape(topLeft = 32.dp, topRight = 0.dp, bottomRight = 0.dp, bottomLeft = 0.dp),
            size,
            4f,
            LayoutDirection.Rtl,
            mdpi,
        )
        assertTrue("top-left stays cut in RTL for AbsoluteCutCornerShape", Offset(4f, 4f) !in rtlAbsolute)
        assertTrue("top-right stays square in RTL for AbsoluteCutCornerShape", Offset(156f, 4f) in rtlAbsolute)
    }

    private class CustomCornerShape(corner: CornerSize) :
        CornerBasedShape(topStart = corner, topEnd = corner, bottomEnd = corner, bottomStart = corner) {
        constructor(size: Dp) : this(CornerSize(size))

        override fun createOutline(
            size: Size,
            topStart: Float,
            topEnd: Float,
            bottomEnd: Float,
            bottomStart: Float,
            layoutDirection: LayoutDirection,
        ): Outline = Outline.Generic(Path())

        override fun copy(
            topStart: CornerSize,
            topEnd: CornerSize,
            bottomEnd: CornerSize,
            bottomStart: CornerSize,
        ): CornerBasedShape = CustomCornerShape(topStart)
    }
}
