package me.haroldmartin.riso

import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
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

    // Compose scales the two corners on the start side together, and the two on the end side, and only when they add up
    // to more than the smallest dimension.
    @Test
    fun cornersShrinkOnlyWithTheOtherCornerOnTheirSide() {
        val mdpi = Density(1f)
        fun clearance(shape: CornerBasedShape, boundPx: Float = 60f) =
            defaultBorders.ringClearance(shape, 1.dp, mdpi, maxBoundPx = boundPx)

        // Alone on its side, a 60dp corner on a 60dp card stays whole: 60 - (60 - 6) * 0.7071 = 21.8.
        val whole = defaultBorders.ringClearance(RoundedCornerShape(60.dp), 1.dp, mdpi)
        assertEquals(22.dp, whole)
        listOf(
            RoundedCornerShape(topStart = 60.dp),
            RoundedCornerShape(topEnd = 60.dp),
            RoundedCornerShape(bottomEnd = 60.dp),
            RoundedCornerShape(bottomStart = 60.dp),
            RoundedCornerShape(topStart = 60.dp, topEnd = 60.dp),
            RoundedCornerShape(topStart = 60.dp, bottomEnd = 60.dp),
            RoundedCornerShape(topStart = 200.dp),
            RoundedCornerShape(topStart = Dp.Infinity),
            AbsoluteRoundedCornerShape(topLeft = 60.dp),
        ).forEach { shape -> assertEquals("$shape", whole, clearance(shape)) }

        // Sharing a side, corners shrink in proportion: 60 and 60 become 30 each, 90 and 30 become 45 and 15.
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(30.dp), 1.dp, mdpi),
            clearance(RoundedCornerShape(topStart = 60.dp, bottomStart = 60.dp)),
        )
        assertEquals(
            defaultBorders.ringClearance(RoundedCornerShape(45.dp), 1.dp, mdpi),
            clearance(RoundedCornerShape(topStart = 90.dp, bottomStart = 30.dp)),
        )

        // Percentages follow the same rule once the size is known.
        assertEquals(
            whole,
            defaultBorders.ringClearance(
                RoundedCornerShape(topStartPercent = 100),
                1.dp,
                mdpi,
                maxBoundPx = 60f,
                fixedSize = Size(200f, 60f),
            ),
        )

        // Asymmetric cut corners follow the same rule: a lone 100dp cut on a 160dp square stays 100dp (55dp pad),
        // while a shared side shrinks in proportion (120 and 60 within 120 become 80 and 40).
        assertEquals(55.dp, clearance(CutCornerShape(topStart = 100.dp), boundPx = 160f))
        assertEquals(
            defaultBorders.ringClearance(CutCornerShape(80.dp), 1.dp, mdpi),
            clearance(CutCornerShape(topStart = 120.dp, bottomStart = 60.dp), boundPx = 120f),
        )
    }

    // Even padding can't clear one cut corner as tall as the card without covering all of its content.
    @Test
    fun oneHugeCutCornerLeavesRoomForContent() {
        val mdpi = Density(1f)
        listOf(48f, 60f, 160f).forEach { boundPx ->
            listOf(CutCornerShape(topStart = 1000.dp), CustomCornerShape(CornerSize(1000.dp), others = ZeroCornerSize))
                .forEach { shape ->
                    val clearance = defaultBorders.ringClearancePx(shape, 1.dp, mdpi, maxBoundPx = boundPx)
                    val evenCorners = defaultBorders.ringClearancePx(CutCornerShape(1000.dp), 1.dp, mdpi, boundPx)
                    assertTrue("$shape at $boundPx pads $clearance", clearance >= evenCorners)
                    assertTrue("$shape at $boundPx leaves no content", boundPx - clearance * 2 >= boundPx / 5)
                }
        }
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

        // Negative, NaN, zero, and infinite bounds never produce NaN, collapse below ring depth, or overflow.
        val depth = defaultBorders.ringClearance(RoundedCornerShape(0.dp), 1.dp, mdpi)
        listOf(-10f, 0f, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY).forEach { bound ->
            listOf(
                RoundedCornerShape(0.dp),
                RoundedCornerShape(32.dp),
                RoundedCornerShape(topStart = 32.dp),
                RoundedCornerShape(Dp.Infinity),
            ).forEach { shape ->
                val clearance = defaultBorders.ringClearance(shape, 1.dp, mdpi, maxBoundPx = bound)
                val expected = if (bound == Float.POSITIVE_INFINITY && shape != RoundedCornerShape(Dp.Infinity)) {
                    defaultBorders.ringClearance(shape, 1.dp, mdpi)
                } else {
                    depth
                }
                assertEquals("$shape at bound $bound", expected, clearance)
            }
        }
    }

    @Test
    fun ringSideClearanceMatchesExactGeometryAtVerticalPadding() {
        val mdpi = Density(1f)
        // CircleShape at 48dp tall (r = 24, depth = 6) with 8dp vertical padding: 24 - sqrt(18^2 - 16^2) = 15.75 -> 16.
        assertEquals(
            16,
            defaultBorders.ringSideClearancePx(
                shape = CircleShape,
                outlineWidth = 2.dp,
                density = mdpi,
                heightPx = 48f,
                verticalPaddingPx = 8f,
            ),
        )
        // CutCornerShape(50%) at 48dp tall (c = 24, depth = 6) with 8dp vertical padding: 24 + 6*sqrt(2) - 8 = 24.49 -> 25.
        assertEquals(
            25,
            defaultBorders.ringSideClearancePx(
                shape = CutCornerShape(percent = 50),
                outlineWidth = 2.dp,
                density = mdpi,
                heightPx = 48f,
                verticalPaddingPx = 8f,
            ),
        )
        // Non-finite inputs fall back cleanly to ring depth without NaN or overflow.
        val depth = defaultBorders.ringClearancePx(RoundedCornerShape(0.dp), 2.dp, mdpi)
        listOf(-10f, 0f, Float.NaN, Float.POSITIVE_INFINITY).forEach { height ->
            assertEquals(
                depth,
                defaultBorders.ringSideClearancePx(
                    shape = CircleShape,
                    outlineWidth = 2.dp,
                    density = mdpi,
                    heightPx = height,
                    verticalPaddingPx = Float.NaN,
                ),
            )
        }
    }

    private class CustomCornerShape(corner: CornerSize, others: CornerSize = corner) :
        CornerBasedShape(topStart = corner, topEnd = others, bottomEnd = others, bottomStart = others) {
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
