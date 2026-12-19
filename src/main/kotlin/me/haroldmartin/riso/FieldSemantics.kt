package me.haroldmartin.riso

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.clearTextSubstitution
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.isShowingTextSubstitution
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setTextSubstitution
import androidx.compose.ui.semantics.showTextSubstitution
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.textSubstitution
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult

// The label's semantics, on the node that holds the whole field. TalkBack reads a content description before text and
// then skips the node's children, so while the label's translation shows, the description carries the supporting text
// as it shows too. An error's supporting text is already announced as the field's error, so it's left out.
internal fun Modifier.labelSemantics(label: TextTranslation?, supporting: TextTranslation?, isError: Boolean): Modifier {
    if (label == null) return this
    val description = listOfNotNull(label.shown, supporting?.takeUnless { isError }?.shown)
    return semantics(properties = label.translatableSemantics(description = description.joinToString(", ")))
}

@Composable
internal fun SupportingText(translation: TextTranslation, color: Color, isError: Boolean) {
    // Read only when accessibility asks for it, so a new layout doesn't recompose the text.
    val layout = remember { mutableStateOf<TextLayoutResult?>(null) }
    // An error's supporting text is already announced as the field's error, so don't read it twice. Otherwise the
    // text takes its translation itself, and keeps Text's layout action, which accessibility services use to find each
    // character on screen and to move through the text line by line. While the translation shows, the layout, what's
    // drawn and what's read are all the translation, so they still match.
    val semantics = if (isError) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier.clearAndSetSemantics {
            translation.translatableSemantics(description = translation.shown)()
            getTextLayoutResult { results -> layout.value?.let(results::add) ?: false }
        }
    }
    Text(
        text = translation.shown,
        color = color,
        style = RisoTheme.typography.supporting,
        onTextLayout = { result -> layout.value = result },
        modifier = semantics.padding(top = RisoTheme.spacing.extraSmall),
    )
}

// A text and Android's view translation of it: the translated text, once it arrives, and whether it's shown.
internal class TextTranslation(val source: String) {
    var substitution by mutableStateOf<String?>(null)
    var isShowing by mutableStateOf(false)

    // The translation while it's shown, else the source text.
    val shown: String
        get() = substitution?.takeIf { isShowing } ?: source
}

// The semantics of a text that takes Android's view translation itself, so what's drawn and what TalkBack reads both
// follow it. A Compose Text that took the translation would draw it but keep announcing the original. The text stays
// the source: it's what Android's view translation and content capture read. TalkBack reads a content description
// before text, so while the translation shows, the given description carries it instead. Read while composing, so
// showing or clearing the translation recomposes and refreshes these semantics.
private fun TextTranslation.translatableSemantics(description: String): SemanticsPropertyReceiver.() -> Unit {
    val translation = this
    val translated = substitution
    val isShowingTranslation = translated != null && isShowing
    return {
        text = AnnotatedString(translation.source)
        if (isShowingTranslation) contentDescription = description
        if (translated != null) textSubstitution = AnnotatedString(translated)
        isShowingTextSubstitution = isShowingTranslation
        setTextSubstitution { substitution ->
            translation.substitution = substitution.text
            true
        }
        showTextSubstitution { show ->
            translation.isShowing = show
            translation.substitution != null
        }
        clearTextSubstitution {
            translation.substitution = null
            translation.isShowing = false
            true
        }
    }
}
