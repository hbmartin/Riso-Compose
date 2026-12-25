package me.haroldmartin.riso

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Taller than a field with a label, an input box and its supporting text.
private val TALL_FIELD = 160.dp

private val largeCorners = mapOf(
    "cut percent" to CutCornerShape(percent = 50),
    "cut fixed" to CutCornerShape(24.dp),
    "round percent" to CircleShape,
    "round fixed" to RoundedCornerShape(24.dp),
)
private const val LONG_SUPPORTING_TEXT = "Count every printed page, the covers included"
private const val LONG_LINE_LENGTH = 1_200

// About 18,000px of text at xxhdpi, taller than the size reported for content that has no intrinsic size.
private const val LONG_NOTE_LINES = 250

// Lines of supporting text at 20sp, 80px each at xxxhdpi: taller than Constraints can hold beside a narrow width.
private const val LONG_SUPPORTING_LINES = 3_500

// The tallest height Constraints can hold beside a width of at most 8,190px. Constraints stores each size plus one and
// keeps zero for Infinity, so 13 bits hold widths up to 8,190px and the other 18 hold heights up to 262,142px.
private const val TALLEST_BESIDE_A_NARROW_WIDTH = 262_142

@RunWith(AndroidJUnit4::class)
class RisoTextFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun focusedEditReplacesTheSelectionAfterTheLabelChanges() {
        val label = mutableStateOf("Page")
        val selection = TextRange(1, 3)
        val state = TextFieldState(initialText = "1234", initialSelection = selection)
        composeRule.setContent {
            RisoTheme {
                RisoTextField(state = state, label = label.value, modifier = Modifier.testTag("field"))
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.requestFocus().assertIsFocused()
        composeRule.runOnIdle { label.value = "Chapter" }
        field.assertIsFocused()
        composeRule.runOnIdle { assertEquals(selection, state.selection) }
        field.performTextInput("5")
        composeRule.runOnIdle { assertEquals("154", state.text.toString()) }
    }

    @Test
    fun textFieldEditsStateAndAnnouncesError() {
        val state = TextFieldState("b3")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = state,
                    label = "Rule",
                    isError = true,
                    supportingText = "Invalid rule",
                )
            }
        }

        composeRule.onNodeWithText("b3").performTextReplacement("b36/s23")
        composeRule.runOnIdle { assertEquals("b36/s23", state.text.toString()) }
        composeRule.onNode(
            hasSetTextAction() and
                hasText("Rule") and
                SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid rule"),
        ).assertExists()
    }

    @Test
    fun textFieldErrorWithoutSupportingTextUsesGenericMessage() {
        composeRule.setContent {
            RisoTheme {
                RisoTextField(state = TextFieldState("b3"), label = "Rule", isError = true)
            }
        }

        composeRule.onNode(
            hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid input"),
        ).assertExists()
    }

    // A caller's height applies to the whole field. Whether the field is exactly or at least 160dp tall, the supporting
    // text stays right below the input box, at its full height.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun supportingTextStaysBelowTheBoxInATallField() {
        val supportingText = "Count every printed page"
        composeRule.setContent {
            RisoTheme {
                Row {
                    listOf(
                        "plain" to Modifier,
                        "exact" to Modifier.height(TALL_FIELD),
                        "minimum" to Modifier.heightIn(min = TALL_FIELD),
                    ).forEach { (tag, height) ->
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Page count",
                            supportingText = supportingText,
                            modifier = Modifier.weight(1f).then(height).testTag(tag),
                        )
                    }
                }
            }
        }

        val plain = supportingTextBounds(tag = "plain", supportingText = supportingText)
        listOf("exact", "minimum").forEach { tag ->
            val bounds = supportingTextBounds(tag = tag, supportingText = supportingText)
            assertEquals("$tag field's supporting text top", plain.top, bounds.top)
            assertEquals("$tag field's supporting text height", plain.height, bounds.height)
        }
    }

    // A field's supporting text, from the field's top.
    private fun supportingTextBounds(tag: String, supportingText: String): IntRect {
        val field = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val text = composeRule
            .onNode(hasText(supportingText) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
            .fetchSemanticsNode()
        return text.boundsInRoot.translate(-field.boundsInRoot.topLeft).roundToIntRect()
    }

    // A field asked for its widest size never measures itself to answer, so a long line can't make it build constraints
    // too large to hold. The form then fits it to the viewport.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldWithIntrinsicWidthLaysOutInAScrollingForm() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("form")) {
                    RisoTextField(
                        state = rememberTextFieldState(initialText = "Pages ".repeat(LONG_LINE_LENGTH / 6)),
                        label = "Notes",
                        supportingText = "Optional",
                        modifier = Modifier.width(IntrinsicSize.Max).testTag("field"),
                    )
                }
            }
        }

        val formWidth = composeRule.onNodeWithTag("form").fetchSemanticsNode().size.width
        val field = composeRule.onNodeWithTag("field").assertIsDisplayed().fetchSemanticsNode()
        assertEquals("field width", formWidth, field.size.width)
        // The long line wraps into a tall input box, so the supporting text is below the viewport.
        composeRule.onNodeWithText("Optional", useUnmergedTree = true).assertExists()
    }

    // A row sized by its children's intrinsic height gives a field the height it takes on its own, its label and
    // wrapped supporting text included, so a rule beside it spans the whole field.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldReportsItsHeightToRowsSizedByIntrinsics() {
        val sized = listOf("min" to Modifier.height(IntrinsicSize.Min), "max" to Modifier.height(IntrinsicSize.Max))
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(200.dp)) {
                    (sized + ("plain" to Modifier)).forEach { (tag, rowHeight) ->
                        Row(modifier = rowHeight) {
                            RisoTextField(
                                state = rememberTextFieldState(),
                                label = "Notes",
                                supportingText = LONG_SUPPORTING_TEXT,
                                modifier = Modifier.weight(1f).testTag(tag),
                            )
                            // The plain row has no height to fill, so its rule only keeps the field's width the same.
                            val rule = Modifier.width(4.dp).testTag("$tag rule")
                            Box(modifier = if (tag == "plain") rule else rule.fillMaxHeight())
                        }
                    }
                }
            }
        }

        val plain = composeRule.onNodeWithTag("plain").fetchSemanticsNode().size.height
        sized.forEach { (tag, _) ->
            val field = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.height
            val rule = composeRule.onNodeWithTag("$tag rule").fetchSemanticsNode().size.height
            assertEquals("$tag row's field height", plain, field)
            assertEquals("$tag row's rule height", plain, rule)
        }
        (sized.map { (tag, _) -> tag } + "plain").forEach { tag ->
            val layout = supportingTextLayout(tag = tag, supportingText = LONG_SUPPORTING_TEXT)
            assertTrue("$tag row's supporting text fits on one line", layout.lineCount > 1)
            assertFalse("$tag row's supporting text overflows its height", layout.didOverflowHeight)
        }
    }

    // A field's supporting text's layout.
    private fun supportingTextLayout(tag: String, supportingText: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNode(hasText(supportingText) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("$tag field's supporting text has no layout", getLayout(layouts))
            }
        return layouts.single()
    }

    // A field at its narrowest width is as wide as its widest part, here the supporting text's widest word, so the
    // supporting text wraps between words.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldAtItsNarrowestWidthWrapsBetweenWords() {
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = rememberTextFieldState(),
                    label = "Notes",
                    supportingText = LONG_SUPPORTING_TEXT,
                    modifier = Modifier.width(IntrinsicSize.Min).testTag("field"),
                )
            }
        }

        val layout = supportingTextLayout(tag = "field", supportingText = LONG_SUPPORTING_TEXT)
        val widestWord = ceil(layout.multiParagraph.intrinsics.minIntrinsicWidth).toInt()
        assertEquals("field width", widestWord, composeRule.onNodeWithTag("field").fetchSemanticsNode().size.width)
        val lines = List(layout.lineCount) { line ->
            LONG_SUPPORTING_TEXT.substring(layout.getLineStart(line), layout.getLineEnd(line)).trim()
        }
        assertTrue("supporting text fits on one line", lines.size > 1)
        val words = lines.flatMap { line -> line.split(" ") }
        assertEquals("words on the supporting text's lines", LONG_SUPPORTING_TEXT.split(" "), words)
    }

    // In a scrolling form, the supporting text is measured without a bound, so a very long one can't make the field
    // build constraints too large to hold. It still starts right below the input box.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun textFieldWithAVeryLongSupportingTextLaysOutInAScrollingForm() {
        val longText = List(LONG_SUPPORTING_LINES) { line -> "Line $line" }.joinToString(separator = "\n")
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row {
                        listOf("short" to "Optional", "long" to longText).forEach { (tag, supportingText) ->
                            RisoTextField(
                                state = rememberTextFieldState(),
                                label = "Notes",
                                supportingText = supportingText,
                                modifier = Modifier.weight(1f).testTag(tag),
                            )
                        }
                    }
                }
            }
        }

        val longHeight = composeRule.onNodeWithText(longText, useUnmergedTree = true).fetchSemanticsNode().size.height
        assertTrue("supporting text is only ${longHeight}px tall", longHeight > TALLEST_BESIDE_A_NARROW_WIDTH)
        val short = supportingTextBounds(tag = "short", supportingText = "Optional")
        val long = supportingTextBounds(tag = "long", supportingText = longText)
        assertEquals("long supporting text top", short.top, long.top)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun intrinsicWidthWithTallInput() = checkTallField(isHelper = false, width = IntrinsicSize.Max)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun intrinsicWidthWithTallHelper() = checkTallField(isHelper = true, width = IntrinsicSize.Max)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun minimumIntrinsicWidthWithTallHelper() = checkTallField(isHelper = true, width = IntrinsicSize.Min)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun intrinsicRowWithTallInput() = checkTallField(isHelper = false, rowHeight = IntrinsicSize.Min)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun intrinsicRowWithTallHelper() = checkTallField(isHelper = true, rowHeight = IntrinsicSize.Max)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun intrinsicColumnWithTallFieldPaddingAndSiblingDoesNotCrash() {
        val longText = List(LONG_SUPPORTING_LINES) { line -> "Line $line" }.joinToString(separator = "\n")
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        composeRule.setContent {
            RisoTheme {
                Column {
                    sizes.forEach { (tag, size) ->
                        Box(modifier = Modifier.height(200.dp)) {
                            Column(modifier = Modifier.height(size).testTag("paddedField_$tag")) {
                                RisoTextField(
                                    state = rememberTextFieldState(initialText = longText),
                                    label = "Notes",
                                    modifier = Modifier.padding(8.dp),
                                )
                                Text("Submit")
                            }
                        }
                    }
                }
            }
        }

        sizes.forEach { (tag, _) ->
            val height = composeRule.onNodeWithTag("paddedField_$tag").fetchSemanticsNode().size.height
            assertTrue("expected non-empty padded column ($tag)", height > 0)
        }
    }

    // A parent sized to a long note must leave the note and the control below it their full height.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxhdpi")
    fun intrinsicColumnKeepsALongFieldAndTheControlBelowIt() {
        val note = List(LONG_NOTE_LINES) { line -> "Line $line" }.joinToString(separator = "\n")
        val forms = listOf(
            "natural" to Modifier,
            "min" to Modifier.height(IntrinsicSize.Min),
            "max" to Modifier.height(IntrinsicSize.Max),
        )
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    forms.forEach { (tag, modifier) ->
                        Column(modifier = modifier) {
                            RisoTextField(
                                state = rememberTextFieldState(initialText = note),
                                label = "Notes",
                                supportingText = "Optional",
                                modifier = Modifier.testTag("field_$tag"),
                            )
                            Box(modifier = Modifier.size(48.dp).testTag("control_$tag"))
                        }
                    }
                }
            }
        }

        fun size(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
        val field = size("field_natural")
        val control = size("control_natural")
        assertTrue("the note is only ${field.height}px tall", field.height > UNBOUNDED_INTRINSIC_SIZE)
        listOf("min", "max").forEach { tag ->
            assertEquals("field ($tag)", field, size("field_$tag"))
            assertEquals("control below the field ($tag)", control, size("control_$tag"))
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun intrinsicWidthWithVeryWideSingleLineFieldAndPaddingDoesNotCrash() {
        val veryWideLine = "W".repeat(LONG_LINE_LENGTH * 20)
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.width(200.dp)) {
                    Column(modifier = Modifier.width(IntrinsicSize.Max).testTag("wideField")) {
                        RisoTextField(
                            state = rememberTextFieldState(initialText = veryWideLine),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }

        assertTrue(composeRule.onNodeWithTag("wideField").fetchSemanticsNode().size.width > 0)
    }

    // A wide single-line field above the unbounded sentinel keeps its natural width under IntrinsicSize.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxhdpi")
    fun intrinsicRowKeepsAWideSingleLineFieldWhole() {
        val wideLine = "W".repeat(LONG_LINE_LENGTH)
        val forms = listOf(
            "natural" to Modifier,
            "min" to Modifier.width(IntrinsicSize.Min),
            "max" to Modifier.width(IntrinsicSize.Max),
        )
        composeRule.setContent {
            RisoTheme {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    forms.forEach { (tag, modifier) ->
                        Column(modifier = modifier) {
                            RisoTextField(
                                state = rememberTextFieldState(initialText = wideLine),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                modifier = Modifier.testTag("wide_$tag"),
                            )
                        }
                    }
                }
            }
        }

        fun size(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
        val natural = size("wide_natural")
        assertTrue("wide line is only ${natural.width}px wide", natural.width > UNBOUNDED_INTRINSIC_SIZE)
        assertTrue("wide line exceeds finite limit (${natural.width}px)", natural.width < MAX_INTRINSIC_SIZE)
        listOf("min", "max").forEach { tag ->
            assertEquals("field ($tag)", natural, size("wide_$tag"))
        }
    }

    private fun checkTallField(
        isHelper: Boolean,
        width: IntrinsicSize = IntrinsicSize.Max,
        rowHeight: IntrinsicSize? = null,
    ) {
        val longText = List(LONG_SUPPORTING_LINES) { line -> "Line $line" }.joinToString(separator = "\n")
        composeRule.setContent {
            RisoTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val field: @Composable (Modifier) -> Unit = { modifier ->
                        RisoTextField(
                            state = rememberTextFieldState(initialText = if (isHelper) "Short" else longText),
                            label = "Notes",
                            supportingText = if (isHelper) longText else "Optional",
                            modifier = modifier.testTag("field"),
                        )
                    }
                    if (rowHeight == null) {
                        field(Modifier.width(width))
                    } else {
                        Row(Modifier.height(rowHeight)) { field(Modifier) }
                    }
                }
            }
        }

        val size = composeRule.onNodeWithTag("field").fetchSemanticsNode().size
        assertTrue("empty field", size.width > 0 && size.height > 0)
        if (rowHeight == null) {
            // An intrinsic width query must not cap the field's actual height in a scrolling form.
            assertTrue("field was clipped", size.height > TALLEST_BESIDE_A_NARROW_WIDTH)
        } else {
            assertEquals("height capped for IntrinsicSize headroom", MAX_INTRINSIC_SIZE, size.height)
        }
    }

    // An input can grow taller than Constraints can hold beside the field's width. The supporting text still starts
    // below it, and the field is as tall as both, so a form scrolls to the field's end.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun textFieldWithAVeryTallInputKeepsItsHelperBelowIt() {
        val longText = List(LONG_SUPPORTING_LINES) { line -> "Line $line" }.joinToString(separator = "\n")
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    RisoTextField(
                        state = rememberTextFieldState(initialText = longText),
                        label = "Notes",
                        supportingText = "Optional",
                        modifier = Modifier.testTag("field"),
                    )
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNode(hasSetTextAction(), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue("input has no layout", getLayout(layouts))
            }
        val inputHeight = layouts.single().size.height
        assertTrue("input is only ${inputHeight}px tall", inputHeight > TALLEST_BESIDE_A_NARROW_WIDTH)
        // Positions and sizes from layout, which the viewport doesn't clip.
        val field = composeRule.onNodeWithTag("field", useUnmergedTree = true).fetchSemanticsNode()
        val supporting = composeRule
            .onNode(hasText("Optional") and hasAnyAncestor(hasTestTag("field")), useUnmergedTree = true)
            .fetchSemanticsNode()
        val supportingTop = (supporting.positionInRoot - field.positionInRoot).y.roundToInt()
        assertTrue("supporting text starts at ${supportingTop}px, in the input", supportingTop >= inputHeight)
        assertEquals("field height", supportingTop + supporting.size.height, field.size.height)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun textFieldClearsFocusRingInsideLargeCutCorners() = checkLargeCornerClearance(CutCornerShape(12.dp))

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "xxxhdpi")
    fun textFieldClearsFocusRingInsideLargeRoundedCorners() = checkLargeCornerClearance(RoundedCornerShape(24.dp))

    // A pill's corners are only as large as the box is tall, however much height the form could give it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun pillFieldsStayAtTheMinimumTouchTarget() {
        val shapes = listOf("fixed" to RoundedCornerShape(100.dp), "percentage" to CircleShape)
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                shapes.forEach { (name, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(400.dp).testTag("$name plain"),
                        )
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(400.dp).testTag("$name single line"),
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                        Row(modifier = Modifier.width(400.dp).height(IntrinsicSize.Min)) {
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.weight(1f).testTag("$name intrinsic"),
                            )
                            Box(modifier = Modifier.width(4.dp).fillMaxHeight().testTag("$name rule"))
                        }
                    }
                }
            }
        }

        val expected = with(composeRule.density) { 48.dp.roundToPx() }
        shapes.forEach { (name, _) ->
            listOf("plain", "single line", "intrinsic", "rule").forEach { kind ->
                val height = composeRule.onNodeWithTag("$name $kind").fetchSemanticsNode().size.height
                assertEquals("$name $kind height", expected, height)
            }
        }
    }

    // Percentage corners do not apply to RisoTextField's wrap-height box, so its intrinsic height matches its measured
    // height inside IntrinsicSize.Min rows without leaving dead space below multiline or wide single-line text.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun percentageCornerFieldsMatchIntrinsicRowHeight() {
        val shapes = listOf("circle" to CircleShape, "one cut" to CutCornerShape(topStartPercent = 100))
        val cases = listOf(
            "wide" to "Count every printed page in the entire chapter",
            "multiline" to "Line 0\nLine 1\nLine 2\nLine 3",
        )
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                shapes.forEach { (shapeName, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        cases.forEach { (caseName, text) ->
                            Row(modifier = Modifier.width(400.dp).height(IntrinsicSize.Min)) {
                                RisoTextField(
                                    state = rememberTextFieldState(text),
                                    modifier = Modifier.weight(1f).testTag("$shapeName $caseName field"),
                                )
                                Box(modifier = Modifier.width(4.dp).fillMaxHeight().testTag("$shapeName $caseName rule"))
                            }
                        }
                    }
                }
            }
        }

        shapes.forEach { (shapeName, _) ->
            cases.forEach { (caseName, _) ->
                val field = composeRule.onNodeWithTag("$shapeName $caseName field")
                val rule = composeRule.onNodeWithTag("$shapeName $caseName rule")
                val layouts = mutableListOf<TextLayoutResult>()
                field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    assertTrue(getLayout(layouts))
                }
                assertFalse("$shapeName $caseName overflows", layouts.single().didOverflowHeight)
                assertEquals(
                    "$shapeName $caseName row height matches field",
                    field.fetchSemanticsNode().size.height,
                    rule.fetchSemanticsNode().size.height,
                )
            }
        }
    }

    // A one-line pill is as tall as the minimum touch target, whether its form caps it there or it wraps its text. Its
    // caret is as tall as the line and starts at the text's corner, so the ring has to clear that corner.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun oneLinePercentagePillFieldClearsItsRing() {
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(control = CircleShape)) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).height(48.dp).testTag("capped"),
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).testTag("wrapping"),
                    )
                    Row(modifier = Modifier.width(400.dp).height(IntrinsicSize.Min)) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.weight(1f).testTag("intrinsic"),
                        )
                    }
                }
            }
        }

        val ringPx = with(composeRule.density) {
            val borders = RisoThemeDefaults.borders
            (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx()
        }
        listOf("capped", "wrapping", "intrinsic").forEach { kind ->
            val field = composeRule.onNodeWithTag(kind)
            val text = textLayout(kind).size
            val box = field.fetchSemanticsNode().size
            assertEquals("$kind height", with(composeRule.density) { 48.dp.roundToPx() }, box.height)
            // The text is centered in the box, and the ring's inner edge is an arc around the pill's own center.
            val radius = box.height / 2f
            val fromArcCenter = hypot(radius - (box.width - text.width) / 2f, text.height / 2f)
            assertTrue("$kind text reaches the ring: $text in $box", fromArcCenter <= radius - ringPx)
        }
    }

    // One-line percentage cut corners and scaled one-line pills also keep the text corners clear of the focus ring.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun oneLinePercentageCutAndScaledPillFieldsClearTheirRing() {
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                RisoTheme(shapes = RisoShapes(control = CutCornerShape(percent = 50))) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).testTag("cut"),
                    )
                }
                listOf(1.25f, 2f).forEach { fontScale ->
                    val density = Density(density = LocalDensity.current.density, fontScale = fontScale)
                    CompositionLocalProvider(LocalDensity provides density) {
                        RisoTheme(shapes = RisoShapes(control = CircleShape)) {
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.width(400.dp).testTag("pill $fontScale"),
                            )
                        }
                    }
                }
            }
        }

        val ringPx = with(composeRule.density) {
            val borders = RisoThemeDefaults.borders
            (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx()
        }
        val cutText = textLayout("cut").size
        val cutBox = composeRule.onNodeWithTag("cut").fetchSemanticsNode().size
        val cutX = (cutBox.width - cutText.width) / 2f
        val cutY = (cutBox.height - cutText.height) / 2f
        val cutCorner = cutBox.height / 2f
        assertTrue(
            "cut text reaches the ring: x=$cutX y=$cutY in $cutBox",
            cutX + cutY >= cutCorner + ringPx * sqrt(2f),
        )

        listOf(1.25f, 2f).forEach { fontScale ->
            val tag = "pill $fontScale"
            val text = textLayout(tag).size
            val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
            val radius = box.height / 2f
            val fromArcCenter = hypot(radius - (box.width - text.width) / 2f, text.height / 2f)
            assertTrue("$tag text reaches the ring: $text in $box", fromArcCenter <= radius - ringPx)
        }
    }

    // Heavy borders make the box taller than its text and the regular padding, and so its percentage corners larger. A
    // line's height also depends on the font when the style doesn't set one, on whether the style trims it, and on
    // Android's font scaling, which enlarges a line height less than the font size it goes with.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun oneLinePercentageFieldsClearTheirRingAtTheHeightTheyGet() {
        val untrimmed = RisoThemeDefaults.typography.body.copy(
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
        )
        val trimmedTallLine = RisoThemeDefaults.typography.body.copy(
            lineHeight = 40.sp,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
        )
        val cases = listOf(
            OneLineCase(name = "heavy borders", borders = RisoBorders(standard = 4.dp, strong = 6.dp)),
            OneLineCase(name = "no line height", body = TextStyle(fontSize = 32.sp)),
            OneLineCase(name = "untrimmed at 1.5x", body = untrimmed, fontScale = 1.5f),
            OneLineCase(name = "untrimmed at 2x", body = untrimmed, fontScale = 2f),
            OneLineCase(name = "empty trimmed line", body = trimmedTallLine, text = ""),
        )
        val shapes = mapOf("pill" to CircleShape, "cut" to CutCornerShape(percent = 50))
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                cases.forEach { case ->
                    // Unlike a Density made from numbers, a context's scales large text less than small text.
                    val configuration = Configuration(LocalConfiguration.current).apply { fontScale = case.fontScale }
                    val density = Density(LocalContext.current.createConfigurationContext(configuration))
                    CompositionLocalProvider(LocalDensity provides density) {
                        shapes.forEach { (shapeName, shape) ->
                            RisoTheme(
                                typography = RisoTypography(body = case.body),
                                borders = case.borders,
                                shapes = RisoShapes(control = shape),
                            ) {
                                RisoTextField(
                                    state = rememberTextFieldState(case.text),
                                    modifier = Modifier.width(400.dp).testTag("$shapeName ${case.name}"),
                                )
                            }
                        }
                    }
                }
            }
        }

        cases.forEach { case ->
            val ringPx = with(composeRule.density) {
                (case.borders.outlineRingInset(case.borders.strong) + case.borders.ringDepth()).toPx()
            }
            shapes.keys.forEach { shapeName ->
                val tag = "$shapeName ${case.name}"
                val text = textLayout(tag).size
                val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
                val corner = box.height / 2f
                val x = (box.width - text.width) / 2f
                val y = (box.height - text.height) / 2f
                val isClear = if (shapeName == "pill") {
                    x >= ringPx && y >= ringPx &&
                        hypot((corner - x).coerceAtLeast(0f), text.height / 2f) <= corner - ringPx
                } else {
                    x + y >= corner + ringPx * sqrt(2f)
                }
                assertTrue("$tag text reaches the ring: $text, $x from the side of $box", isClear)
            }
        }
    }

    // When the circular error glyph is tall enough relative to one line of body text to approach a 45-degree cut
    // corner, percentage-corner fields widen their sides to keep the glyph clear of the focus ring, and revert to the
    // text-only clearance when narrow enough to hide the glyph.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun errorGlyphTallerThanTextClearsTheRingInPercentageCornerFields() {
        val smallBody = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val cases = listOf(
            GlyphClearanceCase(name = "small body tall glyph", body = smallBody, glyphSize = 40.dp),
            GlyphClearanceCase(name = "tall glyph", glyphSize = 56.dp),
            GlyphClearanceCase(
                name = "tall glyph heavy borders",
                glyphSize = 56.dp,
                borders = RisoBorders(standard = 4.dp, strong = 6.dp),
            ),
        )
        val shapes = mapOf("pill" to CircleShape, "cut" to CutCornerShape(percent = 50))
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                cases.forEach { case ->
                    shapes.forEach { (shapeName, shape) ->
                        RisoTheme(
                            typography = RisoTypography(body = case.body),
                            borders = case.borders,
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = case.glyphSize),
                        ) {
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.width(400.dp).testTag("$shapeName ${case.name}"),
                                isError = true,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                shapes.forEach { (shapeName, shape) ->
                    RisoTheme(
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = 56.dp),
                    ) {
                        listOf(true, false).forEach { show ->
                            RisoTextField(
                                state = rememberTextFieldState("7"),
                                modifier = Modifier.width(64.dp).testTag("hidden $shapeName $show"),
                                isError = true,
                                showErrorGlyph = show,
                                showFallbackError = false,
                            )
                        }
                    }
                }
            }
        }

        cases.forEach { case ->
            val ringPx = with(composeRule.density) {
                (case.borders.outlineRingInset(case.borders.strong) + case.borders.ringDepth()).toPx()
            }
            val glyphPx = with(composeRule.density) { case.glyphSize.roundToPx() }
            val glyphSpacePx = with(composeRule.density) {
                (case.glyphSize + RisoThemeDefaults.spacing.small).roundToPx()
            }
            shapes.keys.forEach { shapeName ->
                val tag = "$shapeName ${case.name}"
                val text = textLayout(tag).size
                val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
                val corner = box.height / 2f
                val x = (box.width - text.width - glyphSpacePx) / 2f
                val y = (box.height - glyphPx) / 2f
                val radius = glyphPx / 2f
                val isClear = if (shapeName == "pill") {
                    x >= ringPx && y >= ringPx &&
                        (corner - x - radius).coerceAtLeast(0f) + radius <= corner - ringPx
                } else {
                    x >= ringPx && y >= ringPx &&
                        (x + radius + corner - (corner + ringPx * sqrt(2f))) / sqrt(2f) >= radius
                }
                assertTrue("$tag glyph ($glyphPx px) reaches the ring: x=$x y=$y in $box", isClear)
            }
        }
        shapes.keys.forEach { shapeName ->
            assertEquals(
                "hidden $shapeName tall glyph matches glyph-off editor width",
                textLayout("hidden $shapeName false").size.width,
                textLayout("hidden $shapeName true").size.width,
            )
        }
    }

    // Give each larger glyph exactly the extra width it requests. A pill or a cut field whose height caps the circle
    // (32dp in a 48dp box, or 52dp in a 68dp built-in or custom cut box) needs no more side padding than a 24dp glyph,
    // whether it stays on one line or can show more: no second line fits in the height the capped glyph clears. A 92dp
    // one-line field (76dp circle, 2dp end inset) widens cut-corner clearance without asking for the unbounded size.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun tallGlyphKeepsEditorWidthInPillsAndHeightLimitedCuts() {
        val body = RisoThemeDefaults.typography.body.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
        val cut = CutCornerShape(percent = 50)
        val cases = listOf(
            CappedGlyphCase("pill", CircleShape, Modifier, 80.dp, 60.dp),
            CappedGlyphCase("cut", cut, Modifier.height(48.dp), 56.dp, 74.dp),
            CappedGlyphCase("cut 68", cut, Modifier.height(68.dp), 80.dp, 82.dp),
            CappedGlyphCase("custom", CustomPercentageCornerShape(50), Modifier.height(68.dp), 80.dp, 82.dp),
        )
        val lineLimits = mapOf("one line" to TextFieldLineLimits.SingleLine, "more lines" to TextFieldLineLimits.Default)
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                cases.forEach { (name, shape, base, tall, editorAndPadding) ->
                    listOf(24.dp, tall).forEach { diameter ->
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = diameter),
                        ) {
                            val widths = mapOf(
                                "fixed" to base.width(editorAndPadding + diameter),
                                "min" to base.width(IntrinsicSize.Min),
                                "max" to base.width(IntrinsicSize.Max),
                            )
                            widths.forEach { (width, modifier) ->
                                lineLimits.forEach { (lines, limits) ->
                                    RisoTextField(
                                        state = rememberTextFieldState("1234"),
                                        modifier = modifier.testTag("$name $diameter $width $lines"),
                                        isError = true,
                                        showFallbackError = false,
                                        lineLimits = limits,
                                    )
                                }
                            }
                        }
                    }
                }
                // At 92dp the 76dp circle has just 2dp of end inset. It still needs extra clearance.
                listOf(
                    Triple("cut mid ref", 24.dp, Modifier.height(92.dp).width(400.dp)),
                    Triple("cut mid capped", 80.dp, Modifier.height(92.dp).width(400.dp)),
                    Triple("cut mid ref min", 24.dp, Modifier.height(92.dp).width(IntrinsicSize.Min)),
                    Triple("cut mid ref max", 24.dp, Modifier.height(92.dp).width(IntrinsicSize.Max)),
                    Triple("cut mid min", 80.dp, Modifier.height(92.dp).width(IntrinsicSize.Min)),
                    Triple("cut mid max", 80.dp, Modifier.height(92.dp).width(IntrinsicSize.Max)),
                    Triple("cut mid unbounded", 80.dp, Modifier.width(400.dp)),
                ).forEach { (tag, diameter, modifier) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = CutCornerShape(percent = 50)),
                        layout = RisoLayoutTokens(glyphSize = diameter),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("1234"),
                            modifier = modifier.testTag(tag),
                            isError = true,
                            showFallbackError = false,
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                    }
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val ringInsetPx = with(composeRule.density) { borders.outlineRingInset(borders.strong).toPx() }
        val ringPx = with(composeRule.density) { (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx() }
        val haloPx = with(composeRule.density) { borders.haloWidth().toPx() }
        val ringWidthPx = with(composeRule.density) { (borders.ringDepth() - borders.haloWidth()).toPx() }
        val verticalPadPx = with(composeRule.density) { RisoThemeDefaults.spacing.small.roundToPx() } * 2
        fun sidePaddingPx(tag: String, glyphSize: Dp): Int {
            val glyphSpacePx = with(composeRule.density) { (glyphSize + RisoThemeDefaults.spacing.small).roundToPx() }
            return composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width -
                textLayout(tag).size.width - glyphSpacePx
        }

        cases.forEach { (name, shape, _, tall) ->
            lineLimits.keys.forEach { lines ->
                val reference = 24.dp
                val tag = "$name $tall fixed $lines"
                val layout = textLayout(tag)
                assertEquals(tag, textLayout("$name $reference fixed $lines").size.width, layout.size.width)
                assertEquals(tag, 1, layout.lineCount)
                listOf("min", "max").forEach { width ->
                    fun boxWidth(size: Dp): Int =
                        composeRule.onNodeWithTag("$name $size $width $lines").fetchSemanticsNode().size.width

                    val extra = with(composeRule.density) { (tall - reference).roundToPx() }
                    assertEquals("$name $width $lines", boxWidth(reference) + extra, boxWidth(tall))
                }

                val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
                val glyphPx = with(composeRule.density) { tall.roundToPx() }
                val drawnDiameter = minOf(glyphPx, (box.height - verticalPadPx).coerceAtLeast(0))
                val radius = drawnDiameter / 2f
                val centerY = box.height / 2f
                val actualCorner = shape.topEnd.toPx(
                    shapeSize = Size(box.width.toFloat(), box.height.toFloat()),
                    density = composeRule.density,
                )
                val x = (sidePaddingPx(tag, tall) + glyphPx - drawnDiameter) / 2f
                val y = (box.height - drawnDiameter) / 2f
                val isClear = if (shape == CircleShape) {
                    x >= ringPx && y >= ringPx &&
                        (actualCorner - x - radius).coerceAtLeast(0f) + radius <= actualCorner - ringPx
                } else {
                    val diagonal = if (shape is CustomPercentageCornerShape) {
                        ringPx * 2f + haloPx * (sqrt(2f) - 1f)
                    } else {
                        ringPx * sqrt(2f)
                    }
                    x >= ringPx && y >= ringPx &&
                        (x + radius + centerY - (actualCorner + diagonal)) / sqrt(2f) >= radius
                }
                assertTrue("$tag glyph ($drawnDiameter px) reaches the ring: x=$x y=$y in $box", isClear)
            }
            // The one-line field and the one that can show more lines pad their sides alike.
            listOf(24.dp, tall).forEach { size ->
                assertEquals(
                    "$name $size pads alike for any line limit",
                    sidePaddingPx("$name $size fixed one line", size),
                    sidePaddingPx("$name $size fixed more lines", size),
                )
            }
        }

        val midRef = sidePaddingPx("cut mid ref", 24.dp)
        val midCapped = sidePaddingPx("cut mid capped", 80.dp)
        val midUnbounded = sidePaddingPx("cut mid unbounded", 80.dp)
        assertTrue("capped 92dp cut ($midCapped) should pad more than 24dp ref ($midRef)", midCapped > midRef)
        assertTrue(
            "capped 92dp cut ($midCapped) should pad less than unbounded 80dp ($midUnbounded)",
            midCapped < midUnbounded,
        )
        val extraGlyphWidth = with(composeRule.density) { (80.dp - 24.dp).roundToPx() }
        listOf("min", "max").forEach { kind ->
            val refWidth = composeRule.onNodeWithTag("cut mid ref $kind").fetchSemanticsNode().size.width
            val cappedWidth = composeRule.onNodeWithTag("cut mid $kind").fetchSemanticsNode().size.width
            assertEquals("cut mid $kind outer width", refWidth + extraGlyphWidth + midCapped - midRef, cappedWidth)
            assertEquals("cut mid $kind matches measured padding", midCapped, sidePaddingPx("cut mid $kind", 80.dp))
        }
        val midBox = composeRule.onNodeWithTag("cut mid capped").fetchSemanticsNode().size
        val midSlotPx = with(composeRule.density) { 80.dp.roundToPx() }
        val midDiameter = minOf(midSlotPx, midBox.height - verticalPadPx)
        val midRadius = midDiameter / 2f
        val midX = (midCapped + midSlotPx - midDiameter) / 2f
        val midCorner = midBox.height / 2f
        val midDistance = (midX + midRadius + midBox.height / 2f - midCorner) / sqrt(2f)
        assertTrue(
            "cut mid capped glyph ($midDiameter px) reaches the ring: x=$midX dist=$midDistance in $midBox",
            midDistance >= midRadius + ringPx,
        )

        // Verify the centered circle diameter and 14dp horizontal end inset inside the 80dp glyph slot on custom 68dp.
        val customTag = "custom ${80.dp} fixed one line"
        val custom = composeRule.onNodeWithTag(customTag).performScrollTo()
        val side = sidePaddingPx(customTag, 80.dp) / 2
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        custom.requestFocus().assertIsFocused()
        val customPixels = custom.captureToImage().toPixelMap()
        val halfSlot = with(composeRule.density) { (80.dp / 2f).roundToPx() }
        val halfStroke = with(composeRule.density) { (borders.strong / 2f).roundToPx() }
        val customCenterX = customPixels.width - side - halfSlot
        val customCenterY = customPixels.height / 2
        val customDrawnRadius = (customPixels.height - verticalPadPx) / 2
        assertTrue("centered glyph top", customPixels[customCenterX, verticalPadPx / 2 + halfStroke].luminance() < 0.2f)
        assertTrue("gap above glyph", customPixels[customCenterX, verticalPadPx / 2 - halfStroke].luminance() > 0.8f)
        assertTrue(
            "circle 3 o'clock stroke",
            customPixels[customCenterX + customDrawnRadius - halfStroke, customCenterY].luminance() < 0.2f,
        )
        assertTrue(
            "gap outside circle 3 o'clock stroke",
            customPixels[customCenterX + customDrawnRadius + halfStroke, customCenterY].luminance() > 0.8f,
        )
        assertTrue(
            "white end inset inside glyph slot",
            customPixels[customPixels.width - side - 1, customCenterY].luminance() > 0.8f,
        )

        // Verify focused 45-degree diagonal clearance and rendered focus ring on the tightest case (cut mid capped).
        val midField = composeRule.onNodeWithTag("cut mid capped").performScrollTo()
        midField.requestFocus().assertIsFocused()
        val midPixels = midField.captureToImage().toPixelMap()
        val midCenterFromEnd = midCapped / 2f + midSlotPx / 2f
        val midCenterY = midBox.height / 2f
        fun midDiagonalLuminance(offset: Float): Float {
            val delta = offset / sqrt(2f)
            return midPixels[(midBox.width - midCenterFromEnd + delta).toInt(), (midCenterY - delta).toInt()]
                .luminance()
        }
        val halfStrokePx = with(composeRule.density) { borders.strong.toPx() / 2f }
        assertTrue("cut mid diagonal glyph stroke", midDiagonalLuminance(midRadius - halfStrokePx) < 0.2f)
        assertTrue("cut mid diagonal gap/halo", midDiagonalLuminance(midRadius + haloPx / 2f) > 0.8f)
        assertTrue(
            "cut mid diagonal focus ring black band",
            midDiagonalLuminance(midDistance - ringInsetPx - ringWidthPx / 2f) < 0.2f,
        )
    }

    // Percentage cuts resolve against the full drawn glyph height (fixing oversized >50% single cuts whether text or
    // the circular glyph sets the equivalent clearance, and avoiding over-padding on shallower <50% cuts).
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun heightLimitedGlyphClearsSingleOversizedEndCut() {
        val body = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val endCut63 = CutCornerShape(topEndPercent = 63)
        val endCut60 = CutCornerShape(topEndPercent = 60)
        val absoluteEndCut63 = AbsoluteCutCornerShape(topRightPercent = 63)
        val customEndCut63 = CustomPercentageCornerShape(
            topStart = CornerSize(0),
            topEnd = CornerSize(63),
            bottomEnd = CornerSize(0),
            bottomStart = CornerSize(0),
        )
        val shallowCut35 = CutCornerShape(percent = 35)
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                // 63% cut, 132dp glyph in 116dp box: text line drives equivalent clearance (fixed + intrinsics).
                listOf(
                    "end cut" to Modifier.size(400.dp, 116.dp),
                    "end cut min" to Modifier.height(116.dp).width(IntrinsicSize.Min),
                    "end cut max" to Modifier.height(116.dp).width(IntrinsicSize.Max),
                    "end cut unbounded" to Modifier.width(400.dp),
                ).forEach { (tag, modifier) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = endCut63),
                        layout = RisoLayoutTokens(glyphSize = 132.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = modifier.testTag(tag),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
                // 60% cut, 80dp glyph in 92dp box: glyph drives equivalent clearance (fixed + intrinsics).
                listOf(
                    "cut 60 fixed" to Modifier.size(400.dp, 92.dp),
                    "cut 60 min" to Modifier.height(92.dp).width(IntrinsicSize.Min),
                    "cut 60 max" to Modifier.height(92.dp).width(IntrinsicSize.Max),
                ).forEach { (tag, modifier) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = endCut60),
                        layout = RisoLayoutTokens(glyphSize = 80.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = modifier.testTag(tag),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
                // AbsoluteCutCornerShape and custom CornerBasedShape with 63% trailing cut.
                listOf("abs 63" to absoluteEndCut63, "custom 63" to customEndCut63).forEach { (tag, shape) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = 132.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.size(400.dp, 116.dp).testTag(tag),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
                // A one-line sub-50% cut (35%) with 80dp glyph in 92dp box avoids over-padding while staying clear.
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = shallowCut35),
                    layout = RisoLayoutTokens(glyphSize = 80.dp),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.size(400.dp, 92.dp).testTag("cut 35"),
                        isError = true,
                        showFallbackError = false,
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val spacing = RisoThemeDefaults.spacing.small
        val spacingPx = with(composeRule.density) { spacing.roundToPx() }
        val ringInsetPx = with(composeRule.density) { borders.outlineRingInset(borders.strong).toPx() }
        val ring = with(composeRule.density) { (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx() }
        val haloPx = with(composeRule.density) { borders.haloWidth().toPx() }
        val ringWidthPx = with(composeRule.density) { (borders.ringDepth() - borders.haloWidth()).toPx() }
        fun sidePx(tag: String, glyph: Dp): Float {
            val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
            val glyphSpace = with(composeRule.density) { (glyph + spacing).roundToPx() }
            return (box.width - textLayout(tag).size.width - glyphSpace) / 2f
        }

        val field = composeRule.onNodeWithTag("end cut")
        val box = field.fetchSemanticsNode().size
        val side = sidePx("end cut", 132.dp)
        val centerFromEnd = side + with(composeRule.density) { (132.dp / 2f).toPx() }
        val centerY = box.height / 2f
        val radius = centerY - spacingPx
        val distance = (centerFromEnd + centerY - box.height * 0.63f) / sqrt(2f)
        assertTrue("circle reaches the diagonal ring: dist=$distance need=${radius + ring} side=$side", distance >= radius + ring)
        assertEquals("end cut min matches measured side", side, sidePx("end cut min", 132.dp))
        assertEquals("end cut max matches measured side", side, sidePx("end cut max", 132.dp))

        // Sample the glyph stroke nearest the cut, the white gap, and the black focus ring band beyond it.
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        field.requestFocus().assertIsFocused()
        val pixels = field.captureToImage().toPixelMap()
        fun luminanceAt(offset: Float): Float {
            val delta = offset / sqrt(2f)
            return pixels[(box.width - centerFromEnd + delta).toInt(), (centerY - delta).toInt()].luminance()
        }
        val halfStroke = with(composeRule.density) { borders.strong.toPx() / 2f }
        assertTrue("glyph stroke", luminanceAt(radius - halfStroke) < 0.2f)
        assertTrue("clear gap", luminanceAt(radius + halfStroke) > 0.8f)
        assertTrue("focus ring black band", luminanceAt(distance - ringInsetPx - ringWidthPx / 2f) < 0.2f)

        // Unbounded 63% cut with 132dp glyph (glyph drives equivalent clearance).
        val unboundedBox = composeRule.onNodeWithTag("end cut unbounded").fetchSemanticsNode().size
        val unboundedSide = sidePx("end cut unbounded", 132.dp)
        val unboundedRadius = with(composeRule.density) { (132.dp / 2f).toPx() }
        val unboundedDist = (unboundedSide + unboundedRadius + unboundedBox.height / 2f - unboundedBox.height * 0.63f) /
            sqrt(2f)
        assertTrue(
            "unbounded 63% cut reaches ring: dist=$unboundedDist need=${unboundedRadius + ring}",
            unboundedDist >= unboundedRadius + ring,
        )

        // 60% cut at 92dp with 80dp glyph (glyph drives equivalent clearance + intrinsic parity).
        val cut60Box = composeRule.onNodeWithTag("cut 60 fixed").fetchSemanticsNode().size
        val cut60Side = sidePx("cut 60 fixed", 80.dp)
        val cut60Radius = cut60Box.height / 2f - spacingPx
        val cut60CenterFromEnd = cut60Side + with(composeRule.density) { (80.dp / 2f).toPx() }
        val cut60Dist = (cut60CenterFromEnd + cut60Box.height / 2f - cut60Box.height * 0.60f) / sqrt(2f)
        assertTrue(
            "60% 92dp cut reaches ring: dist=$cut60Dist need=${cut60Radius + ring} side=$cut60Side",
            cut60Dist >= cut60Radius + ring,
        )
        assertEquals("cut 60 min matches measured side", cut60Side, sidePx("cut 60 min", 80.dp))
        assertEquals("cut 60 max matches measured side", cut60Side, sidePx("cut 60 max", 80.dp))

        // Absolute and custom 63% cuts clear their respective focus-ring bounds.
        assertEquals("abs 63 matches CutCornerShape", side, sidePx("abs 63", 132.dp))
        val customSide = sidePx("custom 63", 132.dp)
        val customCutoff = box.height * 0.63f + ring * 2f + haloPx * (sqrt(2f) - 1f)
        val customCenterFromEnd = customSide + with(composeRule.density) { (132.dp / 2f).toPx() }
        assertTrue(
            "custom 63% cut reaches conservative ring: side=$customSide",
            (customCenterFromEnd + centerY - customCutoff) / sqrt(2f) >= radius,
        )

        // 35% cut at 92dp with 80dp glyph avoids over-padding (<= 9dp vs 15.5dp when estimated at 48dp) while clear.
        val cut35Box = composeRule.onNodeWithTag("cut 35").fetchSemanticsNode().size
        val cut35Side = sidePx("cut 35", 80.dp)
        val cut35Radius = cut35Box.height / 2f - spacingPx
        val cut35CenterFromEnd = cut35Side + with(composeRule.density) { (80.dp / 2f).toPx() }
        val cut35Dist = (cut35CenterFromEnd + cut35Box.height / 2f - cut35Box.height * 0.35f) / sqrt(2f)
        assertTrue("35% cut stays clear: dist=$cut35Dist need=${cut35Radius + ring}", cut35Dist >= cut35Radius + ring)
        assertTrue(
            "35% cut should not over-pad: side=$cut35Side",
            cut35Side <= with(composeRule.density) { 9.dp.toPx() },
        )
    }

    // Oversized single rounded corners (> 50%) resolve against the full drawn height and keep both centered error
    // glyphs and text clear of the corner arc and focus ring, while tall symmetric pills avoid over-padding.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun tallGlyphClearsOversizedRoundedCornersAndTightensTallPills() {
        val body = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val endRound63 = RoundedCornerShape(topEndPercent = 63)
        val endRound80 = RoundedCornerShape(topEndPercent = 80)
        val absEndRound80 = AbsoluteRoundedCornerShape(topRightPercent = 80)
        val startRound80 = RoundedCornerShape(topStartPercent = 80)
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                listOf(
                    Triple("round 63 fixed", endRound63, Modifier.size(400.dp, 116.dp)),
                    Triple("round 63 min", endRound63, Modifier.height(116.dp).width(IntrinsicSize.Min)),
                    Triple("round 63 max", endRound63, Modifier.height(116.dp).width(IntrinsicSize.Max)),
                    Triple("round 80 fixed", endRound80, Modifier.size(400.dp, 116.dp)),
                    Triple("round 80 min", endRound80, Modifier.height(116.dp).width(IntrinsicSize.Min)),
                    Triple("round 80 max", endRound80, Modifier.height(116.dp).width(IntrinsicSize.Max)),
                    Triple("abs round 80", absEndRound80, Modifier.size(400.dp, 116.dp)),
                    Triple("start round 80", startRound80, Modifier.size(400.dp, 116.dp)),
                ).forEach { (tag, shape, modifier) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = 100.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = modifier.testTag(tag),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = endRound80),
                    layout = RisoLayoutTokens(glyphSize = 132.dp),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).testTag("round 80 unbounded"),
                        isError = true,
                        showFallbackError = false,
                    )
                }
                // A tall symmetric one-line pill with default 24sp body tightens its sides compared to a 24dp glyph.
                listOf("pill default 24" to 24.dp, "pill default 80" to 80.dp).forEach { (tag, glyph) ->
                    RisoTheme(
                        shapes = RisoShapes(control = CircleShape),
                        layout = RisoLayoutTokens(glyphSize = glyph),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(400.dp).testTag(tag),
                            isError = true,
                            showFallbackError = false,
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                    }
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val spacing = RisoThemeDefaults.spacing.small
        val ringInsetPx = with(composeRule.density) { borders.outlineRingInset(borders.strong).toPx() }
        val ringPx = with(composeRule.density) { (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx() }
        val haloPx = with(composeRule.density) { borders.haloWidth().toPx() }
        val ringWidthPx = with(composeRule.density) { (borders.ringDepth() - borders.haloWidth()).toPx() }
        fun sidePx(tag: String, glyph: Dp): Float {
            val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
            val glyphSpace = with(composeRule.density) { (glyph + spacing).roundToPx() }
            return (box.width - textLayout(tag).size.width - glyphSpace) / 2f
        }

        fun assertRoundedGlyphClear(tag: String, percent: Float, glyph: Dp) {
            val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
            val side = sidePx(tag, glyph)
            val corner = box.height * percent
            val radius = with(composeRule.density) { (glyph / 2f).toPx() }
            val centerFromEnd = side + radius
            val centerY = box.height / 2f
            val dist = hypot((corner - centerFromEnd).coerceAtLeast(0f), (corner - centerY).coerceAtLeast(0f))
            assertTrue(
                "$tag circle reaches rounded ring: dist+r=${dist + radius} inner=${corner - ringPx} side=$side",
                dist + radius <= corner - ringPx,
            )
        }

        assertRoundedGlyphClear("round 63 fixed", 0.63f, 100.dp)
        assertEquals("round 63 min matches measured side", sidePx("round 63 fixed", 100.dp), sidePx("round 63 min", 100.dp))
        assertEquals("round 63 max matches measured side", sidePx("round 63 fixed", 100.dp), sidePx("round 63 max", 100.dp))

        assertRoundedGlyphClear("round 80 fixed", 0.80f, 100.dp)
        assertEquals("round 80 min matches measured side", sidePx("round 80 fixed", 100.dp), sidePx("round 80 min", 100.dp))
        assertEquals("round 80 max matches measured side", sidePx("round 80 fixed", 100.dp), sidePx("round 80 max", 100.dp))
        assertEquals("abs round 80 matches RoundedCornerShape", sidePx("round 80 fixed", 100.dp), sidePx("abs round 80", 100.dp))
        assertRoundedGlyphClear("round 80 unbounded", 0.80f, 132.dp)

        // Text top-start corner clears the 80% rounded corner arc when tall glyph drives box height.
        val startBox = composeRule.onNodeWithTag("start round 80").fetchSemanticsNode().size
        val startSide = sidePx("start round 80", 100.dp)
        val startText = textLayout("start round 80").size
        val startCorner = startBox.height * 0.80f
        val startTop = (startBox.height - startText.height) / 2f
        val startDist = hypot((startCorner - startSide).coerceAtLeast(0f), (startCorner - startTop).coerceAtLeast(0f))
        assertTrue(
            "start round 80 text reaches ring: dist=$startDist inner=${startCorner - ringPx} side=$startSide",
            startDist <= startCorner - ringPx,
        )

        // Rendered pixel verification on focused 80% rounded end cut along closest approach from arc center.
        val round80Field = composeRule.onNodeWithTag("round 80 fixed").performScrollTo()
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        round80Field.requestFocus().assertIsFocused()
        val round80Box = round80Field.fetchSemanticsNode().size
        val round80Pixels = round80Field.captureToImage().toPixelMap()
        val round80Corner = round80Box.height * 0.80f
        val round80Radius = with(composeRule.density) { 50.dp.toPx() }
        val round80CenterFromEnd = sidePx("round 80 fixed", 100.dp) + round80Radius
        val round80CenterY = round80Box.height / 2f
        val dx = round80Corner - round80CenterFromEnd
        val dy = round80Corner - round80CenterY
        val centerDist = hypot(dx, dy)
        val outerRayDist = round80Corner - centerDist
        fun round80Luminance(offset: Float): Float {
            val px = (round80Box.width - round80CenterFromEnd + offset * (dx / centerDist)).toInt()
            val py = (round80CenterY - offset * (dy / centerDist)).toInt()
            return round80Pixels[px, py].luminance()
        }
        val halfStroke = with(composeRule.density) { borders.strong.toPx() / 2f }
        assertTrue("round 80 glyph stroke", round80Luminance(round80Radius - halfStroke) < 0.2f)
        assertTrue("round 80 gap/halo", round80Luminance(round80Radius + haloPx / 2f) > 0.8f)
        assertTrue(
            "round 80 focus ring black band",
            round80Luminance(outerRayDist - ringInsetPx - ringWidthPx / 2f) < 0.2f,
        )

        // A tall one-line pill with default 24sp body uses less side padding than the 48dp-tall 24dp-glyph pill.
        val pill24Side = sidePx("pill default 24", 24.dp)
        val pill80Side = sidePx("pill default 80", 80.dp)
        assertTrue("tall pill ($pill80Side) should not over-pad like 48dp pill ($pill24Side)", pill80Side < pill24Side)
        val pill80Box = composeRule.onNodeWithTag("pill default 80").fetchSemanticsNode().size
        val pill80Text = textLayout("pill default 80").size
        val pill80Radius = pill80Box.height / 2f
        val pill80Dist = hypot((pill80Radius - pill80Side).coerceAtLeast(0f), pill80Text.height / 2f)
        assertTrue("tall pill text clears ring", pill80Dist <= pill80Radius - ringPx)
    }

    // More lines fit beside a glyph taller than one line without making the box any taller, and they reach closer to the
    // corners than one line does. So a tall glyph never takes side padding from a rounded or shallow cut field that can
    // show them.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun tallGlyphLeavesMultilineRoundedFieldsTheirClearance() {
        // An untrimmed 24dp line reaches further into the corners of a 48dp box than the default trimmed one.
        val body = RisoThemeDefaults.typography.body.copy(
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
        )
        val cut35 = CutCornerShape(percent = 35)
        val shapes = mapOf(
            "pill" to CircleShape,
            "abs pill" to AbsoluteRoundedCornerShape(percent = 50),
            "round 63" to RoundedCornerShape(topEndPercent = 63),
            "cut 35" to cut35,
            "abs cut 35" to AbsoluteCutCornerShape(percent = 35),
            "custom 35" to CustomPercentageCornerShape(percent = 35),
        )
        val glyphs = listOf(24.dp, 48.dp, 56.dp, 80.dp, 132.dp)
        val oneLineLimits = mapOf(
            "single line" to TextFieldLineLimits.SingleLine,
            "one line of many" to TextFieldLineLimits.MultiLine(maxHeightInLines = 1),
        )
        val twoLineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 2)
        val intrinsicWidths = mapOf(
            "min" to Modifier.width(IntrinsicSize.Min),
            "max" to Modifier.width(IntrinsicSize.Max),
        )
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                shapes.forEach { (name, shape) ->
                    glyphs.forEach { glyph ->
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = glyph),
                        ) {
                            RisoTextField(
                                state = rememberTextFieldState("Page\nLine"),
                                modifier = Modifier.width(400.dp).testTag("$name $glyph"),
                                isError = true,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                listOf(Triple("pill", CircleShape, 80.dp), Triple("cut 35", cut35, 56.dp)).forEach { (name, shape, glyph) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = glyph),
                    ) {
                        oneLineLimits.forEach { (limitTag, lineLimits) ->
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.width(400.dp).testTag("$name $limitTag"),
                                isError = true,
                                showFallbackError = false,
                                lineLimits = lineLimits,
                            )
                        }
                        RisoTextField(
                            state = rememberTextFieldState("Page\nLine"),
                            modifier = Modifier.width(400.dp).testTag("$name max 2"),
                            isError = true,
                            showFallbackError = false,
                            lineLimits = twoLineLimits,
                        )
                        intrinsicWidths.forEach { (kind, width) ->
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = width.testTag("$name multi $kind"),
                                isError = true,
                                showFallbackError = false,
                                lineLimits = twoLineLimits,
                            )
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = width.testTag("$name one $kind"),
                                isError = true,
                                showFallbackError = false,
                                lineLimits = TextFieldLineLimits.SingleLine,
                            )
                        }
                    }
                }
            }
        }

        fun sidePx(tag: String, glyph: Dp): Float {
            val glyphSpace = with(composeRule.density) { (glyph + RisoThemeDefaults.spacing.small).roundToPx() }
            val width = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width
            return (width - textLayout(tag).size.width - glyphSpace) / 2f
        }
        fun widthPx(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width

        shapes.keys.forEach { name ->
            val reference = sidePx("$name ${24.dp}", 24.dp)
            glyphs.forEach { glyph ->
                val tag = "$name $glyph"
                val side = sidePx(tag, glyph)
                assertEquals("$tag lines", 2, textLayout(tag).lineCount)
                assertTrue("$tag pads its text by $side, less than $reference beside a 24dp glyph", side >= reference)
            }
        }
        listOf("pill" to 80.dp, "cut 35" to 56.dp).forEach { (name, glyph) ->
            val reference = sidePx("$name ${24.dp}", 24.dp)
            val maxTwoSide = sidePx("$name max 2", glyph)
            assertTrue("$name max 2 pads $maxTwoSide, less than $reference", maxTwoSide >= reference)
            oneLineLimits.keys.forEach { limitTag ->
                val tag = "$name $limitTag"
                val side = sidePx(tag, glyph)
                assertTrue("$tag pads its text by $side, not less than $reference", side < reference)
            }
            val singleSide = sidePx("$name single line", glyph)
            intrinsicWidths.keys.forEach { kind ->
                assertEquals("$name multi $kind side", maxTwoSide, sidePx("$name multi $kind", glyph))
                assertEquals("$name one $kind side", singleSide, sidePx("$name one $kind", glyph))
                assertEquals(
                    "$name $kind intrinsic width keeps multi-line floor",
                    ((maxTwoSide - singleSide) * 2f).toInt(),
                    widthPx("$name multi $kind") - widthPx("$name one $kind"),
                )
            }
        }

        // Two lines have room to spare above and below in the box of a 132dp glyph, and they stay clear of the ring.
        val tag = "pill ${132.dp}"
        val ringPx = with(composeRule.density) {
            val borders = RisoThemeDefaults.borders
            (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx()
        }
        val radius = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.height / 2f
        val reach = hypot((radius - sidePx(tag, 132.dp)).coerceAtLeast(0f), textLayout(tag).size.height / 2f)
        assertTrue("two lines reach the ring: $reach of ${radius - ringPx}", reach <= radius - ringPx)
    }

    // The error glyph sits at the field's end, so only the corners there widen the sides to clear it. Absolute shapes keep
    // their corners in place in right-to-left layouts, where the glyph moves to the left.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun oversizedStartCornersPadForTextInsteadOfTheGlyph() {
        val body = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val start = RoundedCornerShape(topStartPercent = 80)
        val end = RoundedCornerShape(topEndPercent = 80)
        val topLeft = AbsoluteRoundedCornerShape(topLeftPercent = 80)
        val topRight = AbsoluteRoundedCornerShape(topRightPercent = 80)
        val bottomLeft = AbsoluteRoundedCornerShape(bottomLeftPercent = 80)
        val bottomRight = AbsoluteRoundedCornerShape(bottomRightPercent = 80)
        val atStart = listOf(
            Triple("start", start, LayoutDirection.Ltr),
            Triple("start rtl", start, LayoutDirection.Rtl),
            Triple("bottom start", RoundedCornerShape(bottomStartPercent = 80), LayoutDirection.Ltr),
            Triple("bottom start rtl", RoundedCornerShape(bottomStartPercent = 80), LayoutDirection.Rtl),
            Triple("top left", topLeft, LayoutDirection.Ltr),
            Triple("bottom left", bottomLeft, LayoutDirection.Ltr),
            Triple("top right rtl", topRight, LayoutDirection.Rtl),
            Triple("bottom right rtl", bottomRight, LayoutDirection.Rtl),
        )
        val atEnd = listOf(
            Triple("end", end, LayoutDirection.Ltr),
            Triple("end rtl", end, LayoutDirection.Rtl),
            Triple("bottom end", RoundedCornerShape(bottomEndPercent = 80), LayoutDirection.Ltr),
            Triple("bottom end rtl", RoundedCornerShape(bottomEndPercent = 80), LayoutDirection.Rtl),
            Triple("top right", topRight, LayoutDirection.Ltr),
            Triple("bottom right", bottomRight, LayoutDirection.Ltr),
            Triple("top left rtl", topLeft, LayoutDirection.Rtl),
            Triple("bottom left rtl", bottomLeft, LayoutDirection.Rtl),
        )
        val widths = mapOf(
            "fixed" to Modifier.width(400.dp),
            "min" to Modifier.width(IntrinsicSize.Min),
            "max" to Modifier.width(IntrinsicSize.Max),
        )
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                (atStart + atEnd).forEach { (name, shape, layoutDirection) ->
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = 100.dp),
                        ) {
                            widths.forEach { (kind, width) ->
                                RisoTextField(
                                    state = rememberTextFieldState("Page"),
                                    modifier = Modifier.height(116.dp).then(width).testTag("$name $kind"),
                                    isError = true,
                                    showFallbackError = false,
                                )
                            }
                        }
                    }
                }
                // Height-constrained glyph (108dp slot inside 100dp inner height, so endInset = 4dp) still pads only end.
                listOf("constrained start" to start, "constrained end" to end).forEach { (tag, shape) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = 108.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.size(400.dp, 116.dp).testTag(tag),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
            }
        }

        fun sidesPx(tag: String, glyph: Dp = 100.dp): Int {
            val glyphSpace = with(composeRule.density) { (glyph + RisoThemeDefaults.spacing.small).roundToPx() }
            return composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width - textLayout(tag).size.width -
                glyphSpace
        }
        fun widthPx(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width

        val boxHeight = composeRule.onNodeWithTag("start fixed").fetchSemanticsNode().size.height
        val forText = 2 * RisoThemeDefaults.borders.ringSideClearancePx(
            shape = start,
            outlineWidth = RisoThemeDefaults.borders.strong,
            density = composeRule.density,
            heightPx = boxHeight.toFloat(),
            verticalPaddingPx = (boxHeight - textLayout("start fixed").size.height) / 2f,
        )
        val forGlyph = sidesPx("end fixed")
        assertTrue("the glyph needs more room ($forGlyph) than the text ($forText)", forGlyph > forText)
        widths.keys.forEach { kind ->
            atStart.forEach { (name) -> assertEquals("$name $kind", forText, sidesPx("$name $kind")) }
            atEnd.forEach { (name) -> assertEquals("$name $kind", forGlyph, sidesPx("$name $kind")) }
        }
        listOf("min", "max").forEach { kind ->
            val startWidth = widthPx("start $kind")
            val endWidth = widthPx("end $kind")
            assertEquals("$kind width difference", forGlyph - forText, endWidth - startWidth)
            atStart.forEach { (name) -> assertEquals("$name $kind width", startWidth, widthPx("$name $kind")) }
            atEnd.forEach { (name) -> assertEquals("$name $kind width", endWidth, widthPx("$name $kind")) }
        }

        val constrainedStart = sidesPx("constrained start", 108.dp)
        val constrainedEnd = sidesPx("constrained end", 108.dp)
        assertEquals("height-constrained start pads for text", forText, constrainedStart)
        assertTrue(
            "height-constrained end ($constrainedEnd) clears glyph (> $forText) and uses endInset (< $forGlyph)",
            constrainedEnd in (forText + 1) until forGlyph,
        )
    }

    // In a field that never shows a second line (SingleLine or MultiLine(maxHeightInLines = 1)), start-only cut corners
    // pad only for the text beside them across LTR/RTL and fixed/intrinsic widths. A field that can show more lines
    // also pads its start cuts for the whole lines that are no taller than the glyph's equivalent rectangle is without
    // an endInset (so height capping the trailing glyph takes no room from them), and for no more than those lines
    // need, while end cuts keep the glyph's clearance with its endInset, in measuring and intrinsic sizes alike. Two
    // lines are taller in a right-to-left layout, where they get the room they need there. Unrecognized
    // CornerBasedShape subclasses conservatively pad for both on all corners.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun startCutCornersTightenOnlyForOneLineFields() {
        val body = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val start50 = CutCornerShape(topStartPercent = 50)
        val end50 = CutCornerShape(topEndPercent = 50)
        val topLeft50 = AbsoluteCutCornerShape(topLeftPercent = 50)
        val topRight50 = AbsoluteCutCornerShape(topRightPercent = 50)
        val bottomLeft50 = AbsoluteCutCornerShape(bottomLeftPercent = 50)
        val bottomRight50 = AbsoluteCutCornerShape(bottomRightPercent = 50)
        val atStart = listOf(
            Triple("start", start50, LayoutDirection.Ltr),
            Triple("start rtl", start50, LayoutDirection.Rtl),
            Triple("bottom start", CutCornerShape(bottomStartPercent = 50), LayoutDirection.Ltr),
            Triple("bottom start rtl", CutCornerShape(bottomStartPercent = 50), LayoutDirection.Rtl),
            Triple("top left", topLeft50, LayoutDirection.Ltr),
            Triple("bottom left", bottomLeft50, LayoutDirection.Ltr),
            Triple("top right rtl", topRight50, LayoutDirection.Rtl),
            Triple("bottom right rtl", bottomRight50, LayoutDirection.Rtl),
        )
        val atEnd = listOf(
            Triple("end", end50, LayoutDirection.Ltr),
            Triple("end rtl", end50, LayoutDirection.Rtl),
            Triple("bottom end", CutCornerShape(bottomEndPercent = 50), LayoutDirection.Ltr),
            Triple("bottom end rtl", CutCornerShape(bottomEndPercent = 50), LayoutDirection.Rtl),
            Triple("top right", topRight50, LayoutDirection.Ltr),
            Triple("bottom right", bottomRight50, LayoutDirection.Ltr),
            Triple("top left rtl", topLeft50, LayoutDirection.Rtl),
            Triple("bottom left rtl", bottomLeft50, LayoutDirection.Rtl),
        )
        val customStart50 = CustomPercentageCornerShape(
            topStart = CornerSize(50),
            topEnd = CornerSize(0),
            bottomEnd = CornerSize(0),
            bottomStart = CornerSize(0),
        )
        val start50End55 = CutCornerShape(
            topStartPercent = 50,
            topEndPercent = 55,
            bottomEndPercent = 0,
            bottomStartPercent = 0,
        )
        val widths = mapOf(
            "fixed" to Modifier.width(400.dp),
            "min" to Modifier.width(IntrinsicSize.Min),
            "max" to Modifier.width(IntrinsicSize.Max),
        )
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                (atStart + atEnd).forEach { (name, shape, layoutDirection) ->
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = 80.dp),
                        ) {
                            widths.forEach { (kind, width) ->
                                RisoTextField(
                                    state = rememberTextFieldState("Page"),
                                    modifier = width.testTag("$name $kind"),
                                    isError = true,
                                    showFallbackError = false,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                )
                                RisoTextField(
                                    state = rememberTextFieldState("Page"),
                                    modifier = width.testTag("$name $kind multi"),
                                    isError = true,
                                    showFallbackError = false,
                                )
                            }
                        }
                    }
                }
                // Boundary check: MultiLine(maxHeightInLines = 1) tightens like SingleLine; maxHeightInLines = 2 pads
                // for two lines. They fit beside the 80dp glyph without making the box any taller, and they're no
                // taller (30dp) than its equivalent rectangle (33.5dp).
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = start50),
                    layout = RisoLayoutTokens(glyphSize = 80.dp),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).testTag("start max 1"),
                        isError = true,
                        showFallbackError = false,
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 1),
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).testTag("start max 2"),
                        isError = true,
                        showFallbackError = false,
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 2),
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page\nLine"),
                        modifier = Modifier.width(400.dp).testTag("start two lines"),
                        isError = true,
                        showFallbackError = false,
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        RisoTextField(
                            state = rememberTextFieldState("Page\nLine"),
                            modifier = Modifier.width(400.dp).testTag("start two lines rtl"),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
                // With the default body, two lines (43dp) are taller than the 80dp glyph's equivalent rectangle, so a
                // start cut pads for one line alone.
                listOf("tall lines start" to start50, "tall lines end" to end50).forEach { (tag, shape) ->
                    RisoTheme(
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = 80.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(400.dp).testTag("$tag single"),
                            isError = true,
                            showFallbackError = false,
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(400.dp).testTag(tag),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
                // Oversized (63%) start vs end cuts with a 100dp glyph in a 116dp box (endInset = 0).
                listOf(
                    Triple("cut 63 start", CutCornerShape(topStartPercent = 63), LayoutDirection.Ltr),
                    Triple("cut 63 end", CutCornerShape(topEndPercent = 63), LayoutDirection.Ltr),
                    Triple("abs cut 63 left ltr", AbsoluteCutCornerShape(topLeftPercent = 63), LayoutDirection.Ltr),
                    Triple("abs cut 63 left rtl", AbsoluteCutCornerShape(topLeftPercent = 63), LayoutDirection.Rtl),
                ).forEach { (tag, shape, layoutDirection) ->
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = 100.dp),
                        ) {
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.size(400.dp, 116.dp).testTag(tag),
                                isError = true,
                                showFallbackError = false,
                                lineLimits = TextFieldLineLimits.SingleLine,
                            )
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.size(400.dp, 116.dp).testTag("$tag multi"),
                                isError = true,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                // Height-constrained glyph (132dp slot in 116dp box -> 100dp circle, 16dp endInset): multi-line start
                // cuts ignore endInset so two lines stay clear as they do beside a 100dp glyph, while end-only cuts
                // and SingleLine fields keep it.
                listOf(
                    Triple("capped 63 start", CutCornerShape(topStartPercent = 63), LayoutDirection.Ltr),
                    Triple("capped 63 end", CutCornerShape(topEndPercent = 63), LayoutDirection.Ltr),
                    Triple("capped abs 63 left ltr", AbsoluteCutCornerShape(topLeftPercent = 63), LayoutDirection.Ltr),
                    Triple("capped abs 63 left rtl", AbsoluteCutCornerShape(topLeftPercent = 63), LayoutDirection.Rtl),
                ).forEach { (tag, shape, layoutDirection) ->
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = 132.dp),
                        ) {
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.size(400.dp, 116.dp).testTag(tag),
                                isError = true,
                                showFallbackError = false,
                                lineLimits = TextFieldLineLimits.SingleLine,
                            )
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.size(400.dp, 116.dp).testTag("$tag multi"),
                                isError = true,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = CutCornerShape(topStartPercent = 63)),
                    layout = RisoLayoutTokens(glyphSize = 132.dp),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("Page\nLine"),
                        modifier = Modifier.size(400.dp, 116.dp).testTag("capped 63 start two lines"),
                        isError = true,
                        showFallbackError = false,
                    )
                    listOf("min" to Modifier.height(116.dp).width(IntrinsicSize.Min), "max" to Modifier.height(116.dp).width(IntrinsicSize.Max))
                        .forEach { (kind, modifier) ->
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = modifier.testTag("capped 63 start multi $kind"),
                                isError = true,
                                showFallbackError = false,
                            )
                        }
                }
                // Asymmetric start (50%) < end (55%) with a 148dp glyph in a 136dp box (120dp circle, 14dp endInset):
                // three lines (46dp) are no taller than the circle's equivalent rectangle without the endInset (50dp),
                // and the 50% start cut needs more room for them than the 55% end cut needs for the inset glyph.
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = start50End55),
                    layout = RisoLayoutTokens(glyphSize = 148.dp),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.size(400.dp, 136.dp).testTag("asym 50 55 single"),
                        isError = true,
                        showFallbackError = false,
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.size(400.dp, 136.dp).testTag("asym 50 55 multi"),
                        isError = true,
                        showFallbackError = false,
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page\nLine\nMore"),
                        modifier = Modifier.size(400.dp, 136.dp).testTag("asym 50 55 three lines"),
                        isError = true,
                        showFallbackError = false,
                    )
                }
                // Unrecognized CornerBasedShape subclass stays conservative on start corners across both one-line and
                // multi-line fields in both layout directions, and pads for the lines beside a capped glyph only when
                // multi-line.
                listOf("custom start ltr" to LayoutDirection.Ltr, "custom start rtl" to LayoutDirection.Rtl)
                    .forEach { (tag, layoutDirection) ->
                        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                            RisoTheme(
                                typography = RisoTypography(body = body),
                                shapes = RisoShapes(control = customStart50),
                                layout = RisoLayoutTokens(glyphSize = 80.dp),
                            ) {
                                RisoTextField(
                                    state = rememberTextFieldState("Page"),
                                    modifier = Modifier.width(400.dp).testTag("$tag single"),
                                    isError = true,
                                    showFallbackError = false,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                )
                                RisoTextField(
                                    state = rememberTextFieldState("Page"),
                                    modifier = Modifier.width(400.dp).testTag(tag),
                                    isError = true,
                                    showFallbackError = false,
                                )
                            }
                        }
                    }
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = customStart50),
                    layout = RisoLayoutTokens(glyphSize = 132.dp),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.size(400.dp, 116.dp).testTag("capped custom start single"),
                        isError = true,
                        showFallbackError = false,
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.size(400.dp, 116.dp).testTag("capped custom start multi"),
                        isError = true,
                        showFallbackError = false,
                    )
                }
                // Wrapping text keeps two lines' clearance at a start cut, in intrinsic height queries too.
                val wrappingText = "Alpha Beta Gamma Delta Epsilon Zeta Eta Theta"
                listOf("wrap start" to start50, "wrap end" to end50).forEach { (name, shape) ->
                    RisoTheme(
                        typography = RisoTypography(body = body),
                        shapes = RisoShapes(control = shape),
                        layout = RisoLayoutTokens(glyphSize = 80.dp),
                    ) {
                        RisoTextField(
                            state = rememberTextFieldState(wrappingText),
                            modifier = Modifier.width(180.dp).testTag("$name measured"),
                            isError = true,
                            showFallbackError = false,
                        )
                        RisoTextField(
                            state = rememberTextFieldState(wrappingText),
                            modifier = Modifier.width(180.dp).height(IntrinsicSize.Min).testTag("$name minH"),
                            isError = true,
                            showFallbackError = false,
                        )
                        RisoTextField(
                            state = rememberTextFieldState(wrappingText),
                            modifier = Modifier.width(180.dp).height(IntrinsicSize.Max).testTag("$name maxH"),
                            isError = true,
                            showFallbackError = false,
                        )
                    }
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val ringInsetPx = with(composeRule.density) { borders.outlineRingInset(borders.strong).toPx() }
        val ringPx = with(composeRule.density) { (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx() }
        val haloPx = with(composeRule.density) { borders.haloWidth().toPx() }
        val ringWidthPx = with(composeRule.density) { (borders.ringDepth() - borders.haloWidth()).toPx() }
        fun sidesPx(tag: String, glyph: Dp = 80.dp): Int {
            val glyphSpace = with(composeRule.density) { (glyph + RisoThemeDefaults.spacing.small).roundToPx() }
            return composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width - textLayout(tag).size.width -
                glyphSpace
        }
        fun widthPx(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width
        fun heightPx(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.height

        // Where the text of a field starts below the top of its box.
        fun textTopPx(tag: String): Float = (heightPx(tag) - textLayout(tag).size.height) / 2f

        // The sides that keep the text of a field clear of the ring inside a shape's corners.
        fun sidesClearing(tag: String, shape: CornerBasedShape): Int = 2 * borders.ringSideClearancePx(
            shape = shape,
            outlineWidth = borders.strong,
            density = composeRule.density,
            heightPx = heightPx(tag).toFloat(),
            verticalPaddingPx = textTopPx(tag),
        )

        val boxHeight = heightPx("start fixed")
        val forText = sidesClearing(tag = "start fixed", shape = start50)
        val forGlyph = sidesPx("end fixed")
        assertTrue("50% cut glyph needs more room ($forGlyph) than text ($forText)", forGlyph > forText)
        widths.keys.forEach { kind ->
            atStart.forEach { (name) -> assertEquals("$name $kind", forText, sidesPx("$name $kind")) }
            atEnd.forEach { (name) -> assertEquals("$name $kind", forGlyph, sidesPx("$name $kind")) }
        }
        listOf("min", "max").forEach { kind ->
            val startWidth = widthPx("start $kind")
            val endWidth = widthPx("end $kind")
            assertEquals("$kind width difference", forGlyph - forText, endWidth - startWidth)
            atStart.forEach { (name) -> assertEquals("$name $kind width", startWidth, widthPx("$name $kind")) }
            atEnd.forEach { (name) -> assertEquals("$name $kind width", endWidth, widthPx("$name $kind")) }
        }
        assertEquals("MultiLine(maxHeightInLines = 1) tightens start cut", forText, sidesPx("start max 1"))

        // A field that can show a second line pads a cut at its start for the two lines that are no taller than the
        // glyph's equivalent rectangle, which takes less room than the glyph needs at a cut at the end. Two lines are
        // taller in a right-to-left layout.
        val forTwoLines = mapOf(
            LayoutDirection.Ltr to sidesClearing(tag = "start two lines", shape = start50),
            LayoutDirection.Rtl to sidesClearing(tag = "start two lines rtl", shape = start50),
        )
        mapOf("start two lines" to LayoutDirection.Ltr, "start two lines rtl" to LayoutDirection.Rtl)
            .forEach { (tag, layoutDirection) ->
                val forLines = forTwoLines.getValue(layoutDirection)
                assertEquals(tag, 2, textLayout(tag).lineCount)
                assertEquals("$tag height", boxHeight, heightPx(tag))
                assertTrue(
                    "$tag need more room ($forLines) than one ($forText) and less than the glyph ($forGlyph)",
                    forLines in (forText + 1) until forGlyph,
                )
                assertEquals(tag, forLines, sidesPx(tag))
                // The two lines stay clear of the ring along the start cut.
                val distance = (sidesPx(tag) / 2f + textTopPx(tag) - boxHeight / 2f) / sqrt(2f)
                assertTrue("$tag clear the 50% start cut ring: dist=$distance need=$ringPx", distance >= ringPx)
            }
        val forTwoLinesLtr = forTwoLines.getValue(LayoutDirection.Ltr)
        assertEquals("MultiLine(maxHeightInLines = 2) pads the start cut for two lines", forTwoLinesLtr, sidesPx("start max 2"))
        widths.keys.forEach { kind ->
            atStart.forEach { (name, _, layoutDirection) ->
                val first = if (layoutDirection == LayoutDirection.Rtl) "start rtl" else "start"
                assertEquals("$name $kind multi", forTwoLines.getValue(layoutDirection), sidesPx("$name $kind multi"))
                assertEquals("$name $kind multi width", widthPx("$first $kind multi"), widthPx("$name $kind multi"))
            }
            atEnd.forEach { (name) ->
                assertEquals("$name $kind multi", forGlyph, sidesPx("$name $kind multi"))
                assertEquals("$name $kind multi width", widthPx("end $kind multi"), widthPx("$name $kind multi"))
            }
        }
        listOf("min", "max").forEach { kind ->
            assertEquals(
                "$kind multi width difference",
                forGlyph - forTwoLinesLtr,
                widthPx("end $kind multi") - widthPx("start $kind multi"),
            )
        }

        // Taller lines: a second one doesn't fit in the glyph's equivalent rectangle, so a start cut pads for one line.
        val tallLinesStart = sidesPx("tall lines start")
        assertEquals("tall lines start pads like a one-line field", sidesPx("tall lines start single"), tallLinesStart)
        assertEquals("tall lines end pads for the glyph", sidesPx("tall lines end single"), sidesPx("tall lines end"))
        assertTrue(
            "tall lines start ($tallLinesStart) pads less than the glyph needs at the end",
            tallLinesStart < sidesPx("tall lines end"),
        )

        // Two lines stay clear of the ring along the start cut on rendered pixels too.
        val twoLineSide = sidesPx("start two lines") / 2f
        val twoLineTop = textTopPx("start two lines")
        val twoLineDist = (twoLineSide + twoLineTop - boxHeight / 2f) / sqrt(2f)
        val twoLinesField = composeRule.onNodeWithTag("start two lines").performScrollTo()
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        twoLinesField.requestFocus().assertIsFocused()
        val twoLinesPixels = twoLinesField.captureToImage().toPixelMap()
        val footDelta = twoLineDist / sqrt(2f)
        val footX = twoLineSide - footDelta
        val footY = twoLineTop - footDelta
        fun startCutLuminance(distanceFromCut: Float): Float {
            val offset = distanceFromCut / sqrt(2f)
            return twoLinesPixels[(footX + offset).toInt(), (footY + offset).toInt()].luminance()
        }
        assertTrue("start cut focus ring black band", startCutLuminance(ringInsetPx + ringWidthPx / 2f) < 0.2f)
        assertTrue("start cut focus ring white halo", startCutLuminance(ringPx - haloPx / 2f) > 0.8f)
        assertTrue("clear surface inside ring before two-line corner", startCutLuminance((ringPx + twoLineDist) / 2f) > 0.8f)

        val cut63Start = sidesPx("cut 63 start", 100.dp)
        val cut63End = sidesPx("cut 63 end", 100.dp)
        assertTrue("63% cut glyph ($cut63End) needs more room than text ($cut63Start)", cut63End > cut63Start)
        assertEquals("abs 63 left ltr pads for text", cut63Start, sidesPx("abs cut 63 left ltr", 100.dp))
        assertEquals("abs 63 left rtl pads for glyph", cut63End, sidesPx("abs cut 63 left rtl", 100.dp))

        // Two lines are again the most that are no taller than the 100dp circle's equivalent rectangle (41.5dp).
        val cappedBoxHeight = heightPx("capped 63 start two lines")
        assertEquals("capped 63 start two lines", 2, textLayout("capped 63 start two lines").lineCount)
        val cappedTwoLineTop = textTopPx("capped 63 start two lines")
        val cut63TwoLines = sidesClearing(tag = "capped 63 start two lines", shape = CutCornerShape(topStartPercent = 63))
        assertTrue(
            "63% cut: two lines need more room ($cut63TwoLines) than one ($cut63Start), less than the glyph ($cut63End)",
            cut63TwoLines in (cut63Start + 1) until cut63End,
        )
        listOf("cut 63 start", "abs cut 63 left ltr").forEach { tag ->
            assertEquals("$tag multi pads for two lines", cut63TwoLines, sidesPx("$tag multi", 100.dp))
        }
        listOf("cut 63 end", "abs cut 63 left rtl").forEach { tag ->
            assertEquals("$tag multi pads for the glyph", cut63End, sidesPx("$tag multi", 100.dp))
        }

        // Height-constrained (132dp slot in 116dp box) start cuts ignore endInset on multi-line fields, which pad for
        // two lines as they do beside the 100dp glyph, while end cuts and SingleLine fields keep endInset.
        assertEquals("capped 63 start single tightens", cut63Start, sidesPx("capped 63 start", 132.dp))
        listOf(
            "capped 63 start multi",
            "capped 63 start multi min",
            "capped 63 start multi max",
            "capped 63 start two lines",
            "capped abs 63 left ltr multi",
        ).forEach { tag ->
            assertEquals("$tag ignores endInset", cut63TwoLines, sidesPx(tag, 132.dp))
        }
        assertEquals("capped abs 63 left ltr single tightens", cut63Start, sidesPx("capped abs 63 left ltr", 132.dp))
        val cappedEndSingle = sidesPx("capped 63 end", 132.dp)
        assertTrue("capped 63 end uses endInset ($cappedEndSingle < $cut63End)", cappedEndSingle < cut63End)
        assertEquals("capped 63 end multi keeps endInset", cappedEndSingle, sidesPx("capped 63 end multi", 132.dp))
        assertEquals("capped abs 63 left rtl single keeps endInset", cappedEndSingle, sidesPx("capped abs 63 left rtl", 132.dp))
        assertEquals("capped abs 63 left rtl multi keeps endInset", cappedEndSingle, sidesPx("capped abs 63 left rtl multi", 132.dp))

        val cappedTwoLineSide = sidesPx("capped 63 start two lines", 132.dp) / 2f
        val cappedTwoLineDist = (cappedTwoLineSide + cappedTwoLineTop - cappedBoxHeight * 0.63f) / sqrt(2f)
        assertTrue(
            "two lines clear height-constrained 63% start cut ring: dist=$cappedTwoLineDist need=$ringPx",
            cappedTwoLineDist >= ringPx,
        )

        // Three lines beside the 120dp circle: the 50% start cut pads for them, more than the inset glyph needs at the
        // 55% end cut, and they stay clear of the ring.
        val asymBoxHeight = heightPx("asym 50 55 three lines")
        assertEquals("asym 50 55 three lines", 3, textLayout("asym 50 55 three lines").lineCount)
        val threeLineTop = textTopPx("asym 50 55 three lines")
        val forThreeLines = sidesClearing(tag = "asym 50 55 three lines", shape = start50)
        val asymSingle = sidesPx("asym 50 55 single", 148.dp)
        val asymMulti = sidesPx("asym 50 55 multi", 148.dp)
        assertTrue("three lines at the 50% start cut ($asymMulti) beat the inset 55% end cut ($asymSingle)", asymMulti > asymSingle)
        assertEquals("asym 50 55 multi pads for three lines", forThreeLines, asymMulti)
        val threeLineSide = sidesPx("asym 50 55 three lines", 148.dp) / 2f
        assertEquals("asym 50 55 three lines", forThreeLines / 2f, threeLineSide)
        val threeLineDist = (threeLineSide + threeLineTop - asymBoxHeight / 2f) / sqrt(2f)
        assertTrue(
            "three lines clear the 50% start cut ring: dist=$threeLineDist need=$ringPx",
            threeLineDist >= ringPx,
        )

        val customTextOnly = sidesClearing(tag = "custom start ltr", shape = customStart50)
        listOf("custom start ltr single", "custom start rtl single", "custom start ltr", "custom start rtl")
            .forEach { tag ->
                val sides = sidesPx(tag)
                assertTrue("$tag keeps conservative glyph clearance ($sides > $customTextOnly)", sides > customTextOnly)
            }
        val cappedCustomSingle = sidesPx("capped custom start single", 132.dp)
        val cappedCustomMulti = sidesPx("capped custom start multi", 132.dp)
        assertTrue(
            "capped custom multi ($cappedCustomMulti) pads for two lines while single ($cappedCustomSingle) doesn't",
            cappedCustomMulti > cappedCustomSingle,
        )
        assertEquals(
            "capped custom multi pads for two lines",
            sidesClearing(tag = "capped 63 start two lines", shape = customStart50),
            cappedCustomMulti,
        )

        assertTrue("wrap start wraps", textLayout("wrap start measured").lineCount > 1)
        assertTrue("wrap end wraps", textLayout("wrap end measured").lineCount > 1)
        assertEquals("wrapping text keeps two lines' room at a start cut", forTwoLinesLtr, sidesPx("wrap start measured"))
        assertEquals("wrapping text keeps the glyph's room at an end cut", forGlyph, sidesPx("wrap end measured"))
        assertEquals("wrap start minH matches measured", heightPx("wrap start measured"), heightPx("wrap start minH"))
        assertEquals("wrap start maxH matches measured", heightPx("wrap start measured"), heightPx("wrap start maxH"))
        assertEquals("wrap end minH matches measured", heightPx("wrap end measured"), heightPx("wrap end minH"))
        assertEquals("wrap end maxH matches measured", heightPx("wrap end measured"), heightPx("wrap end maxH"))
    }

    // Two lines whose last one is empty, as after a line break at the end, can be taller than two lines of text: by a
    // pixel in a right-to-left layout with a tall proportional line height. A start cut pads for the taller of them,
    // so both stay clear of the ring.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun startCutsClearTwoLinesThatEndInALineBreak() {
        val body = RisoThemeDefaults.typography.body.copy(
            lineHeight = 40.sp,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Proportional,
                trim = LineHeightStyle.Trim.Both,
            ),
        )
        val directions = mapOf("ltr" to LayoutDirection.Ltr, "rtl" to LayoutDirection.Rtl)
        val texts = mapOf(
            "two lines" to "Page\nLine",
            "line break" to "Page\n",
            "leading break" to "\nPage",
            "blank lines" to "\n",
        )
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                directions.forEach { (direction, layoutDirection) ->
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                        // Two lines are no taller than the 160dp glyph's equivalent rectangle (66.5dp). Three are.
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = CutCornerShape(topStartPercent = 50)),
                            layout = RisoLayoutTokens(glyphSize = 160.dp),
                        ) {
                            texts.forEach { (name, text) ->
                                RisoTextField(
                                    state = rememberTextFieldState(text),
                                    modifier = Modifier.width(400.dp).testTag("$direction $name"),
                                    isError = true,
                                    showFallbackError = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val ringPx = with(composeRule.density) { (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx() }
        val glyphSpace = with(composeRule.density) { (160.dp + RisoThemeDefaults.spacing.small).roundToPx() }
        directions.keys.forEach { direction ->
            val heights = texts.keys.associateWith { name ->
                val tag = "$direction $name"
                val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
                val layout = textLayout(tag)
                assertEquals(tag, 2, layout.lineCount)
                val side = (box.width - layout.size.width - glyphSpace) / 2f
                val top = (box.height - layout.size.height) / 2f
                val distance = (side + top - box.height / 2f) / sqrt(2f)
                assertTrue("$tag reaches the ring: dist=$distance need=$ringPx side=$side top=$top", distance >= ringPx)
                layout.size.height
            }
            val filled = heights.getValue("two lines")
            val trailingBreak = heights.getValue("line break")
            if (direction == "rtl") {
                assertTrue("rtl line break is taller than two filled lines: $heights", trailingBreak > filled)
            } else {
                assertTrue("$direction lines end no shorter with a line break: $heights", trailingBreak >= filled)
            }
        }
    }

    // A start cut never pads for more lines than MultiLine.maxHeightInLines allows, even when more lines would fit
    // inside the glyph's equivalent rectangle. Toggling isError lazily measures the multi-line heights and widens
    // to match an initially errored field.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun startCutsRespectMultiLineMaxHeightInLines() {
        val body = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val start50 = CutCornerShape(topStartPercent = 50)
        // With a 120dp glyph (50dp equivalent rectangle) and 16sp lines (30dp for 2 lines, 46dp for 3 lines), up to
        // three lines fit inside the rectangle.
        val limits = listOf(
            "single" to TextFieldLineLimits.SingleLine,
            "max 1" to TextFieldLineLimits.MultiLine(maxHeightInLines = 1),
            "max 2" to TextFieldLineLimits.MultiLine(maxHeightInLines = 2),
            "max 3" to TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
            "default" to TextFieldLineLimits.Default,
        )
        val toggledError = mutableStateOf(false)
        composeRule.setContent {
            RisoTheme(
                typography = RisoTypography(body = body),
                shapes = RisoShapes(control = start50),
                layout = RisoLayoutTokens(glyphSize = 120.dp),
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    limits.forEach { (name, lineLimits) ->
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(400.dp).testTag("$name fixed"),
                            isError = true,
                            showFallbackError = false,
                            lineLimits = lineLimits,
                        )
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max).forEach { (kind, size) ->
                                RisoTextField(
                                    state = rememberTextFieldState("Page"),
                                    modifier = Modifier.width(size).testTag("$name $kind"),
                                    isError = true,
                                    showFallbackError = false,
                                    lineLimits = lineLimits,
                                )
                            }
                        }
                    }
                    RisoTextField(
                        state = rememberTextFieldState("Page\nLine"),
                        modifier = Modifier.width(400.dp).testTag("two lines"),
                        isError = true,
                        showFallbackError = false,
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 2),
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page\nLine\nMore"),
                        modifier = Modifier.width(400.dp).testTag("three lines"),
                        isError = true,
                        showFallbackError = false,
                    )
                    RisoTextField(
                        state = rememberTextFieldState("Page"),
                        modifier = Modifier.width(400.dp).testTag("toggled error"),
                        isError = toggledError.value,
                        showFallbackError = false,
                    )
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val glyphSpacePx = with(composeRule.density) { (120.dp + RisoThemeDefaults.spacing.small).roundToPx() }
        fun sidesPx(tag: String): Int =
            composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width - textLayout(tag).size.width - glyphSpacePx

        fun widthPx(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width
        fun sidesClearing(tag: String): Int {
            val boxHeight = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.height
            val textHeight = textLayout(tag).size.height
            return 2 * borders.ringSideClearancePx(
                shape = start50,
                outlineWidth = borders.strong,
                density = composeRule.density,
                heightPx = boxHeight.toFloat(),
                verticalPaddingPx = (boxHeight - textHeight) / 2f,
            )
        }

        val forOne = sidesClearing("single fixed")
        val forTwo = sidesClearing("two lines")
        val forThree = sidesClearing("three lines")
        assertTrue("clearances strictly increase ($forOne < $forTwo < $forThree)", forOne < forTwo && forTwo < forThree)

        assertEquals("single", forOne, sidesPx("single fixed"))
        assertEquals("max 1", forOne, sidesPx("max 1 fixed"))
        assertEquals("max 2", forTwo, sidesPx("max 2 fixed"))
        assertEquals("max 3", forThree, sidesPx("max 3 fixed"))
        assertEquals("default", forThree, sidesPx("default fixed"))

        listOf("min", "max").forEach { kind ->
            assertEquals("max 1 $kind matches single", widthPx("single $kind"), widthPx("max 1 $kind"))
            assertEquals("max 3 $kind matches default", widthPx("default $kind"), widthPx("max 3 $kind"))
            assertEquals(
                "max 2 $kind width difference from single",
                forTwo - forOne,
                widthPx("max 2 $kind") - widthPx("single $kind"),
            )
            assertEquals(
                "default $kind width difference from max 2",
                forThree - forTwo,
                widthPx("default $kind") - widthPx("max 2 $kind"),
            )
        }

        composeRule.runOnIdle { toggledError.value = true }
        composeRule.waitForIdle()
        assertEquals("toggled error matches initially errored field", forThree, sidesPx("toggled error"))
    }

    // A downloadable font can finish loading after a field is first shown, with taller lines than the fallback font had.
    // The field then pads its percentage corners for the loaded font's lines (including multi-line added height,
    // intrinsic widths, and an error glyph toggled off before load and back on afterward), like a field first shown
    // with it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun percentageCornersPadForAFontThatLoadsLater() {
        val typeface = CompletableDeferred<Typeface>()
        val loadedTypeface = Typeface.create("casual", Typeface.NORMAL)
        assertTrue("expected casual typeface to differ from default", loadedTypeface != Typeface.DEFAULT)
        val body = RisoThemeDefaults.typography.body.copy(fontFamily = FontFamily(LateFont(typeface)))
        val isLoadedShown = mutableStateOf(false)
        val isToggledError = mutableStateOf(true)
        val cases = listOf(
            Triple("plain", false, TextFieldLineLimits.Default),
            Triple("two lines", true, TextFieldLineLimits.MultiLine(maxHeightInLines = 2)),
            Triple("three lines", true, TextFieldLineLimits.MultiLine(maxHeightInLines = 3)),
        )

        @Composable
        fun Fields(prefix: String) {
            cases.forEach { (kind, isError, lineLimits) ->
                RisoTextField(
                    state = rememberTextFieldState("Page\nLine"),
                    modifier = Modifier.width(400.dp).testTag("$prefix $kind"),
                    isError = isError,
                    showFallbackError = false,
                    lineLimits = lineLimits,
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max).forEach { (intrinsic, size) ->
                        RisoTextField(
                            state = rememberTextFieldState("Page"),
                            modifier = Modifier.width(size).testTag("$prefix $kind $intrinsic"),
                            isError = isError,
                            showFallbackError = false,
                            lineLimits = lineLimits,
                        )
                    }
                }
            }
        }

        try {
            composeRule.setContent {
                // Three lines of either font are no taller than the 220dp glyph's equivalent rectangle (91.5dp).
                RisoTheme(
                    typography = RisoTypography(body = body),
                    shapes = RisoShapes(control = CutCornerShape(topStartPercent = 50)),
                    layout = RisoLayoutTokens(glyphSize = 220.dp),
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Fields(prefix = "early")
                        RisoTextField(
                            state = rememberTextFieldState("Page\nLine"),
                            modifier = Modifier.width(400.dp).testTag("toggled error"),
                            isError = isToggledError.value,
                            showFallbackError = false,
                            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                        )
                        if (isLoadedShown.value) Fields(prefix = "late")
                    }
                }
            }

            fun widthPx(tag: String): Int = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width

            val kinds = cases.map { (kind, _, _) -> kind }
            val fallback = kinds.associateWith { kind -> textLayout("early $kind").size }
            val fallbackIntrinsics = kinds.associateWith { kind ->
                widthPx("early $kind min") to widthPx("early $kind max")
            }

            // Hide the error glyph while the font is still loading so its cached multi-line entries go stale off-path.
            composeRule.runOnIdle { isToggledError.value = false }
            composeRule.waitForIdle()

            typeface.complete(loadedTypeface)
            // The font resolves on a background thread, which the rule doesn't wait for.
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                kinds.all { kind -> textLayout("early $kind").size.height > fallback.getValue(kind).height }
            }

            // Capture early sizes before revealing late fields so the parent recomposition cannot mask a stale result.
            val early = kinds.associateWith { kind -> textLayout("early $kind").size }
            val earlyIntrinsics = kinds.associateWith { kind ->
                widthPx("early $kind min") to widthPx("early $kind max")
            }

            composeRule.runOnIdle {
                isLoadedShown.value = true
                isToggledError.value = true
            }
            composeRule.waitForIdle()

            assertTrue(
                "three lines pads more than two lines after load: ${early.getValue("three lines").width} < ${early.getValue("two lines").width}",
                early.getValue("three lines").width < early.getValue("two lines").width,
            )
            assertEquals(
                "toggled error matches a field first shown with the font",
                textLayout("late three lines").size,
                textLayout("toggled error").size,
            )
            kinds.forEach { kind ->
                val earlySize = early.getValue(kind)
                assertEquals("$kind matches a field first shown with the font", textLayout("late $kind").size, earlySize)
                val fallbackWidth = fallback.getValue(kind).width
                assertTrue("$kind pads more for taller lines: ${earlySize.width} < $fallbackWidth", earlySize.width < fallbackWidth)

                val (earlyMin, earlyMax) = earlyIntrinsics.getValue(kind)
                val (fallbackMin, fallbackMax) = fallbackIntrinsics.getValue(kind)
                assertEquals("$kind min intrinsic matches late", widthPx("late $kind min"), earlyMin)
                assertEquals("$kind max intrinsic matches late", widthPx("late $kind max"), earlyMax)
                assertTrue("$kind min intrinsic widens for taller lines: $earlyMin > $fallbackMin", earlyMin > fallbackMin)
                assertTrue("$kind max intrinsic widens for taller lines: $earlyMax > $fallbackMax", earlyMax > fallbackMax)
            }
        } finally {
            typeface.cancel()
        }
    }

    // A cut at the start pads for the most whole lines (up to maxLines) that are no taller than the glyph's equivalent
    // rectangle, going by the line heights it's given instead of a font: two lines exactly as tall as the rectangle,
    // further lines, maxLines caps, and lines that add no height. It pads for one line when two are taller, when the
    // control never shows a second line, and when twoLineHeight isn't usable (including when addedLineHeight is valid),
    // in measuring and intrinsic widths alike.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun startCutsPadForTheWholeLinesNoTallerThanTheGlyphsRectangle() {
        val startCut = CutCornerShape(topStartPercent = 50)
        val oneLine = 14.dp
        // At xhdpi an 80dp circle clears a 45-degree cut like a 33.5dp rectangle, and a 120dp circle like a 50dp one.
        val cases = listOf(
            StartLinesCase(name = "two lines", glyph = 80.dp, twoLines = 30.dp, added = 16.dp, cleared = 30.dp),
            StartLinesCase(name = "two exactly", glyph = 80.dp, twoLines = 33.5.dp, added = 16.dp, cleared = 33.5.dp),
            StartLinesCase(name = "two too tall", glyph = 80.dp, twoLines = 34.dp, added = 16.dp, cleared = oneLine),
            StartLinesCase(name = "three lines", glyph = 120.dp, twoLines = 30.dp, added = 16.dp, cleared = 46.dp),
            StartLinesCase(name = "four exactly", glyph = 120.dp, twoLines = 30.dp, added = 10.dp, cleared = 50.dp),
            StartLinesCase(
                name = "capped at two",
                glyph = 120.dp,
                twoLines = 30.dp,
                added = 16.dp,
                cleared = 30.dp,
                maxLines = 2,
            ),
            StartLinesCase(
                name = "capped at three",
                glyph = 120.dp,
                twoLines = 30.dp,
                added = 10.dp,
                cleared = 40.dp,
                maxLines = 3,
            ),
            StartLinesCase(name = "no added height", glyph = 120.dp, twoLines = 30.dp, added = 0.dp, cleared = 30.dp),
            StartLinesCase(
                name = "one line",
                glyph = 80.dp,
                twoLines = 30.dp,
                added = 16.dp,
                cleared = oneLine,
                maxLines = 1,
            ),
            StartLinesCase(
                name = "unspecified",
                glyph = 80.dp,
                twoLines = Dp.Unspecified,
                added = Dp.Unspecified,
                cleared = oneLine,
            ),
            StartLinesCase(
                name = "unspecified two lines with added",
                glyph = 80.dp,
                twoLines = Dp.Unspecified,
                added = 16.dp,
                cleared = oneLine,
            ),
            StartLinesCase(
                name = "zero two lines with added",
                glyph = 80.dp,
                twoLines = 0.dp,
                added = 16.dp,
                cleared = oneLine,
            ),
            StartLinesCase(
                name = "shorter than one line",
                glyph = 80.dp,
                twoLines = 10.dp,
                added = 16.dp,
                cleared = oneLine,
            ),
            StartLinesCase(name = "infinite", glyph = 80.dp, twoLines = Dp.Infinity, added = 16.dp, cleared = oneLine),
            StartLinesCase(name = "negative", glyph = 80.dp, twoLines = (-30).dp, added = 16.dp, cleared = oneLine),
        )
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    cases.forEach { case ->
                        val padding = Modifier.ringClearancePadding(
                            minimumPadding = RisoTheme.spacing.small,
                            shape = startCut,
                            outlineWidth = RisoTheme.borders.strong,
                            percentageSides = PercentageSideClearance(
                                minimumHeight = RisoTheme.layout.minimumTouchTarget,
                                lineHeight = oneLine,
                                twoLineHeight = case.twoLines,
                                addedLineHeight = case.added,
                                glyphDiameter = case.glyph,
                                maxLines = case.maxLines,
                            ),
                        )
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            Box(modifier = Modifier.testTag("${case.name} measured").then(padding)) {
                                Box(modifier = Modifier.size(width = 40.dp, height = oneLine))
                            }
                        }
                        listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max).forEach { (kind, size) ->
                            Box(modifier = Modifier.testTag("${case.name} $kind").width(size).then(padding)) {
                                Box(modifier = Modifier.size(width = 40.dp, height = oneLine))
                            }
                        }
                    }
                }
            }
        }

        val borders = RisoThemeDefaults.borders
        val contentPx = with(composeRule.density) { 40.dp.roundToPx() }
        val sides = cases.associate { case ->
            // The box wraps the glyph and the padding above and below it, and the cleared lines are centered in it.
            val boxPx = with(composeRule.density) { (case.glyph + RisoThemeDefaults.spacing.small * 2).toPx() }
            val clearedPx = with(composeRule.density) { case.cleared.toPx() }
            val expected = 2 * borders.ringSideClearancePx(
                shape = startCut,
                outlineWidth = borders.strong,
                density = composeRule.density,
                heightPx = boxPx,
                verticalPaddingPx = (boxPx - clearedPx) / 2f,
            )
            listOf("measured", "min", "max").forEach { kind ->
                val tag = "${case.name} $kind"
                assertEquals(tag, contentPx + expected, composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width)
            }
            case.name to expected
        }
        assertTrue("two lines pad more than one: $sides", sides.getValue("two lines") > sides.getValue("one line"))
        assertTrue("taller lines pad more: $sides", sides.getValue("two exactly") > sides.getValue("two lines"))
        assertTrue("three lines pad more than two: $sides", sides.getValue("three lines") > sides.getValue("two lines"))
        assertTrue("four lines pad more than three: $sides", sides.getValue("four exactly") > sides.getValue("three lines"))
        assertTrue(
            "capped at two pads less than three: $sides",
            sides.getValue("capped at two") < sides.getValue("three lines"),
        )
        assertTrue(
            "capped at three pads less than four: $sides",
            sides.getValue("capped at three") < sides.getValue("four exactly"),
        )
    }

    // Both AbsoluteCutCornerShape and unrecognized CornerBasedShape subclasses keep diagonal glyph clearance so tall
    // error glyphs stay clear of the focus ring (and conservative diagonal bound for custom shapes).
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun tallGlyphClearsRingInAbsoluteCutAndCustomCornerShapes() {
        val body = RisoThemeDefaults.typography.body.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val shapes = mapOf(
            "absolute cut" to AbsoluteCutCornerShape(percent = 50),
            "custom" to CustomPercentageCornerShape(percent = 50),
        )
        val diameters = listOf(24.dp, 56.dp, 80.dp)
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                shapes.forEach { (name, shape) ->
                    diameters.forEach { diameter ->
                        RisoTheme(
                            typography = RisoTypography(body = body),
                            shapes = RisoShapes(control = shape),
                            layout = RisoLayoutTokens(glyphSize = diameter),
                        ) {
                            RisoTextField(
                                state = rememberTextFieldState("Page"),
                                modifier = Modifier.width(400.dp).testTag("$name $diameter"),
                                isError = true,
                                showFallbackError = false,
                            )
                        }
                    }
                }
            }
        }

        val ringPx = with(composeRule.density) {
            (RisoThemeDefaults.borders.outlineRingInset(RisoThemeDefaults.borders.strong) +
                RisoThemeDefaults.borders.ringDepth()).toPx()
        }
        val haloPx = with(composeRule.density) { RisoThemeDefaults.borders.haloWidth().toPx() }
        fun sidePaddingPx(tag: String, diameter: Dp): Int {
            val glyphSpacePx = with(composeRule.density) { (diameter + RisoThemeDefaults.spacing.small).roundToPx() }
            return composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width -
                textLayout(tag).size.width - glyphSpacePx
        }

        val reference = 24.dp
        shapes.keys.forEach { name ->
            val refPadding = sidePaddingPx("$name $reference", reference)
            listOf(56.dp, 80.dp).forEach { diameter ->
                val tag = "$name $diameter"
                val padding = sidePaddingPx(tag, diameter)
                assertTrue("$tag padding ($padding) should exceed 24dp ref ($refPadding)", padding > refPadding)
                val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
                val glyphPx = with(composeRule.density) { diameter.roundToPx() }
                val radius = glyphPx / 2f
                val corner = box.height / 2f
                val x = padding / 2f
                val y = (box.height - glyphPx) / 2f
                val cutoff = if (name == "absolute cut") {
                    corner + ringPx * sqrt(2f)
                } else {
                    corner + ringPx * 2f + haloPx * (sqrt(2f) - 1f)
                }
                assertTrue(
                    "$tag glyph ($glyphPx px) reaches the ring: x=$x y=$y in $box",
                    x >= ringPx && y >= ringPx && (x + radius + corner - cutoff) / sqrt(2f) >= radius,
                )
            }
        }
    }

    // Unbounded Constraints.Infinity bounds must stay infinite (never turning into finite Int.MAX_VALUE.toFloat() or
    // losing glyph room under huge required widths), and non-finite/negative glyphDiameter inputs must sanitize cleanly.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun infiniteCornersAndNonFiniteGlyphsStayBoundedInRingClearance() {
        val loneInfiniteCut = CutCornerShape(topStart = Dp.Infinity, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
        val cutHalf = CutCornerShape(percent = 50)
        val nonFiniteGlyphs = listOf(
            "zero" to 0.dp,
            "unspecified" to Dp.Unspecified,
            "infinite" to Dp.Infinity,
            "negative" to (-16).dp,
        )
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                RisoTheme {
                    listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max).forEach { (kind, size) ->
                        Box(
                            modifier = Modifier
                                .testTag("inf $kind")
                                .width(size)
                                .ringClearancePadding(
                                    minimumPadding = RisoTheme.spacing.small,
                                    shape = loneInfiniteCut,
                                    outlineWidth = RisoTheme.borders.strong,
                                    percentageSides = PercentageSideClearance(
                                        minimumHeight = RisoTheme.layout.minimumTouchTarget,
                                        lineHeight = 24.dp,
                                    ),
                                ),
                        ) {
                            Box(modifier = Modifier.size(width = 15.dp, height = 24.dp))
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Box(
                            modifier = Modifier
                                .testTag("inf unbounded")
                                .ringClearancePadding(
                                    minimumPadding = RisoTheme.spacing.small,
                                    shape = loneInfiniteCut,
                                    outlineWidth = RisoTheme.borders.strong,
                                    percentageSides = PercentageSideClearance(
                                        minimumHeight = RisoTheme.layout.minimumTouchTarget,
                                        lineHeight = 24.dp,
                                    ),
                                ),
                        ) {
                            Box(modifier = Modifier.size(width = 15.dp, height = 24.dp))
                        }
                    }
                    nonFiniteGlyphs.forEach { (name, diameter) ->
                        Box(
                            modifier = Modifier
                                .testTag("glyph $name")
                                .width(IntrinsicSize.Min)
                                .ringClearancePadding(
                                    minimumPadding = RisoTheme.spacing.small,
                                    shape = cutHalf,
                                    outlineWidth = RisoTheme.borders.strong,
                                    percentageSides = PercentageSideClearance(
                                        minimumHeight = RisoTheme.layout.minimumTouchTarget,
                                        lineHeight = 16.dp,
                                        glyphDiameter = diameter,
                                    ),
                                ),
                        ) {
                            Box(modifier = Modifier.size(width = 40.dp, height = 16.dp))
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            "unbounded null" to null,
                            "unbounded huge" to ContentWidths(
                                required = Int.MAX_VALUE.dp,
                                wanted = Int.MAX_VALUE.dp,
                                reduced = 24.dp,
                            ),
                        ).forEach { (name, widths) ->
                            Box(
                                modifier = Modifier
                                    .testTag(name)
                                    .ringClearancePadding(
                                        minimumPadding = RisoTheme.spacing.small,
                                        shape = cutHalf,
                                        outlineWidth = RisoTheme.borders.strong,
                                        percentageSides = PercentageSideClearance(
                                            minimumHeight = RisoTheme.layout.minimumTouchTarget,
                                            lineHeight = 16.dp,
                                            glyphDiameter = 56.dp,
                                        ),
                                        contentWidths = widths,
                                    ),
                            ) {
                                Box(modifier = Modifier.size(width = 40.dp, height = 16.dp))
                            }
                        }
                    }
                }
            }
        }

        // At xhdpi (2px/dp): 15dp content = 30px. With maxBoundPx = Float.POSITIVE_INFINITY, vertical = 36px (18dp),
        // height = 120px (60dp), clearance = 45px -> total width = 30 + 90 = 120px (vs 174px if Int.MAX_VALUE.toFloat()).
        val expectedInfWidth = with(composeRule.density) { 15.dp.roundToPx() } +
            RisoThemeDefaults.borders.ringSideClearancePx(
                shape = loneInfiniteCut,
                outlineWidth = RisoThemeDefaults.borders.strong,
                density = composeRule.density,
                heightPx = with(composeRule.density) { 60.dp.toPx() },
                verticalPaddingPx = with(composeRule.density) { 18.dp.toPx() },
            ) * 2
        listOf("inf min", "inf max", "inf unbounded").forEach { tag ->
            assertEquals(tag, expectedInfWidth, composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width)
        }

        val zeroGlyphWidth = composeRule.onNodeWithTag("glyph zero").fetchSemanticsNode().size.width
        listOf("unspecified", "infinite", "negative").forEach { name ->
            assertEquals(
                "glyph $name matches 0.dp",
                zeroGlyphWidth,
                composeRule.onNodeWithTag("glyph $name").fetchSemanticsNode().size.width,
            )
        }

        assertEquals(
            "unbounded maxWidth keeps tall glyph clearance regardless of huge ContentWidths.required",
            composeRule.onNodeWithTag("unbounded null").fetchSemanticsNode().size.width,
            composeRule.onNodeWithTag("unbounded huge").fetchSemanticsNode().size.width,
        )
    }

    // A field narrower than its text and corner clearance gives up the clearance whether or not it has an error glyph,
    // so a two-digit count stays on one line, including under larger body typography.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun narrowFieldsWithoutAGlyphKeepRoomForTwoDigits() {
        val widths = listOf(48, 56, 64)
        val largeMono = RisoThemeDefaults.typography.body.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 32.sp,
            lineHeight = 40.sp,
        )
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                largeCorners.forEach { (name, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        widths.forEach { width ->
                            Row(modifier = Modifier.width(width.dp).height(IntrinsicSize.Min)) {
                                RisoTextField(
                                    state = rememberTextFieldState("42"),
                                    modifier = Modifier.weight(1f).testTag("$name $width"),
                                )
                            }
                        }
                    }
                }
                RisoTheme(
                    typography = RisoTypography(body = largeMono),
                    shapes = RisoShapes(control = CutCornerShape(percent = 50)),
                ) {
                    Row(modifier = Modifier.width(64.dp).height(IntrinsicSize.Min)) {
                        RisoTextField(
                            state = rememberTextFieldState("42"),
                            modifier = Modifier.weight(1f).testTag("large mono 64"),
                        )
                    }
                }
            }
        }

        largeCorners.keys.forEach { name ->
            widths.forEach { width ->
                val layout = textLayout("$name $width")
                val box = composeRule.onNodeWithTag("$name $width").fetchSemanticsNode().size
                assertEquals("$name $width lines in ${layout.size} of $box", 1, layout.lineCount)
                assertTrue("$name $width text ${layout.size} doesn't fit in $box", layout.size.height <= box.height)
            }
        }
        val largeLayout = textLayout("large mono 64")
        val largeBox = composeRule.onNodeWithTag("large mono 64").fetchSemanticsNode().size
        assertEquals("large mono 64 lines in ${largeLayout.size} of $largeBox", 1, largeLayout.lineCount)
        assertTrue(
            "large mono 64 text ${largeLayout.size} doesn't fit in $largeBox",
            largeLayout.size.height <= largeBox.height,
        )
    }

    // A field asked for its natural width asks for enough to keep its corner clearance, even around a single digit.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun fieldsSizedToTheirIntrinsicWidthKeepTheirCornerClearance() {
        val sizes = mapOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        val texts = listOf("", "7", "42")
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                largeCorners.forEach { (name, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        RisoTextField(
                            state = rememberTextFieldState("7"),
                            modifier = Modifier.width(400.dp).testTag("$name wide"),
                        )
                        sizes.forEach { (sizeName, size) ->
                            texts.forEach { text ->
                                RisoTextField(
                                    state = rememberTextFieldState(text),
                                    modifier = Modifier.width(size).testTag("$name $sizeName '$text'"),
                                )
                            }
                        }
                    }
                }
            }
        }

        fun bothSides(tag: String) =
            composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width - textLayout(tag).size.width
        largeCorners.keys.forEach { name ->
            sizes.keys.forEach { sizeName ->
                texts.forEach { text ->
                    val tag = "$name $sizeName '$text'"
                    assertEquals("$tag side padding", bothSides("$name wide"), bothSides(tag))
                }
            }
        }
    }

    // Heavy borders can make percentage-corner side clearance exceed 3/8 of wanted + 2 * clearance; intrinsic width
    // still asks for enough width that the width cap doesn't shave off clearance when the field is measured.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun heavyBorderPercentageFieldsKeepTheirCornerClearanceAtIntrinsicWidth() {
        val borderPresets = mapOf(
            "medium heavy" to RisoBorders(standard = 4.dp, strong = 6.dp),
            "very heavy" to RisoBorders(standard = 6.dp, strong = 10.dp),
        )
        val shapes = mapOf("pill" to CircleShape, "cut" to CutCornerShape(percent = 50))
        val sizes = mapOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        val texts = listOf("", "7", "42")
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                borderPresets.forEach { (borderName, borders) ->
                    shapes.forEach { (shapeName, shape) ->
                        RisoTheme(borders = borders, shapes = RisoShapes(control = shape)) {
                            listOf(false, true).forEach { isError ->
                                RisoTextField(
                                    state = rememberTextFieldState("7"),
                                    modifier = Modifier.width(400.dp).testTag("$borderName $shapeName $isError wide"),
                                    isError = isError,
                                    showFallbackError = false,
                                )
                                sizes.forEach { (sizeName, size) ->
                                    texts.forEach { text ->
                                        RisoTextField(
                                            state = rememberTextFieldState(text),
                                            modifier = Modifier.width(size)
                                                .testTag("$borderName $shapeName $isError $sizeName '$text'"),
                                            isError = isError,
                                            showFallbackError = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val glyphSpacePx = with(composeRule.density) {
            (RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small).roundToPx()
        }
        fun bothSides(tag: String, isError: Boolean): Int {
            val glyphOffset = if (isError) glyphSpacePx else 0
            return composeRule.onNodeWithTag(tag).fetchSemanticsNode().size.width -
                textLayout(tag).size.width - glyphOffset
        }
        borderPresets.forEach { (borderName, borders) ->
            val ringPx = with(composeRule.density) {
                (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx()
            }
            shapes.keys.forEach { shapeName ->
                listOf(false, true).forEach { isError ->
                    val widePadding = bothSides("$borderName $shapeName $isError wide", isError)
                    sizes.keys.forEach { sizeName ->
                        texts.forEach { text ->
                            val tag = "$borderName $shapeName $isError $sizeName '$text'"
                            val sidePadding = bothSides(tag, isError)
                            assertEquals("$tag side padding", widePadding, sidePadding)
                            val box = composeRule.onNodeWithTag(tag).fetchSemanticsNode().size
                            val layoutSize = textLayout(tag).size
                            val corner = box.height / 2f
                            val x = sidePadding / 2f
                            val y = (box.height - layoutSize.height) / 2f
                            val isClear = if (shapeName == "pill") {
                                x >= ringPx && y >= ringPx &&
                                    hypot((corner - x).coerceAtLeast(0f), layoutSize.height / 2f) <= corner - ringPx
                            } else {
                                x + y >= corner + ringPx * sqrt(2f)
                            }
                            assertTrue("$tag text reaches the ring: x=$x y=$y in $box", isClear)
                        }
                    }
                }
            }
        }
    }

    // The side padding a percentage pill reports has to be the one it's measured with, or text that fits only the wider
    // of the two wraps onto a line the row left no height for.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun percentagePillFieldKeepsEveryLineAtItsIntrinsicHeight() {
        val text = "Count every printed page"
        val widths = (180..260 step 2).toList()
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(control = CircleShape)) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    widths.forEach { width ->
                        Row(modifier = Modifier.width(width.dp).height(IntrinsicSize.Min)) {
                            RisoTextField(
                                state = rememberTextFieldState(text),
                                modifier = Modifier.weight(1f).testTag("$width field"),
                            )
                            Box(modifier = Modifier.fillMaxHeight().testTag("$width rule"))
                        }
                    }
                }
            }
        }

        val paddingPx = with(composeRule.density) { RisoThemeDefaults.spacing.small.roundToPx() } * 2
        val lineCounts = widths.map { width ->
            val layout = textLayout("$width field")
            val box = composeRule.onNodeWithTag("$width field").fetchSemanticsNode().size
            assertTrue("$width text ${layout.size} doesn't fit in $box", layout.size.height + paddingPx <= box.height)
            assertEquals(
                "$width row height matches field",
                box.height,
                composeRule.onNodeWithTag("$width rule").fetchSemanticsNode().size.height,
            )
            layout.lineCount
        }
        assertEquals("the widths cross a line break", setOf(1, 2), lineCounts.toSet())
    }

    // The error glyph takes its room from the padding that clears the ring before it takes the text's: the ring may
    // overlap the text's edge, but the text never disappears.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun narrowErrorFieldsKeepRoomForTheirText() {
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                largeCorners.forEach { (name, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        listOf(64, 80, 160).forEach { width ->
                            listOf(true, false).forEach { isError ->
                                RisoTextField(
                                    state = rememberTextFieldState("7"),
                                    modifier = Modifier
                                        .size(width = width.dp, height = 48.dp)
                                        .testTag("$name $width $isError"),
                                    isError = isError,
                                    showFallbackError = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        fun editorWidth(tag: String) = with(composeRule.density) { textLayout(tag).size.width.toDp().value }
        largeCorners.keys.forEach { name ->
            // The regular 8dp of padding on each side, 24dp of glyph and an 8dp gap leave 16dp.
            assertEquals("$name at 64dp", 16f, editorWidth("$name 64 true"), 0.5f)
            assertTrue("$name at 80dp", editorWidth("$name 80 true") >= 24f)
            // With room for everything, the glyph doesn't change the padding.
            assertEquals("$name at 160dp", editorWidth("$name 160 false") - 32f, editorWidth("$name 160 true"), 0.5f)
        }
    }

    // A field with no room for a digit beside the glyph looks and measures as if the glyph were turned off, corner
    // clearance included. Larger text needs more room, so it hides the glyph in wider fields.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun tooNarrowErrorFieldsHideTheirGlyph() {
        val shapes = largeCorners + ("default" to RisoThemeDefaults.shapes.control)
        val fields = listOf(48 to 1f, 56 to 1f, 64 to 1f, 64 to 2f)
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                shapes.forEach { (name, shape) ->
                    fields.forEach { (width, fontScale) ->
                        listOf(true, false).forEach { showErrorGlyph ->
                            val density = Density(density = LocalDensity.current.density, fontScale = fontScale)
                            CompositionLocalProvider(LocalDensity provides density) {
                                RisoTheme(shapes = RisoShapes(control = shape)) {
                                    RisoTextField(
                                        state = rememberTextFieldState("7"),
                                        modifier = Modifier
                                            .width(width.dp)
                                            .testTag("$name $width $fontScale $showErrorGlyph"),
                                        isError = true,
                                        showErrorGlyph = showErrorGlyph,
                                        showFallbackError = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        shapes.keys.forEach { name ->
            fields.forEach { (width, fontScale) ->
                val field = "$name $width $fontScale"
                val isHidden = width < 64 || fontScale > 1f
                val (wanted, turnedOff) = listOf(true, false).map { showErrorGlyph ->
                    composeRule.onNodeWithTag("$field $showErrorGlyph").performScrollTo().captureToImage().toPixelMap()
                }
                // The edges of slanted lines are smoothed a little differently at each position on the screen.
                val looksTheSame = wanted.width == turnedOff.width &&
                    wanted.height == turnedOff.height &&
                    (0 until wanted.height).all { y ->
                        (0 until wanted.width).all { x ->
                            abs(wanted[x, y].luminance() - turnedOff[x, y].luminance()) < 0.2f
                        }
                    }
                assertEquals("$field looks as if the glyph were off", isHidden, looksTheSame)
                val widths = listOf(true, false).map { textLayout("$field $it").size.width }
                assertEquals("$field text widths $widths", isHidden, widths.first() == widths.last())
            }
        }
    }

    // A parent sizing a short error field to its intrinsic width must get a width where the glyph stays visible rather
    // than reserving room for the glyph and then hiding it during measurement.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun errorFieldSizedToIntrinsicWidthKeepsItsGlyphVisible() {
        val sizes = listOf("min" to IntrinsicSize.Min, "max" to IntrinsicSize.Max)
        val shapes = listOf("default" to RisoThemeDefaults.shapes.control, "circle" to CircleShape)
        val texts = listOf("empty" to "", "digit" to "7")
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                shapes.forEach { (shapeName, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        sizes.forEach { (sizeName, intrinsic) ->
                            texts.forEach { (textName, text) ->
                                Box(modifier = Modifier.width(intrinsic)) {
                                    RisoTextField(
                                        state = rememberTextFieldState(text),
                                        modifier = Modifier.testTag("$shapeName $sizeName $textName true"),
                                        isError = true,
                                        showErrorGlyph = true,
                                        showFallbackError = false,
                                    )
                                }
                                Box(modifier = Modifier.width(intrinsic)) {
                                    RisoTextField(
                                        state = rememberTextFieldState(text),
                                        modifier = Modifier.testTag("$shapeName $sizeName $textName false"),
                                        isError = true,
                                        showErrorGlyph = false,
                                        showFallbackError = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val minFieldPx = with(composeRule.density) { 60.dp.roundToPx() }
        val glyphSpacePx = with(composeRule.density) {
            (RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small).roundToPx()
        }
        shapes.forEach { (shapeName, _) ->
            sizes.forEach { (sizeName, _) ->
                texts.forEach { (textName, _) ->
                    val prefix = "$shapeName $sizeName $textName"
                    val tag = "$prefix true"
                    val field = composeRule.onNodeWithTag(tag)
                    val fieldWidth = field.fetchSemanticsNode().size.width
                    assertTrue("$tag width $fieldWidth < $minFieldPx", fieldWidth >= minFieldPx)
                    // Measuring at that reported width kept the glyph shown, so the editor leaves room for it.
                    val editorWidth = textLayout(tag).size.width
                    assertTrue(
                        "$tag editor $editorWidth did not leave $glyphSpacePx for the glyph in $fieldWidth",
                        editorWidth + glyphSpacePx < fieldWidth,
                    )
                    val withoutGlyphWidth = composeRule.onNodeWithTag("$prefix false").fetchSemanticsNode().size.width
                    assertTrue("$tag should be wider than without glyph ($withoutGlyphWidth)", fieldWidth > withoutGlyphWidth)
                }
            }
        }
    }

    // The glyph threshold hits 60dp at default 16sp body text, scales with custom body typography, works in RTL,
    // respects outlines wider than spacing.small, and tolerates unspecified theme tokens without crashing.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun errorGlyphThresholdHandlesExactBoundaryBodyTypographyRtlAndThickBorders() {
        val largeBody = RisoTypography(body = RisoThemeDefaults.typography.body.copy(fontSize = 32.sp, lineHeight = 40.sp))
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                RisoTheme {
                    listOf(59, 60).forEach { width ->
                        listOf(true, false).forEach { show ->
                            RisoTextField(
                                state = rememberTextFieldState("7"),
                                modifier = Modifier.width(width.dp).testTag("exact $width $show"),
                                isError = true,
                                showErrorGlyph = show,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                RisoTheme(typography = largeBody) {
                    listOf(64, 72).forEach { width ->
                        listOf(true, false).forEach { show ->
                            RisoTextField(
                                state = rememberTextFieldState("7"),
                                modifier = Modifier.width(width.dp).testTag("largeBody $width $show"),
                                isError = true,
                                showErrorGlyph = show,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RisoTheme {
                        listOf(56, 64).forEach { width ->
                            listOf(true, false).forEach { show ->
                                RisoTextField(
                                    state = rememberTextFieldState("7"),
                                    modifier = Modifier.width(width.dp).testTag("rtl $width $show"),
                                    isError = true,
                                    showErrorGlyph = show,
                                    showFallbackError = false,
                                )
                            }
                        }
                    }
                }
                RisoTheme(borders = RisoBorders(standard = 6.dp, strong = 10.dp)) {
                    listOf(60, 64).forEach { width ->
                        listOf(true, false).forEach { show ->
                            RisoTextField(
                                state = rememberTextFieldState("7"),
                                modifier = Modifier.width(width.dp).testTag("thick $width $show"),
                                isError = true,
                                showErrorGlyph = show,
                                showFallbackError = false,
                            )
                        }
                    }
                }
                RisoTheme(
                    spacing = RisoSpacing(small = Dp.Unspecified),
                    layout = RisoLayoutTokens(glyphSize = Dp.Unspecified),
                ) {
                    RisoTextField(
                        state = rememberTextFieldState("7"),
                        modifier = Modifier.width(64.dp).testTag("unspecified"),
                        isError = true,
                        showFallbackError = false,
                    )
                }
            }
        }

        fun glyphVisible(prefix: String): Boolean =
            textLayout("$prefix true").size.width != textLayout("$prefix false").size.width

        assertFalse("59dp hides the glyph", glyphVisible("exact 59"))
        assertTrue("60dp shows the glyph", glyphVisible("exact 60"))
        assertFalse("32sp body hides the glyph at 64dp", glyphVisible("largeBody 64"))
        assertTrue("32sp body shows the glyph at 72dp", glyphVisible("largeBody 72"))
        assertFalse("RTL 56dp hides the glyph", glyphVisible("rtl 56"))
        assertTrue("RTL 64dp shows the glyph", glyphVisible("rtl 64"))
        // With 10dp strong borders, sides floor at 10dp (20dp total), so 60dp leaves 40dp < 44dp (hidden) and 64dp
        // leaves 44dp (shown, with 12dp for text inside the 10dp outline).
        assertFalse("10dp outline hides the glyph at 60dp", glyphVisible("thick 60"))
        assertTrue("10dp outline shows the glyph at 64dp", glyphVisible("thick 64"))
        assertEquals(
            "10dp outline at 64dp keeps 12dp editor width",
            12f,
            with(composeRule.density) { textLayout("thick 64 true").size.width.toDp().value },
            0.5f,
        )
        // The field that hides its glyph gives up the 32dp a side its ring wants, or it would have no room for text.
        assertEquals(
            "10dp outline at 60dp keeps 24dp editor width",
            24f,
            with(composeRule.density) { textLayout("thick 60 true").size.width.toDp().value },
            0.5f,
        )
        assertTrue("unspecified tokens render safely", textLayout("unspecified").size.width > 0)
    }

    // A row sized by intrinsics asks a narrow field for its height at the width the text really gets.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun narrowErrorFieldsKeepEveryLineAtTheirIntrinsicHeight() {
        val widths = (48..136 step 4).toList()
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                largeCorners.forEach { (name, shape) ->
                    RisoTheme(shapes = RisoShapes(control = shape)) {
                        widths.forEach { width ->
                            Row(modifier = Modifier.width(width.dp).height(IntrinsicSize.Min)) {
                                RisoTextField(
                                    state = rememberTextFieldState("12 34"),
                                    modifier = Modifier.weight(1f).testTag("$name $width field"),
                                    isError = true,
                                    showFallbackError = false,
                                )
                                Box(modifier = Modifier.fillMaxHeight().testTag("$name $width rule"))
                            }
                        }
                    }
                }
            }
        }

        val paddingPx = with(composeRule.density) { RisoThemeDefaults.spacing.small.roundToPx() } * 2
        largeCorners.keys.forEach { name ->
            val lineCounts = widths.map { width ->
                val layout = textLayout("$name $width field")
                val height = composeRule.onNodeWithTag("$name $width field").fetchSemanticsNode().size.height
                val ruleHeight = composeRule.onNodeWithTag("$name $width rule").fetchSemanticsNode().size.height
                assertTrue("$name $width text ${layout.size} in $height", layout.size.height + paddingPx <= height)
                assertEquals("$name $width row height matches field", height, ruleHeight)
                layout.lineCount
            }
            assertTrue("$name widths cross a line break: $lineCounts", lineCounts.toSet().size > 1)
        }
    }

    // Lines of text make a pill taller and its corners larger, and the text's own corners still clear the ring.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w480dp-h800dp-xhdpi")
    fun multilinePillFieldClearsItsRing() {
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme(shapes = RisoShapes(control = RoundedCornerShape(100.dp))) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    listOf(3, 6, 12).forEach { lines ->
                        RisoTextField(
                            state = rememberTextFieldState(List(lines) { line -> "Line $line" }.joinToString("\n")),
                            modifier = Modifier.width(400.dp).testTag("$lines lines"),
                        )
                    }
                }
            }
        }

        val radiusPx = with(composeRule.density) { 100.dp.toPx() }
        val ringPx = with(composeRule.density) {
            val borders = RisoThemeDefaults.borders
            (borders.outlineRingInset(borders.strong) + borders.ringDepth()).toPx()
        }
        val shortestTopPx = RisoThemeDefaults.borders.ringClearancePx(
            shape = RoundedCornerShape(100.dp),
            outlineWidth = RisoThemeDefaults.borders.strong,
            density = composeRule.density,
            maxBoundPx = with(composeRule.density) { RisoThemeDefaults.layout.minimumTouchTarget.toPx() },
        )
        listOf(3, 6, 12).forEach { lines ->
            val field = composeRule.onNodeWithTag("$lines lines")
            val layouts = mutableListOf<TextLayoutResult>()
            field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                assertTrue(getLayout(layouts))
            }
            val text = layouts.single().size
            val box = field.fetchSemanticsNode().size
            assertFalse("$lines lines overflow", layouts.single().didOverflowHeight)
            val xPad = (box.width - text.width) / 2f
            val yPad = (box.height - text.height) / 2f
            assertTrue("$lines lines straight edges reach the ring", xPad >= ringPx && yPad >= ringPx)
            assertTrue("$lines lines did not raise vertical padding above shortest ($yPad <= $shortestTopPx)", yPad > shortestTopPx)
            // The text is centered in the box, and the ring's inner edge is an arc around the outline's own center.
            val corner = minOf(a = radiusPx, b = box.height / 2f)
            val fromArcCenter = hypot((corner - xPad).coerceAtLeast(0f), (corner - yPad).coerceAtLeast(0f))
            assertTrue("$lines lines reach the ring: $text in $box", fromArcCenter <= corner - ringPx)
        }

        // Verify actual rendered placement on a focused multiline pill field: inner text corners stay surface-white.
        val focusedField = composeRule.onNodeWithTag("6 lines")
        val layouts = mutableListOf<TextLayoutResult>()
        focusedField.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            assertTrue(getLayout(layouts))
        }
        val box = focusedField.fetchSemanticsNode().size
        val text = layouts.single().size
        val xPad = (box.width - text.width) / 2
        val yPad = (box.height - text.height) / 2
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        focusedField.requestFocus().assertIsFocused()
        val focused = focusedField.captureToImage().toPixelMap()
        assertEquals(Color.White, focused[box.width - 1 - xPad, yPad])
        assertEquals(Color.White, focused[box.width - 1 - xPad, box.height - 1 - yPad])
    }

    private data class OneLineCase(
        val name: String,
        val body: TextStyle = RisoThemeDefaults.typography.body,
        val borders: RisoBorders = RisoThemeDefaults.borders,
        val fontScale: Float = 1f,
        val text: String = "Page",
    )

    private data class GlyphClearanceCase(
        val name: String,
        val body: TextStyle = RisoThemeDefaults.typography.body,
        val borders: RisoBorders = RisoThemeDefaults.borders,
        val glyphSize: Dp = RisoThemeDefaults.layout.glyphSize,
    )

    private data class CappedGlyphCase(
        val name: String,
        val shape: CornerBasedShape,
        val base: Modifier,
        val tall: Dp,
        val editorAndPadding: Dp,
    )

    // The heights of two lines and of each further one beside a glyph, and the height of the lines a start cut clears.
    private data class StartLinesCase(
        val name: String,
        val glyph: Dp,
        val twoLines: Dp,
        val added: Dp,
        val cleared: Dp,
        val maxLines: Int = Int.MAX_VALUE,
    )

    // A font that shows the fallback until typeface completes, as a downloadable font does.
    private class LateFont(private val typeface: CompletableDeferred<Typeface>) :
        AndroidFont(
            loadingStrategy = FontLoadingStrategy.Async,
            typefaceLoader = Loader,
            variationSettings = FontVariation.Settings(),
        ) {
        override val weight: FontWeight = FontWeight.Normal
        override val style: FontStyle = FontStyle.Normal

        private object Loader : TypefaceLoader {
            override fun loadBlocking(context: Context, font: AndroidFont): Typeface? = null

            override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface =
                (font as LateFont).typeface.await()
        }
    }

    private class CustomPercentageCornerShape(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
        constructor(percent: Int) : this(CornerSize(percent), CornerSize(percent), CornerSize(percent), CornerSize(percent))

        override fun createOutline(
            size: Size,
            topStart: Float,
            topEnd: Float,
            bottomEnd: Float,
            bottomStart: Float,
            layoutDirection: LayoutDirection,
        ): Outline {
            val path = Path().apply {
                moveTo(x = topStart, y = 0f)
                lineTo(x = size.width - topEnd, y = 0f)
                lineTo(x = size.width, y = topEnd)
                lineTo(x = size.width, y = size.height - bottomEnd)
                lineTo(x = size.width - bottomEnd, y = size.height)
                lineTo(x = bottomStart, y = size.height)
                lineTo(x = 0f, y = size.height - bottomStart)
                lineTo(x = 0f, y = topStart)
                close()
            }
            return Outline.Generic(path)
        }

        override fun copy(
            topStart: CornerSize,
            topEnd: CornerSize,
            bottomEnd: CornerSize,
            bottomStart: CornerSize,
        ): CornerBasedShape = CustomPercentageCornerShape(topStart, topEnd, bottomEnd, bottomStart)
    }

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            assertTrue(getLayout(layouts))
        }
        return layouts.single()
    }

    private fun checkLargeCornerClearance(shape: CornerBasedShape) {
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme(shapes = RisoShapes(control = shape)) {
                RisoTextField(
                    state = rememberTextFieldState("First line\nSecond line\nThird line"),
                    modifier = Modifier.width(200.dp).testTag("field"),
                    isError = true,
                    showFallbackError = false,
                )
            }
        }

        val field = composeRule.onNodeWithTag("field")
        val clearancePx = RisoThemeDefaults.borders.ringClearancePx(
            shape = shape,
            outlineWidth = RisoThemeDefaults.borders.strong,
            density = composeRule.density,
            maxBoundPx = with(composeRule.density) { 200.dp.toPx() },
        )
        val smallPx = with(composeRule.density) { RisoThemeDefaults.spacing.small.roundToPx() }
        assertTrue("expected corner clearance ($clearancePx) > spacing.small ($smallPx)", clearancePx > smallPx)

        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            assertTrue(getLayout(layouts))
        }
        val glyphSpacePx = with(composeRule.density) {
            (RisoThemeDefaults.layout.glyphSize + RisoThemeDefaults.spacing.small).roundToPx()
        }
        val fieldWidth = field.fetchSemanticsNode().size.width
        assertEquals("text width inside cleared input box", fieldWidth - clearancePx * 2 - glyphSpacePx, layouts.single().size.width)

        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        field.requestFocus().assertIsFocused()
        val focused = field.captureToImage().toPixelMap()
        // Focus ring black band (3dp..5dp) and white halo (5dp..6dp) draw cleanly at mid-edges, while interior
        // corners stay surface-white.
        val blackDepth = with(composeRule.density) { 4.dp.roundToPx() }
        val whiteDepth = with(composeRule.density) { 5.dp.roundToPx() }
        assertTrue(contrastRatio(focused[focused.width / 2, blackDepth], Color.Black) < 1.2f)
        assertTrue(contrastRatio(focused[focused.width / 2, whiteDepth], Color.White) < 1.2f)
        assertEquals(Color.White, focused[focused.width - 1 - clearancePx, clearancePx])
        assertEquals(Color.White, focused[clearancePx, focused.height - 1 - clearancePx])
        assertEquals(Color.White, focused[focused.width - 1 - clearancePx, focused.height - 1 - clearancePx])
    }
}
