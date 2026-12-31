package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// Rows, links and ringSpace near Compose's size limits. IntrinsicSize queries keep real sizes up to the cross-axis
// tier cap and give unbounded content a size that leaves room for padding, spacing, siblings, weights or a second
// axis. Measuring is limited only by the 2^24 - 1 px that a layout can report.
@RunWith(AndroidJUnit4::class)
class RisoIntrinsicLimitsTest {
    @get:Rule
    val composeRule = createComposeRule()

    // The parent adds padding, spacing, siblings and asymmetric weights, and the sum must still fit in Constraints.
    @Test
    fun infiniteIntrinsicWidthLeavesRoomForPaddingSpacingSiblingsAndWeights() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column {
                    sizes.forEach { (tag, size) ->
                        Box(modifier = Modifier.width(200.dp)) {
                            Column(modifier = Modifier.width(size).testTag("padded_$tag")) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                            }
                        }
                        Box(modifier = Modifier.width(200.dp)) {
                            Row(
                                modifier = Modifier.width(size).testTag("weighted_$tag"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RisoCheckboxRow(false, {}, Modifier.weight(0.1f)) { InfiniteIntrinsics() }
                                RisoSwitchRow(false, {}, Modifier.weight(0.9f)) { InfiniteIntrinsics() }
                                Text("x")
                            }
                        }
                        Box(modifier = Modifier.width(200.dp)) {
                            Row(
                                modifier = Modifier.width(size).testTag("unweighted_$tag"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RisoCheckboxRow(false, {}) { InfiniteIntrinsics() }
                                RisoSwitchRow(false, {}) { InfiniteIntrinsics() }
                                Text("x")
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            Column(modifier = Modifier.width(size).testTag("unbounded_$tag")) {
                                RisoCheckboxRow(false, {}) { InfiniteIntrinsics() }
                            }
                        }
                    }
                }
            }
        }

        sizes.forEach { (tag, _) ->
            composeRule.onNodeWithTag("padded_$tag").assertWidthIsEqualTo(200.dp)
            composeRule.onNodeWithTag("weighted_$tag").assertWidthIsEqualTo(200.dp)
            composeRule.onNodeWithTag("unweighted_$tag").assertWidthIsEqualTo(200.dp)
            assertEquals(UNBOUNDED_INTRINSIC_SIZE, node("unbounded_$tag").size.width)
        }
    }

    @Test
    fun infiniteIntrinsicHeightLeavesRoomForPaddingSpacingAndSiblings() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(200.dp)) {
                    sizes.forEach { (tag, size) ->
                        Box(modifier = Modifier.height(100.dp)) {
                            Column(
                                modifier = Modifier.height(size).testTag("column_$tag"),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                                RisoActionRow({}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                                Text("x")
                            }
                        }
                        Column(modifier = Modifier.height(100.dp).verticalScroll(rememberScrollState())) {
                            Column(modifier = Modifier.height(size).testTag("unbounded_$tag")) {
                                RisoCheckboxRow(false, {}) { InfiniteIntrinsics() }
                            }
                            Column(modifier = Modifier.height(size).testTag("unboundedAction_$tag")) {
                                RisoActionRow({}) { InfiniteIntrinsics() }
                            }
                        }
                    }
                }
            }
        }

        sizes.forEach { (tag, _) ->
            composeRule.onNodeWithTag("column_$tag").assertHeightIsEqualTo(100.dp)
            assertEquals(UNBOUNDED_INTRINSIC_SIZE, node("unbounded_$tag").size.height)
            assertEquals(UNBOUNDED_INTRINSIC_SIZE, node("unboundedAction_$tag").size.height)
        }
    }

    // Both IntrinsicSize axes together stay in Compose's 15 + 15 <= 31 bit budget, even with outer padding.
    @Test
    fun dualAxisIntrinsicSizeWithInfiniteChildDoesNotCrash() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        sizes.forEach { (tag, size) ->
                            Column(
                                modifier = Modifier
                                    .width(size)
                                    .height(size)
                                    .testTag("wh_$tag"),
                            ) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                            }
                            Column(
                                modifier = Modifier
                                    .height(size)
                                    .width(size)
                                    .testTag("hw_$tag"),
                            ) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                            }
                            Column(modifier = Modifier.height(size).width(size).testTag("fourRowsCol_$tag")) {
                                repeat(4) { RisoCheckboxRow(false, {}) { InfiniteIntrinsics() } }
                            }
                            Row(modifier = Modifier.width(size).height(size).testTag("fourRowsRow_$tag")) {
                                repeat(4) { RisoCheckboxRow(false, {}) { InfiniteIntrinsics() } }
                            }
                        }
                    }
                }
            }
        }

        val expected = UNBOUNDED_INTRINSIC_SIZE + toPx(8.dp) * 2
        sizes.forEach { (tag, _) ->
            val widthFirst = node("wh_$tag").size
            assertEquals(expected, widthFirst.width)
            assertEquals(expected, widthFirst.height)
            val heightFirst = node("hw_$tag").size
            assertEquals(expected, heightFirst.width)
            assertEquals(expected, heightFirst.height)
            val fourCol = node("fourRowsCol_$tag").size
            assertEquals(UNBOUNDED_INTRINSIC_SIZE, fourCol.width)
            assertEquals(UNBOUNDED_INTRINSIC_SIZE * 4, fourCol.height)
            val fourRow = node("fourRowsRow_$tag").size
            assertEquals(UNBOUNDED_INTRINSIC_SIZE * 4, fourRow.width)
            assertEquals(UNBOUNDED_INTRINSIC_SIZE, fourRow.height)
        }
    }

    // A wide cross axis (> 61,439 px) drops the intrinsic cap into the 13-bit tier (4,095 px) so 18 + 13 <= 31.
    @Test
    fun wideCrossAxisDropsIntrinsicCapInto13BitTier() {
        composeRule.setContent {
            RisoTheme {
                val wideDp = with(LocalDensity.current) { WIDE_CROSS_AXIS.toDp() }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Box(modifier = Modifier.requiredWidth(wideDp)) {
                            Column(modifier = Modifier.height(IntrinsicSize.Max).testTag("wideHeight")) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) { InfiniteIntrinsics() }
                            }
                        }
                    }
                }
            }
        }

        val padding = toPx(8.dp) * 2
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS + padding, node("wideHeight").size.height)
    }

    // Finite sizes within the cap keep their exact size, and a finite minimum never exceeds a finite maximum.
    @Test
    fun finiteIntrinsicSizesWithinCapArePreservedAndMonotonic() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Column(modifier = Modifier.width(IntrinsicSize.Min).testTag("wideMin")) {
                            RisoCheckboxRow(false, {}) {
                                FixedPixels(width = MODERATE_FINITE, height = 10, tag = "minC")
                            }
                        }
                        Column(modifier = Modifier.width(IntrinsicSize.Max).testTag("wideMax")) {
                            RisoCheckboxRow(false, {}) {
                                FixedPixels(width = MODERATE_FINITE, height = 10, tag = "maxC")
                            }
                        }
                        Column(modifier = Modifier.width(IntrinsicSize.Min).testTag("asymmetricMin")) {
                            RisoCheckboxRow(false, {}) {
                                AsymmetricWidthIntrinsics(min = MODERATE_FINITE, max = BEYOND_CONSTRAINTS)
                            }
                        }
                        Column(modifier = Modifier.width(IntrinsicSize.Max).testTag("asymmetricMax")) {
                            RisoCheckboxRow(false, {}) {
                                AsymmetricWidthIntrinsics(min = MODERATE_FINITE, max = BEYOND_CONSTRAINTS)
                            }
                        }
                    }
                    Column(modifier = Modifier.height(100.dp).verticalScroll(rememberScrollState())) {
                        Column(modifier = Modifier.height(IntrinsicSize.Min).testTag("tallMin")) {
                            RisoCheckboxRow(false, {}) {
                                FixedPixels(width = 10, height = MODERATE_FINITE)
                            }
                        }
                        Column(modifier = Modifier.height(IntrinsicSize.Max).testTag("tallMax")) {
                            RisoCheckboxRow(false, {}) {
                                FixedPixels(width = 10, height = MODERATE_FINITE)
                            }
                        }
                    }
                }
            }
        }

        assertEquals(MODERATE_FINITE + rowInsetsPx(), node("wideMin").size.width)
        assertEquals(MODERATE_FINITE, node("minC").size.width)
        assertEquals(MODERATE_FINITE + rowInsetsPx(), node("wideMax").size.width)
        assertEquals(MODERATE_FINITE, node("maxC").size.width)

        val asymmetricMin = node("asymmetricMin").size.width
        val asymmetricMax = node("asymmetricMax").size.width
        assertEquals(MODERATE_FINITE + rowInsetsPx(), asymmetricMin)
        assertEquals(MAX_INTRINSIC_SIZE, asymmetricMax)
        assertTrue("min ($asymmetricMin) must not exceed max ($asymmetricMax)", asymmetricMin <= asymmetricMax)

        assertEquals(MODERATE_FINITE + ringInsetsPx(), node("tallMin").size.height)
        assertEquals(MODERATE_FINITE + ringInsetsPx(), node("tallMax").size.height)
    }

    // Real content within the cross-axis tier cap must not be cut off by IntrinsicSize.Min or Max.
    @Test
    fun representableIntrinsicSizesAreNotCapped() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        sizes.forEach { (tag, size) ->
                            Column(modifier = Modifier.width(size).testTag("wide_$tag")) {
                                RisoCheckboxRow(false, {}) {
                                    FixedPixels(width = WIDE, height = 10, tag = "wideC_$tag")
                                }
                            }
                            Column(modifier = Modifier.height(size).testTag("tall_$tag")) {
                                RisoCheckboxRow(false, {}) {
                                    FixedPixels(width = 10, height = WIDE, tag = "tallC_$tag")
                                }
                            }
                            Column(modifier = Modifier.height(size).testTag("actionTall_$tag")) {
                                RisoActionRow({}) { FixedPixels(width = 10, height = WIDE) }
                            }
                        }
                    }
                }
            }
        }

        val actionVerticalInsets = toPx(RisoThemeDefaults.borders.ringDepth() + RisoThemeDefaults.spacing.small) * 2
        sizes.forEach { (tag, _) ->
            assertEquals(WIDE + rowInsetsPx(), node("wide_$tag").size.width)
            assertEquals(WIDE, node("wideC_$tag").size.width)
            assertEquals(WIDE + ringInsetsPx(), node("tall_$tag").size.height)
            assertEquals(WIDE, node("tallC_$tag").size.height)
            assertEquals(WIDE + actionVerticalInsets, node("actionTall_$tag").size.height)
        }
    }

    // Constraints can hold either side of this content but not both, so the second axis gives way, even with padding
    // near Compose's 13/15/16-bit tier boundaries.
    @Test
    fun dualAxisAndPaddedBoundaryIntrinsicSizesWithLargeRealContentDoNotCrash() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                val density = LocalDensity.current
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        sizes.forEach { (tag, size) ->
                            Column(modifier = Modifier.width(size).height(size).testTag("wh_$tag")) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                    FixedPixels(width = LARGE_SIDE, height = LARGE_SIDE)
                                }
                            }
                            Column(modifier = Modifier.height(size).width(size).testTag("hw_$tag")) {
                                RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                    FixedPixels(width = LARGE_SIDE, height = LARGE_SIDE)
                                }
                            }
                        }
                        // 18-bit content in both dual-axis orders drops the paired axis into the 13-bit tier.
                        Column(
                            modifier = Modifier.width(IntrinsicSize.Max).height(IntrinsicSize.Max).testTag("whWide"),
                        ) {
                            RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                FixedPixels(width = WIDE, height = WIDE)
                            }
                        }
                        Column(
                            modifier = Modifier.height(IntrinsicSize.Max).width(IntrinsicSize.Max).testTag("hwWide"),
                        ) {
                            RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                FixedPixels(width = WIDE, height = WIDE)
                            }
                        }
                        // Outer padding just above each raw Constraints bit cliff (8,190 / 32,766 / 65,534) stays safe.
                        listOf(8_200, 32_770, 65_540).forEach { outerWidth ->
                            Box(modifier = Modifier.requiredWidth(with(density) { outerWidth.toDp() })) {
                                Column(modifier = Modifier.height(IntrinsicSize.Max).testTag("cliff_$outerWidth")) {
                                    RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                        FixedPixels(width = 10, height = WIDE)
                                    }
                                }
                            }
                        }
                        // Dual-axis height-first near the 13-bit and 15-bit cliffs with inner padding stays safe.
                        Column(
                            modifier = Modifier
                                .height(IntrinsicSize.Max)
                                .width(IntrinsicSize.Max)
                                .testTag("dualCliff13"),
                        ) {
                            RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                FixedPixels(width = MAX_INTRINSIC_SIZE, height = 8_174)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .height(IntrinsicSize.Max)
                                .width(IntrinsicSize.Max)
                                .testTag("dualCliff15"),
                        ) {
                            RisoCheckboxRow(false, {}, Modifier.padding(8.dp)) {
                                FixedPixels(width = MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS, height = 32_754)
                            }
                        }
                    }
                }
            }
        }

        val padding = toPx(8.dp) * 2
        sizes.forEach { (tag, _) ->
            val widthFirst = node("wh_$tag").size
            assertEquals(MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS + padding, widthFirst.width)
            assertEquals(MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS + padding, widthFirst.height)
            val heightFirst = node("hw_$tag").size
            assertEquals(MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS + padding, heightFirst.width)
            assertEquals(LARGE_SIDE + ringInsetsPx() + padding, heightFirst.height)
        }
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS + padding, node("whWide").size.width)
        assertEquals(WIDE + ringInsetsPx() + padding, node("whWide").size.height)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS + padding, node("hwWide").size.width)
        assertEquals(WIDE + ringInsetsPx() + padding, node("hwWide").size.height)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS + padding, node("cliff_8200").size.height)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS + padding, node("cliff_32770").size.height)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS + padding, node("cliff_65540").size.height)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS + padding, node("dualCliff13").size.width)
        assertEquals(MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS + padding, node("dualCliff15").size.width)
    }

    // Headroom bands cut an unpadded single child off a tier early so two cross-axis-padded siblings fit exactly.
    @Test
    fun headroomBandsCapSingleChildAndFitTwoCrossAxisPaddedSiblings() {
        val bands = listOf(
            Triple(5_000, 8_200, MAX_INTRINSIC_SIZE_BESIDE_15_BIT_CROSS_AXIS),
            Triple(30_000, 32_770, MAX_INTRINSIC_SIZE_BESIDE_16_BIT_CROSS_AXIS),
            Triple(63_000, 65_540, MAX_INTRINSIC_SIZE_BESIDE_18_BIT_CROSS_AXIS),
        )
        composeRule.setContent {
            RisoTheme {
                val density = LocalDensity.current
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        bands.forEach { (singleWidth, cliffWidth, _) ->
                            Box(modifier = Modifier.requiredWidth(with(density) { singleWidth.toDp() })) {
                                Column(
                                    modifier = Modifier.height(IntrinsicSize.Max).testTag("single_$singleWidth"),
                                ) {
                                    RisoCheckboxRow(false, {}) { FixedPixels(width = 10, height = LARGE_SIDE) }
                                }
                            }
                            Box(modifier = Modifier.requiredWidth(with(density) { cliffWidth.toDp() })) {
                                Column(
                                    modifier = Modifier.height(IntrinsicSize.Max).testTag("twoPadded_$cliffWidth"),
                                ) {
                                    repeat(2) {
                                        RisoCheckboxRow(false, {}, Modifier.padding(horizontal = 8.dp)) {
                                            FixedPixels(width = 10, height = LARGE_SIDE)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        bands.forEach { (singleWidth, cliffWidth, expectedLimit) ->
            assertEquals(expectedLimit, node("single_$singleWidth").size.height)
            assertEquals(expectedLimit * 2, node("twoPadded_$cliffWidth").size.height)
        }
    }

    // The accepted exception: real content keeps its large minimum, while an unbounded maximum stays small enough for
    // siblings, so IntrinsicSize.Max can be the smaller of the two.
    @Test
    fun unboundedMaximumCanBeSmallerThanALargeFiniteMinimum() {
        composeRule.setContent {
            RisoTheme {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max).forEach { (tag, size) ->
                        Column(modifier = Modifier.width(size).testTag(tag)) {
                            RisoCheckboxRow(false, {}) {
                                AsymmetricWidthIntrinsics(min = WIDE, max = Constraints.Infinity)
                            }
                        }
                    }
                }
            }
        }

        assertEquals(WIDE + rowInsetsPx(), node("min").size.width)
        assertEquals(UNBOUNDED_INTRINSIC_SIZE, node("max").size.width)
    }

    // Direct ringSpace tests cover RingSpaceNode's own width cap, Flexible mode, narrow widths and negative padding.
    @Test
    fun directRingSpaceIntrinsicsCoverModesNarrowWidthsAndNegativePadding() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Box(modifier = Modifier.width(200.dp)) {
                        Column(modifier = Modifier.width(IntrinsicSize.Min).testTag("directReservedMinW")) {
                            InfiniteIntrinsics(
                                modifier = Modifier.padding(8.dp).ringSpace(HorizontalRingSpace.Reserved),
                            )
                        }
                    }
                    Box(modifier = Modifier.width(200.dp)) {
                        Column(modifier = Modifier.width(IntrinsicSize.Max).testTag("directFlexibleMaxW")) {
                            InfiniteIntrinsics(
                                modifier = Modifier.padding(8.dp).ringSpace(HorizontalRingSpace.Flexible),
                            )
                        }
                    }
                    Box(modifier = Modifier.width(200.dp).height(100.dp)) {
                        Column(modifier = Modifier.height(IntrinsicSize.Min).testTag("directFlexibleMinH")) {
                            InfiniteIntrinsics(
                                modifier = Modifier.padding(8.dp).ringSpace(HorizontalRingSpace.Flexible),
                            )
                        }
                    }
                    listOf(0.dp to "zero", 2.dp to "narrow").forEach { (width, tag) ->
                        Column(modifier = Modifier.width(width)) {
                            Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("rowMin_$tag")) {
                                RisoCheckboxRow(false, {}) { Text("Item") }
                            }
                            Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("linkMax_$tag")) {
                                RisoLink("Link", {})
                            }
                        }
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("negPaddingIntrinsic")) {
                        Box(modifier = Modifier.ringSpace(verticalPadding = (-10).dp).testTag("negPaddingMeasured")) {
                            FixedPixels(width = 20, height = 14, tag = "negChild")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("directReservedMinW").assertWidthIsEqualTo(200.dp)
        composeRule.onNodeWithTag("directFlexibleMaxW").assertWidthIsEqualTo(200.dp)
        composeRule.onNodeWithTag("directFlexibleMinH").assertHeightIsEqualTo(100.dp)
        listOf("zero", "narrow").forEach { tag ->
            composeRule.onNodeWithTag("rowMin_$tag").assertHeightIsAtLeast(RisoThemeDefaults.layout.minimumTouchTarget)
            composeRule.onNodeWithTag("linkMax_$tag").assertHeightIsAtLeast(RisoThemeDefaults.layout.minimumTouchTarget)
        }
        assertEquals(14, node("negPaddingIntrinsic").size.height)
        assertEquals(14, node("negPaddingMeasured").size.height)
    }

    // Flexible ringSpace adds horizontal ring space to intrinsic width but does not reduce width during height queries.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun flexibleRingSpaceIntrinsicsMatchMeasuredBehavior() {
        val label = "Open settings"
        composeRule.setContent {
            RisoTheme {
                val style = RisoTheme.typography.body
                val natural = rememberTextMeasurer().measure(text = label, style = style)
                val tightWidth = with(LocalDensity.current) { natural.size.width.toDp() + 2.dp }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row { RisoSwitch(false, {}, Modifier.testTag("switchNatural")) }
                    Row(modifier = Modifier.width(IntrinsicSize.Min)) {
                        RisoSwitch(false, {}, Modifier.testTag("switchMinW"))
                    }
                    Row(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoSwitch(false, {}, Modifier.testTag("switchMaxW"))
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        RisoSwitch(false, {}, Modifier.testTag("switchMinH"))
                    }
                    Column(modifier = Modifier.width(tightWidth)) {
                        Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("flexRow")) {
                            Box(modifier = Modifier.ringSpace(HorizontalRingSpace.Flexible)) {
                                Text(label, style = style, modifier = Modifier.testTag("flexText"))
                            }
                        }
                    }
                }
            }
        }

        val switchSize = node("switchNatural").size
        assertEquals(switchSize, node("switchMinW").size)
        assertEquals(switchSize, node("switchMaxW").size)
        assertEquals(switchSize, node("switchMinH").size)
        val flexLayout = textLayout("flexText")
        assertEquals("Flexible must not subtract horizontal ring space during height queries", 1, flexLayout.lineCount)
        assertFalse(flexLayout.didOverflowHeight)
    }

    // Measuring isn't limited to Constraints: 300,000 px and 2^24 - 1 px content keep a non-negative reachable start.
    @Test
    fun contentBeyondConstraintsAndAtLayoutLimitKeepsStartReachable() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    Row(modifier = Modifier.height(100.dp).horizontalScroll(rememberScrollState())) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("wideRow")) {
                            FixedPixels(width = BEYOND_CONSTRAINTS, height = 10, tag = "wide")
                        }
                        RisoActionRow({}, Modifier.testTag("wideActionRow"), markPosition = RisoMarkPosition.End) {
                            FixedPixels(width = BEYOND_CONSTRAINTS, height = 10, tag = "wideAction")
                        }
                    }
                    Row(modifier = Modifier.height(100.dp).horizontalScroll(rememberScrollState())) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("maxLayoutWideRow")) {
                            FixedPixels(width = MAX_LAYOUT_DIMENSION, height = 10, tag = "maxLayoutWide")
                        }
                    }
                    Column(modifier = Modifier.height(100.dp).verticalScroll(rememberScrollState())) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("tallRow")) {
                            FixedPixels(width = 10, height = BEYOND_CONSTRAINTS, tag = "tall")
                        }
                        RisoActionRow({}, Modifier.testTag("tallActionRow"), markPosition = RisoMarkPosition.End) {
                            FixedPixels(width = 10, height = BEYOND_CONSTRAINTS, tag = "tallAction")
                        }
                    }
                    Column(modifier = Modifier.height(100.dp).verticalScroll(rememberScrollState())) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("maxLayoutTallRow")) {
                            FixedPixels(width = 10, height = MAX_LAYOUT_DIMENSION, tag = "maxLayoutTall")
                        }
                    }
                }
            }
        }

        val ring = toPx(RisoThemeDefaults.borders.ringDepth())
        val inset = toPx(RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing))
        val small = toPx(RisoThemeDefaults.spacing.small)
        val wideRow = node("wideRow")
        assertEquals(BEYOND_CONSTRAINTS + rowInsetsPx(), wideRow.size.width)
        val start = (node("wide").positionInRoot.x - wideRow.positionInRoot.x).roundToInt()
        assertEquals("content starts after the row's inset, the checkbox and the gap", rowInsetsPx() - inset, start)

        val wideActionRow = node("wideActionRow")
        val actionStart = (node("wideAction").positionInRoot.x - wideActionRow.positionInRoot.x).roundToInt()
        assertEquals("end-marked action content starts at the row's inset", inset, actionStart)

        val maxLayoutWideRow = node("maxLayoutWideRow")
        assertEquals(MAX_LAYOUT_DIMENSION, maxLayoutWideRow.size.width)
        val maxWideStart = (node("maxLayoutWide").positionInRoot.x - maxLayoutWideRow.positionInRoot.x).roundToInt()
        assertTrue("max-layout content start must remain non-negative ($maxWideStart)", maxWideStart >= 0)

        val tallRow = node("tallRow")
        assertEquals(BEYOND_CONSTRAINTS + ring * 2, tallRow.size.height)
        val top = (node("tall").positionInRoot.y - tallRow.positionInRoot.y).roundToInt()
        assertEquals("content starts below the ring", ring, top)

        val tallActionRow = node("tallActionRow")
        assertEquals(BEYOND_CONSTRAINTS + (ring + small) * 2, tallActionRow.size.height)
        val actionTop = (node("tallAction").positionInRoot.y - tallActionRow.positionInRoot.y).roundToInt()
        assertEquals("action content starts below ring and vertical padding", ring + small, actionTop)

        val maxLayoutTallRow = node("maxLayoutTallRow")
        assertEquals(MAX_LAYOUT_DIMENSION, maxLayoutTallRow.size.height)
        val maxTallTop = (node("maxLayoutTall").positionInRoot.y - maxLayoutTallRow.positionInRoot.y).roundToInt()
        assertTrue("max-layout content top must remain non-negative ($maxTallTop)", maxTallTop >= 0)
    }

    // A parent sizing a link by its intrinsics gives it the size it takes on its own, with the ring space included.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun linkIntrinsicsMatchItsMeasuredSize() {
        val boundaryText = "Open settings"
        composeRule.setContent {
            RisoTheme {
                val style = RisoTheme.typography.body
                val naturalBoundary = rememberTextMeasurer().measure(text = boundaryText, style = style)
                // Fits unwrapped without ring space, but forces a line wrap once horizontal ring insets are reserved.
                val calibratedWidth = with(LocalDensity.current) { naturalBoundary.size.width.toDp() + 2.dp }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row { RisoLink("OK", {}, Modifier.testTag("shortNatural")) }
                    Row(modifier = Modifier.width(IntrinsicSize.Min)) {
                        RisoLink("OK", {}, Modifier.testTag("shortMinWidth"))
                    }
                    Row { RisoLink("Privacy policy", {}, Modifier.testTag("natural")) }
                    Row(modifier = Modifier.width(IntrinsicSize.Min)) {
                        RisoLink("Privacy policy", {}, Modifier.testTag("minWidth"))
                    }
                    Row(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoLink("Privacy policy", {}, Modifier.testTag("maxWidth"))
                    }
                    Column(modifier = Modifier.width(calibratedWidth)) {
                        RisoLink(boundaryText, {}, Modifier.testTag("wrapped"))
                        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                            RisoLink(boundaryText, {}, Modifier.testTag("minHeight"))
                        }
                        Row(modifier = Modifier.height(IntrinsicSize.Max)) {
                            RisoLink(boundaryText, {}, Modifier.testTag("maxHeight"))
                        }
                    }
                    Row(modifier = Modifier.width(calibratedWidth).height(48.dp)) {
                        Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("boundedLink")) {
                            RisoLink(boundaryText, {})
                        }
                    }
                }
            }
        }

        assertEquals(node("shortNatural").size, node("shortMinWidth").size)
        assertEquals(node("natural").size, node("maxWidth").size)
        assertTrue(
            "min width should be narrower than max width",
            node("minWidth").size.width < node("maxWidth").size.width,
        )

        val wrapped = node("wrapped").size
        val wrappedLayout = textLayout("wrapped")
        assertTrue("calibrated width must wrap once ring insets are subtracted", wrappedLayout.lineCount > 1)
        assertFalse("wrapped link overflowed", wrappedLayout.didOverflowHeight)
        assertEquals(wrapped, node("minHeight").size)
        assertEquals(wrapped, node("maxHeight").size)
        assertEquals(wrappedLayout.lineCount, textLayout("minHeight").lineCount)
        assertEquals(wrappedLayout.lineCount, textLayout("maxHeight").lineCount)
        assertFalse(textLayout("minHeight").didOverflowHeight)
        assertFalse(textLayout("maxHeight").didOverflowHeight)
        composeRule.onNodeWithTag("boundedLink").assertHeightIsEqualTo(48.dp)
    }

    private fun node(tag: String): SemanticsNode =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag, useUnmergedTree = false)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("$tag has no text layout", getLayout(layouts))
            }
        return layouts.single()
    }

    private fun toPx(size: Dp): Int = with(composeRule.density) { size.roundToPx() }

    // Everything a checkbox row adds to the width of its content.
    private fun rowInsetsPx(): Int = toPx(RisoThemeDefaults.borders.rowInset(spacing = RisoThemeDefaults.spacing)) * 2 +
        toPx(RisoThemeDefaults.layout.checkboxSize) + toPx(RisoThemeDefaults.spacing.small)

    // The ring space on both sides.
    private fun ringInsetsPx(): Int = toPx(RisoThemeDefaults.borders.ringDepth()) * 2
}

private const val MODERATE_FINITE = 10_000
private const val WIDE = 100_000
private const val LARGE_SIDE = 40_000
private const val WIDE_CROSS_AXIS = 100_000
private const val BEYOND_CONSTRAINTS = 300_000

@Composable
private fun InfiniteIntrinsics(modifier: Modifier = Modifier) {
    Layout(content = {}, modifier = modifier, measurePolicy = InfiniteIntrinsicsMeasurePolicy)
}

@Composable
private fun AsymmetricWidthIntrinsics(min: Int, max: Int) {
    Layout(
        content = {},
        measurePolicy = object : MeasurePolicy {
            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
                layout(
                    width = constraints.constrainWidth(width = 10),
                    height = constraints.constrainHeight(height = 10),
                ) {}

            override fun IntrinsicMeasureScope.minIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>,
                height: Int,
            ): Int = min

            override fun IntrinsicMeasureScope.maxIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>,
                height: Int,
            ): Int = max

            override fun IntrinsicMeasureScope.minIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int,
            ): Int = 10

            override fun IntrinsicMeasureScope.maxIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int,
            ): Int = 10
        },
    )
}

// Reports the same size to intrinsic queries and to measuring, whatever the constraints.
@Composable
private fun FixedPixels(width: Int, height: Int, tag: String? = null) {
    Layout(
        content = {},
        modifier = if (tag == null) Modifier else Modifier.testTag(tag),
    ) { _, _ -> layout(width = width, height = height) {} }
}

private object InfiniteIntrinsicsMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        layout(width = constraints.constrainWidth(width = 10), height = constraints.constrainHeight(height = 10)) {}

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        Constraints.Infinity

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        Constraints.Infinity
}
