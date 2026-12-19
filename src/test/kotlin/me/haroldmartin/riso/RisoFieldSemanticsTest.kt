package me.haroldmartin.riso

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// A scrolling form with room above and below a text field, for clipping the field at either edge.
private val FORM_HEIGHT = 160.dp
private val SPACE_ABOVE_FIELD = 200.dp

// Taller than a field with a label, an input box and its supporting text.
private val TALL_FIELD = 160.dp
private const val SUPPORTING_TEXT = "Count every printed page"
private const val SUPPORTING_TRANSLATION = "Comptez chaque page imprimée"
private const val LONG_SUPPORTING_TEXT = "Count every printed page, the covers included"

@RunWith(AndroidJUnit4::class)
class RisoFieldSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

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

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun translatedHelperBecomingAnErrorDrawsTheAnnouncedText() {
        val isError = mutableStateOf(true)
        val view = showFieldWithHelper(isError)
        val field = composeRule.onNodeWithTag("field")
        val sourceError = field.captureToImage()

        composeRule.runOnIdle { isError.value = false }
        // Compare just the helper at the bottom of the field, independent of the editor's blinking cursor.
        val height = composeRule.onNodeWithText(SUPPORTING_TEXT, useUnmergedTree = true)
            .fetchSemanticsNode().size.height
        val expected = sourceError.toPixelMap(startY = sourceError.height - height, height = height)
        showHelperTranslation(view)
        composeRule.runOnIdle { isError.value = true }

        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, SUPPORTING_TEXT))
        val afterTranslation = field.captureToImage()
        assertEquals("error height", sourceError.height, afterTranslation.height)
        val actual = afterTranslation.toPixelMap(startY = afterTranslation.height - height, height = height)
        assertTrue("the error still draws the translation", expected.buffer.contentEquals(actual.buffer))
    }

    @Test
    fun clearingTranslationDuringAnErrorDoesNotReviveTheOldHelperTranslation() {
        val isError = mutableStateOf(false)
        val view = showFieldWithHelper(isError)
        showHelperTranslation(view)
        val (oldId, request) = translationRequest(view, SUPPORTING_TEXT)

        composeRule.runOnIdle { isError.value = true }
        composeRule.runOnIdle { translationCallback(view).onClearTranslation(view) }
        composeRule.runOnIdle { isError.value = false }

        val helper = composeRule.onNodeWithText(SUPPORTING_TEXT, useUnmergedTree = true)
        helper.assert(SemanticsMatcher.expectValue(SemanticsProperties.IsShowingTextSubstitution, false))
        // An in-flight response for the old helper must also be ignored, even with the same source text.
        translate(view, oldId, request, SUPPORTING_TRANSLATION)
        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }
        assertNull(helper.fetchSemanticsNode().config.getOrNull(SemanticsProperties.TextSubstitution))
        showHelperTranslation(view)
    }

    private fun showFieldWithHelper(isError: State<Boolean>): View {
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            RisoTheme {
                RisoTextField(
                    state = rememberTextFieldState(),
                    label = "Page count",
                    supportingText = SUPPORTING_TEXT,
                    isError = isError.value,
                    modifier = Modifier.testTag("field"),
                )
            }
        }
        return view
    }

    private fun showHelperTranslation(view: View) {
        val (id, request) = translationRequest(view, SUPPORTING_TEXT)
        translate(view, id, request, SUPPORTING_TRANSLATION)
        composeRule.runOnIdle { translationCallback(view).onShowTranslation(view) }
        composeRule.onNodeWithText(SUPPORTING_TEXT, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.IsShowingTextSubstitution, true))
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
}
