package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

// What a screen or pane shows in place of its content, centered in the space the content would have taken.
@Composable
@Suppress("LongParameterList")
internal fun StateMessage(
    message: String,
    supporting: String?,
    modifier: Modifier = Modifier,
    messageModifier: Modifier = Modifier,
    glyph: RisoGlyphKind? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(RisoTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(
            space = RisoTheme.spacing.small,
            alignment = Alignment.CenterVertically,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (glyph != null) RisoGlyph(glyph = glyph)
        Text(
            text = message,
            modifier = messageModifier,
            textAlign = TextAlign.Center,
            style = RisoTheme.typography.subheading,
        )
        if (supporting != null) {
            Text(text = supporting, textAlign = TextAlign.Center, style = RisoTheme.typography.body)
        }
        action?.invoke()
    }
}
