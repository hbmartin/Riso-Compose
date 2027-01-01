package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * A leading decorative icon and text, inheriting the style and color of the surrounding [RisoButton].
 *
 * @param label The visible and spoken name of the action.
 * @param modifier Applied to the row.
 * @param icon A [RisoGlyph] or an app-drawn icon.
 */
@Composable
public fun RisoIconLabel(label: String, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        Box(modifier = Modifier.clearAndSetSemantics {}) { icon() }
        Text(text = label, color = LocalContentColor.current)
    }
}
