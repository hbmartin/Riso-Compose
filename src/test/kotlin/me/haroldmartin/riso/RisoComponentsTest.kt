package me.haroldmartin.riso

import android.content.Context
import android.graphics.RectF
import android.os.Bundle
import android.util.LongSparseArray
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.view.translation.TranslationResponseValue
import android.view.translation.TranslationSpec
import android.view.translation.ViewTranslationCallback
import android.view.translation.ViewTranslationRequest
import android.view.translation.ViewTranslationResponse
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.ceil
import kotlin.math.roundToInt

// A scrolling form with room above and below a text field, for clipping the field at either edge.
private val FORM_HEIGHT = 160.dp
private val SPACE_ABOVE_FIELD = 200.dp

// Taller than a field with a label, an input box and its supporting text.
private val TALL_FIELD = 160.dp
private const val SUPPORTING_TEXT = "Count every printed page"
private const val SUPPORTING_TRANSLATION = "Comptez chaque page imprimée"
private const val LONG_SUPPORTING_TEXT = "Count every printed page, the covers included"
private const val LONG_LINE_LENGTH = 1_200

// Lines of supporting text at 20sp, 80px each at xxxhdpi: taller than Constraints can hold beside a narrow width.
private const val LONG_SUPPORTING_LINES = 3_500

// The tallest height Constraints can hold beside a width of at most 8,190px. Constraints stores each size plus one and
// keeps zero for Infinity, so 13 bits hold widths up to 8,190px and the other 18 hold heights up to 262,142px.
private const val TALLEST_BESIDE_A_NARROW_WIDTH = 262_142

// A caller's label that can't report its size in advance.
private object NoIntrinsicSize : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val placeables = measurables.map { measurable -> measurable.measure(constraints) }
        return layout(
            width = placeables.maxOfOrNull { placeable -> placeable.width } ?: 0,
            height = placeables.maxOfOrNull { placeable -> placeable.height } ?: 0,
        ) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        throw IllegalArgumentException("no intrinsic size")

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        throw IllegalArgumentException("no intrinsic size")

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        throw IllegalArgumentException("no intrinsic size")

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        throw IllegalArgumentException("no intrinsic size")
}

@RunWith(AndroidJUnit4::class)
class RisoComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun buttonHasMinimumTargetAndDisabledState() {
        composeRule.setContent {
            RisoTheme {
                RisoButton(onClick = {}, enabled = false) { Text("Disabled") }
            }
        }

        composeRule.onNodeWithText("Disabled")
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun switchRowChangesImmediately() {
        composeRule.setContent {
            val checked = remember { mutableStateOf(false) }
            RisoTheme {
                RisoSwitchRow(checked = checked.value, onCheckedChange = { checked.value = it }) {
                    Text("Calendar")
                }
            }
        }

        composeRule.onNodeWithText("Calendar").performClick().assertIsOn()
    }

    @Test
    fun stepperHonorsBounds() {
        val value = mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                RisoStepper(value = value.intValue, onValueChange = { value.intValue = it }, valueRange = 0..1)
            }
        }

        composeRule.onNodeWithContentDescription("Decrease").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Increase").performClick()
        composeRule.runOnIdle { assertEquals(1, value.intValue) }
        composeRule.onNodeWithContentDescription("Increase").assertIsNotEnabled()
    }

    @Test
    fun colorChooserExposesNamedSelectedChoices() {
        composeRule.setContent {
            val selection = remember { mutableStateOf<RisoColorChoice>(RisoColorChoice.Random) }
            RisoTheme {
                RisoColorChooser(
                    selection = selection.value,
                    onSelectionChange = { selection.value = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Random").assertIsSelected()
        composeRule.onNodeWithContentDescription("Red").performClick().assertIsSelected()
    }

    @Test
    fun forcedPaneModesRenderExpectedSlots() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = RisoLayoutMode.TwoPane,
                        primaryPane = { Text("Primary") },
                        secondaryPane = { Text("Secondary") },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Primary").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary").assertIsDisplayed()
    }

    @Test
    fun adaptivePaneRetainsStateWhenPaneLambdasChange() {
        val primaryVersion = mutableIntStateOf(0)
        val secondaryVersion = mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                val currentPrimaryVersion = primaryVersion.intValue
                val currentSecondaryVersion = secondaryVersion.intValue
                RisoAdaptivePaneLayout(
                    layoutMode = RisoLayoutMode.TwoPane,
                    primaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) {
                            Text("Primary ${clicks.intValue} v$currentPrimaryVersion")
                        }
                    },
                    secondaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) {
                            Text("Secondary ${clicks.intValue} v$currentSecondaryVersion")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Primary 0 v0").performClick()
        composeRule.onNodeWithText("Secondary 0 v0").performClick()
        composeRule.runOnIdle {
            primaryVersion.intValue++
            secondaryVersion.intValue++
        }

        composeRule.onNodeWithText("Primary 1 v1").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary 1 v1").assertIsDisplayed()
    }

    @Test
    fun pickerDialogKeepsActionsOnScreen() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = { Box(modifier = Modifier.heightIn(max = 360.dp)) },
                    confirmButton = { RisoButton(onClick = {}) { Text("Done") } },
                    dismissButton = { RisoButton(onClick = {}) { Text("Cancel") } },
                )
            }
        }

        composeRule.onNodeWithText("Done").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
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

    @Test
    fun textFieldExposesItsLabelOnce() {
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                Column {
                    RisoTextField(
                        state = TextFieldState(),
                        label = "Page count",
                        modifier = Modifier.testTag("empty"),
                    )
                    RisoTextField(
                        state = TextFieldState("5"),
                        label = "Page count",
                        modifier = Modifier.testTag("filled"),
                    )
                }
            }
        }

        listOf("empty" to "", "filled" to "5").forEach { (tag, text) ->
            val fieldInfo = accessibilityNodeInfo(view, tag)
            assertTrue("$tag field isn't editable", fieldInfo.isEditable)
            assertEquals("$tag field's text", text, fieldInfo.text?.toString().orEmpty())
            assertEquals("$tag field's label", 1, spokenLabelCount(view = view, tag = tag, label = "Page count"))
        }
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

    // The label scrolls out above the viewport, leaving the 48dp input box at its top.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldKeepsItsLabelWhenOnlyItsBoxIsVisible() {
        assertLabelSpokenOnceWhenScrolled { fieldHeight ->
            SPACE_ABOVE_FIELD.roundToPx() + fieldHeight - 48.dp.roundToPx()
        }
    }

    // Only the top 10dp of the label shows, at the bottom of the viewport, with the input box below it.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldKeepsItsLabelWhenOnlyItsLabelIsVisible() {
        assertLabelSpokenOnceWhenScrolled { _ ->
            SPACE_ABOVE_FIELD.roundToPx() - (FORM_HEIGHT - 10.dp).roundToPx()
        }
    }

    // Only the bottom 8dp of a narrow field's supporting text shows, at the top of the viewport. The text wraps, so it
    // spans the field's whole width.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldKeepsItsLabelWhenOnlyItsSupportingTextIsVisible() {
        assertLabelSpokenOnceWhenScrolled(
            supportingText = "Count every printed page, including the blank ones",
            fieldWidth = 160.dp,
        ) { fieldHeight ->
            SPACE_ABOVE_FIELD.roundToPx() + fieldHeight - 8.dp.roundToPx()
        }
    }

    // A field taller than its content, exactly or at least: only its bottom 8dp shows, below its content, while the
    // editable field is still on screen.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldKeepsItsLabelWhenOnlyTheBottomOfAFixedHeightFieldIsVisible() {
        assertLabelSpokenOnceWhenScrolled(fieldHeight = Modifier.height(TALL_FIELD)) { fieldHeight ->
            SPACE_ABOVE_FIELD.roundToPx() + fieldHeight - 8.dp.roundToPx()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun textFieldKeepsItsLabelWhenOnlyTheBottomOfAMinimumHeightFieldIsVisible() {
        assertLabelSpokenOnceWhenScrolled(fieldHeight = Modifier.heightIn(min = TALL_FIELD)) { fieldHeight ->
            SPACE_ABOVE_FIELD.roundToPx() + fieldHeight - 8.dp.roundToPx()
        }
    }

    private fun assertLabelSpokenOnceWhenScrolled(
        supportingText: String? = null,
        fieldWidth: Dp = Dp.Unspecified,
        fieldHeight: Modifier = Modifier,
        scrollBy: Density.(fieldHeight: Int) -> Int,
    ) {
        lateinit var view: View
        val state = TextFieldState()
        val scroll = ScrollState(initial = 0)
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                Column(modifier = Modifier.height(FORM_HEIGHT).verticalScroll(scroll)) {
                    Spacer(modifier = Modifier.height(SPACE_ABOVE_FIELD))
                    RisoTextField(
                        state = state,
                        label = "Page count",
                        supportingText = supportingText,
                        modifier = Modifier.width(fieldWidth).then(fieldHeight).testTag("field"),
                    )
                    Spacer(modifier = Modifier.height(SPACE_ABOVE_FIELD * 2))
                }
            }
        }

        val fieldHeight = composeRule.onNodeWithTag("field").fetchSemanticsNode().size.height
        val offset = composeRule.density.scrollBy(fieldHeight)
        composeRule.runOnIdle { scroll.dispatchRawDelta(offset.toFloat()) }
        composeRule.runOnIdle { assertEquals(offset, scroll.value) }

        assertTrue("field isn't visible to accessibility", accessibilityNodeInfo(view, "field").isVisibleToUser)
        assertEquals("empty field's label", 1, spokenLabelCount(view = view, tag = "field", label = "Page count"))
        if (supportingText != null) {
            assertEquals("supporting text", 1, spokenLabelCount(view = view, tag = "field", label = supportingText))
        }
        composeRule.runOnIdle { state.setTextAndPlaceCursorAtEnd("5") }
        assertEquals("filled field's label", 1, spokenLabelCount(view = view, tag = "field", label = "Page count"))
    }

    // Android's view translation asks the view for every text, hands the translations back, then shows or clears them.
    // The label has to take its translation, and TalkBack has to announce the label in the language that's shown,
    // still followed by the supporting text.
    @Test
    fun textFieldLabelTakesAViewTranslation() {
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = TextFieldState(),
                    label = "Page count",
                    supportingText = SUPPORTING_TEXT,
                    modifier = Modifier.testTag("field"),
                )
            }
        }

        val (labelId, labelRequest) = translationRequest(view = view, text = "Page count")
        translate(view = view, id = labelId, request = labelRequest, translation = "Nombre de pages")
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSubstitution, AnnotatedString("Nombre de pages")),
            useUnmergedTree = true,
        ).assertExists()

        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }
        assertEquals("translated label", 1, spokenLabelCount(view = view, tag = "field", label = "Nombre de pages"))
        assertEquals("original label", 0, spokenLabelCount(view = view, tag = "field", label = "Page count"))
        assertEquals("supporting text", 1, spokenLabelCount(view = view, tag = "field", label = SUPPORTING_TEXT))
        // Asked again while the translation shows, the label still offers the original for translation.
        assertEquals("text to translate", "Page count", translationRequests(view)[labelId]?.sourceText())

        composeRule.runOnIdle { translationCallback(view).onClearTranslation(view) }
        assertEquals("original label after clearing", 1, spokenLabelCount(view, tag = "field", label = "Page count"))
        assertEquals("translation after clearing", 0, spokenLabelCount(view, tag = "field", label = "Nombre de pages"))
        val supportingCount = spokenLabelCount(view, tag = "field", label = SUPPORTING_TEXT)
        assertEquals("supporting text after clearing", 1, supportingCount)
    }

    // A translation of the old label can arrive after the label has changed. It must not become the new label's.
    @Test
    fun lateTranslationDoesNotReplaceANewLabel() {
        lateinit var view: View
        val label = mutableStateOf("Page count")
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = rememberTextFieldState(initialText = "5"),
                    label = label.value,
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        val (oldLabelId, oldLabelRequest) = translationRequest(view = view, text = "Page count")
        composeRule.onNodeWithTag("field").requestFocus().assertIsFocused()

        composeRule.runOnIdle { label.value = "Chapter count" }
        translate(view = view, id = oldLabelId, request = oldLabelRequest, translation = "Nombre de pages")
        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }

        assertEquals("new label", 1, spokenLabelCount(view = view, tag = "field", label = "Chapter count"))
        assertEquals("old label's translation", 0, spokenLabelCount(view, tag = "field", label = "Nombre de pages"))
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSubstitution, AnnotatedString("Nombre de pages")),
            useUnmergedTree = true,
        ).assertDoesNotExist()
        // The input box moved into the rebuilt field, so it still takes typing.
        composeRule.onNodeWithTag("field").assertIsFocused().performTextInput("1")
        composeRule.onNodeWithTag("field")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("51")))
    }

    // The supporting text keeps Text's layout, so while the field is focused, accessibility services can find each of
    // its characters on screen and move through it line by line.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun supportingTextKeepsTextNavigation() {
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = TextFieldState(),
                    label = "Page count",
                    supportingText = LONG_SUPPORTING_TEXT,
                    modifier = Modifier.width(200.dp).testTag("field"),
                )
            }
        }
        composeRule.onNodeWithTag("field").requestFocus().assertIsFocused()

        val supporting = composeRule.onNodeWithText(LONG_SUPPORTING_TEXT, useUnmergedTree = true)
        val id = supporting.fetchSemanticsNode().id
        composeRule.runOnIdle {
            val provider = checkNotNull(view.accessibilityNodeProvider)
            val info = checkNotNull(provider.createAccessibilityNodeInfo(id))
            assertTrue(
                "no character locations",
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY in info.availableExtraData,
            )
            assertTrue(
                "no line traversal",
                info.movementGranularities and AccessibilityNodeInfo.MOVEMENT_GRANULARITY_LINE != 0,
            )
            val arguments = Bundle().apply {
                putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0)
                putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, LONG_SUPPORTING_TEXT.length)
            }
            provider.addExtraDataToAccessibilityNodeInfo(
                id,
                info,
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,
                arguments,
            )
            val boxes = info.extras.getParcelableArray(
                AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY,
                RectF::class.java,
            )
            assertEquals("character locations", LONG_SUPPORTING_TEXT.length, boxes?.size)
            assertTrue("first character has no location", boxes?.first() != null)
            assertTrue("last character has no location", boxes?.last() != null)
        }
        // More than one line, so moving line by line means something.
        val layouts = mutableListOf<TextLayoutResult>()
        supporting.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            assertTrue("supporting text has no layout", getLayout(layouts))
        }
        assertTrue("supporting text fits on one line", layouts.single().lineCount > 1)
    }

    // With both translations shown, TalkBack reads the label and the supporting text in the language that's shown.
    @Test
    fun translatedLabelAndSupportingTextAreBothReadTranslated() {
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = TextFieldState(),
                    label = "Page count",
                    supportingText = SUPPORTING_TEXT,
                    modifier = Modifier.testTag("field"),
                )
            }
        }

        val (labelId, labelRequest) = translationRequest(view = view, text = "Page count")
        val (supportingId, supportingRequest) = translationRequest(view = view, text = SUPPORTING_TEXT)
        translate(view = view, id = labelId, request = labelRequest, translation = "Nombre de pages")
        translate(view = view, id = supportingId, request = supportingRequest, translation = SUPPORTING_TRANSLATION)
        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }

        assertEquals("translated label", 1, spokenLabelCount(view = view, tag = "field", label = "Nombre de pages"))
        assertEquals("translated supporting text", 1, spokenLabelCount(view, "field", label = SUPPORTING_TRANSLATION))
        assertEquals("original supporting text", 0, spokenLabelCount(view, tag = "field", label = SUPPORTING_TEXT))
    }

    // A translation of the old supporting text can arrive after both texts have changed. It must not become the new
    // supporting text's.
    @Test
    fun lateTranslationDoesNotReplaceANewSupportingText() {
        lateinit var view: View
        val label = mutableStateOf("Page count")
        val supportingText = mutableStateOf(SUPPORTING_TEXT)
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = rememberTextFieldState(),
                    label = label.value,
                    supportingText = supportingText.value,
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        val (oldId, oldRequest) = translationRequest(view = view, text = SUPPORTING_TEXT)

        composeRule.runOnIdle {
            label.value = "Chapter count"
            supportingText.value = "Count every chapter"
        }
        translate(view = view, id = oldId, request = oldRequest, translation = SUPPORTING_TRANSLATION)
        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }

        assertEquals("new supporting text", 1, spokenLabelCount(view, tag = "field", label = "Count every chapter"))
        assertEquals("old translation", 0, spokenLabelCount(view, tag = "field", label = SUPPORTING_TRANSLATION))
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSubstitution, AnnotatedString(SUPPORTING_TRANSLATION)),
            useUnmergedTree = true,
        ).assertDoesNotExist()
    }

    // A new label rebuilds the label's node, but the supporting text keeps its node and the translation shown in it.
    @Test
    fun supportingTextKeepsItsTranslationWhenTheLabelChanges() {
        lateinit var view: View
        val label = mutableStateOf("Page count")
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = rememberTextFieldState(),
                    label = label.value,
                    supportingText = SUPPORTING_TEXT,
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        val (supportingId, supportingRequest) = translationRequest(view = view, text = SUPPORTING_TEXT)
        translate(view = view, id = supportingId, request = supportingRequest, translation = "Comptez chaque page")
        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }

        composeRule.runOnIdle { label.value = "Chapter count" }

        val supporting = composeRule.onNode(hasText(SUPPORTING_TEXT), useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("supporting text's node", supportingId, supporting.id.toLong())
        assertEquals(
            "supporting text's translation",
            AnnotatedString("Comptez chaque page"),
            supporting.config.getOrNull(SemanticsProperties.TextSubstitution),
        )
        assertEquals(
            "supporting text shows its translation",
            true,
            supporting.config.getOrNull(SemanticsProperties.IsShowingTextSubstitution),
        )
    }

    // Each node's translation request, by node id, as Android's view translation asks the view for them.
    private fun translationRequests(view: View): Map<Long, ViewTranslationRequest> = composeRule.runOnIdle {
        val requests = mutableMapOf<Long, ViewTranslationRequest>()
        composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode().selfAndDescendants().forEach { node ->
            val id = node.id.toLong()
            view.onCreateVirtualViewTranslationRequests(
                longArrayOf(id),
                intArrayOf(TranslationSpec.DATA_FORMAT_TEXT),
            ) { request ->
                requests[id] = request
            }
        }
        requests
    }

    private fun ViewTranslationRequest.sourceText(): String? = getValue(ViewTranslationRequest.ID_TEXT).text?.toString()

    private fun translationRequest(view: View, text: String): Pair<Long, ViewTranslationRequest> =
        translationRequests(view).filterValues { request -> request.sourceText() == text }.toList().single()

    // Answers a request with a translation, as Android's view translation does once it has one: the response carries
    // the request's own autofill id.
    private fun translate(view: View, id: Long, request: ViewTranslationRequest, translation: String) {
        composeRule.runOnIdle {
            val value = TranslationResponseValue.Builder(TranslationResponseValue.STATUS_SUCCESS)
                .setText(translation)
                .build()
            val responses = LongSparseArray<ViewTranslationResponse>()
            responses.put(
                id,
                ViewTranslationResponse.Builder(request.autofillId)
                    .setValue(ViewTranslationRequest.ID_TEXT, value)
                    .build(),
            )
            view.onVirtualViewTranslationResponses(responses)
        }
    }

    // The system shows and clears translations through the view's callback, whose getter isn't in the SDK.
    private fun translationCallback(view: View): ViewTranslationCallback =
        View::class.java.getMethod("getViewTranslationCallback").invoke(view) as ViewTranslationCallback

    private fun accessibilityNodeInfo(view: View, tag: String): AccessibilityNodeInfo {
        val id = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().id
        return composeRule.runOnIdle {
            checkNotNull(checkNotNull(view.accessibilityNodeProvider).createAccessibilityNodeInfo(id))
        }
    }

    // Counts a phrase the way TalkBack announces a text field: an edit box is named by its text, or by its content
    // description while it's empty, and its hint is read only while it's empty. Then each visible node inside it is
    // read by its content description, or else its text, and a node's own children are read only when it has no
    // content description.
    private fun spokenLabelCount(view: View, tag: String, label: String): Int {
        val field = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        return composeRule.runOnIdle {
            val provider = checkNotNull(view.accessibilityNodeProvider)
            val fieldInfo = checkNotNull(provider.createAccessibilityNodeInfo(field.id))
            val isEmpty = fieldInfo.text.isNullOrEmpty()
            val name = if (isEmpty) fieldInfo.contentDescription else fieldInfo.text
            val hint = if (isEmpty) fieldInfo.hintText else null
            (listOf(name, hint) + spokenInside(provider = provider, node = field)).sumOf { announced ->
                announced?.toString().orEmpty().windowed(size = label.length).count { phrase -> phrase == label }
            }
        }
    }

    private fun spokenInside(provider: AccessibilityNodeProvider, node: SemanticsNode): List<CharSequence?> =
        node.children.flatMap { child ->
            val info = provider.createAccessibilityNodeInfo(child.id)
            when {
                info == null || !info.isVisibleToUser -> emptyList()
                info.contentDescription.isNullOrEmpty() -> listOf(info.text) + spokenInside(provider, child)
                else -> listOf(info.contentDescription)
            }
        }

    private fun SemanticsNode.selfAndDescendants(): List<SemanticsNode> =
        listOf(this) + children.flatMap { child -> child.selfAndDescendants() }

    // A row's label is the caller's, so a row in a tight size never asks it its size in advance.
    @Test
    fun tightRowLeavesItsLabelsSizeAlone() {
        composeRule.setContent {
            RisoTheme {
                RisoCheckboxRow(
                    checked = false,
                    onCheckedChange = {},
                    modifier = Modifier.size(width = 180.dp, height = 48.dp),
                ) {
                    Layout(
                        content = { Text("Notify me") },
                        measurePolicy = NoIntrinsicSize,
                    )
                }
            }
        }

        // The row merges its label into its own node, so the label is found in the unmerged tree.
        composeRule.onNodeWithText("Notify me", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Notify me").assertIsDisplayed().assertIsOff()
    }

    // A row in a tight size gives its label the room it needs first, so two lines of body text fit a 48dp row.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tightRowsFitTwoLinesOfLabel() {
        val tight = Modifier.size(width = 180.dp, height = 48.dp)
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoCheckboxRow(checked = false, onCheckedChange = {}, modifier = tight) {
                        TwoLineLabel("checkbox")
                    }
                    RisoSwitchRow(checked = false, onCheckedChange = {}, modifier = tight) { TwoLineLabel("switch") }
                    RisoRadioRow(selected = false, onClick = {}, modifier = tight) { TwoLineLabel("radio") }
                }
            }
        }

        listOf("checkbox", "switch", "radio").forEach { row ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithTag(row, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    assertTrue("$row label has no layout", getLayout(layouts))
                }
            assertEquals("$row label's lines", 2, layouts.single().lineCount)
            assertFalse("$row label overflows its height", layouts.single().didOverflowHeight)
        }
    }

    @Composable
    private fun TwoLineLabel(tag: String) {
        Text("Email me\nweekly", modifier = Modifier.testTag(tag))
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

    // A row's label can be a view that can't report its size: Compose asks a view by measuring it with an unspecified
    // width, which this one refuses. The row then keeps the ring's whole room and measures the view as usual.
    @Test
    fun tightRowMeasuresAViewThatCantReportItsSize() {
        val widthModes = mutableListOf<Int>()
        lateinit var view: View
        composeRule.setContent {
            RisoTheme {
                RisoCheckboxRow(
                    checked = false,
                    onCheckedChange = {},
                    modifier = Modifier.size(width = 180.dp, height = 48.dp),
                ) {
                    AndroidView(factory = { context -> boundedWidthView(context, widthModes).also { view = it } })
                }
            }
        }

        composeRule.runOnIdle {
            assertTrue("the row never asked the view its size", View.MeasureSpec.UNSPECIFIED in widthModes)
            assertNotEquals("the view's last width mode", View.MeasureSpec.UNSPECIFIED, widthModes.last())
            assertTrue("the view is ${view.width}px wide", view.width > 0)
        }
    }

    // A view that needs a bounded width, as some custom views do, and records each width mode it's measured with.
    private fun boundedWidthView(context: Context, widthModes: MutableList<Int>): View = object : View(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val mode = MeasureSpec.getMode(widthMeasureSpec)
            widthModes += mode
            if (mode == MeasureSpec.UNSPECIFIED) throw UnsupportedOperationException("needs a bounded width")
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), getDefaultSize(0, heightMeasureSpec))
        }
    }

    @Test
    fun stepperClampsWithoutOverflowing() {
        val value = mutableIntStateOf(Int.MAX_VALUE - 1)
        composeRule.setContent {
            RisoTheme {
                RisoStepper(
                    value = value.intValue,
                    onValueChange = { value.intValue = it },
                    valueRange = 0..Int.MAX_VALUE,
                    step = 2,
                )
            }
        }

        composeRule.onNodeWithContentDescription("Increase").performClick()
        composeRule.runOnIdle { assertEquals(Int.MAX_VALUE, value.intValue) }
    }

    @Test
    fun colorChooserGroupsItsChoices() {
        composeRule.setContent {
            RisoTheme {
                RisoColorChooser(selection = null, onSelectionChange = {})
            }
        }

        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
    }

    @Test
    fun selectingRandomKeepsItsLabelAndSize() {
        composeRule.setContent {
            val selection = remember { mutableStateOf<RisoColorChoice?>(null) }
            RisoTheme {
                RisoColorChooser(
                    selection = selection.value,
                    onSelectionChange = { selection.value = it },
                    modifier = Modifier.width(300.dp),
                )
            }
        }
        val before = composeRule.onNodeWithContentDescription("Random").getBoundsInRoot()

        composeRule.onNodeWithContentDescription("Random").performClick().assertIsSelected()

        assertEquals(before, composeRule.onNodeWithContentDescription("Random").getBoundsInRoot())
        composeRule.onNodeWithText("Random", useUnmergedTree = true).assertIsDisplayed()
    }

    // Text measurement needs native graphics; legacy graphics measures every label a few pixels wide.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun randomSwatchGrowsToFitLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = 2f)) {
                RisoTheme {
                    // Inside a scrolling container the chooser takes every row's height instead of scrolling itself.
                    Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RisoColorChooser(
                            selection = RisoColorChoice.Random,
                            onSelectionChange = {},
                            modifier = Modifier.width(100.dp),
                        )
                    }
                }
            }
        }

        val swatch = composeRule.onNodeWithContentDescription("Random").fetchSemanticsNode()
        val label = composeRule.onNodeWithText("Random", useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        val getLayout = label.config[SemanticsActions.GetTextLayoutResult].action
        assertTrue("label has no layout", getLayout?.invoke(layouts) == true)
        val labelLayout = layouts.single()
        assertFalse("label clipped vertically", labelLayout.didOverflowHeight)
        val touchTarget = with(composeRule.density) { 48.dp.roundToPx() }
        assertTrue("swatch shorter than its touch target", swatch.size.height >= touchTarget)
        val swatchBounds = Rect(offset = swatch.positionInRoot, size = swatch.size.toSize())
        val labelBounds = Rect(offset = label.positionInRoot, size = label.size.toSize())
        assertTrue("$labelBounds spills out of $swatchBounds", swatchBounds.intersect(labelBounds) == labelBounds)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun boundedChooserKeepsEveryChoiceReachableWithLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = 2f)) {
                RisoTheme {
                    RisoColorChooser(
                        selection = null,
                        onSelectionChange = {},
                        modifier = Modifier.size(width = 112.dp, height = 330.dp),
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Random")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun disclosureRowExposesExpandedStateAndActions() {
        val expanded = mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoExpandableSection(
                    expanded = expanded.value,
                    onExpandedChange = { expanded.value = it },
                    title = { Text("Advanced") },
                ) {
                    Text("Details")
                }
            }
        }

        composeRule.onNodeWithText("Advanced")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
            .performSemanticsAction(SemanticsActions.Expand)

        composeRule.runOnIdle { assertTrue(expanded.value) }
        composeRule.onNodeWithText("Details").assertIsDisplayed()
        composeRule.onNodeWithText("Advanced")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Collapse)
        composeRule.runOnIdle { assertFalse(expanded.value) }
    }
}
