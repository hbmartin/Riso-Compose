package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight

// A group of choices under its label. The label stays in the semantics tree so Explore-by-Touch and View Translation
// can reach it, and is grouped with the choices for traversal.
@Composable
internal fun LabeledGroup(
    label: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    choices: @Composable () -> Unit,
) {
    val labelColor = if (enabled) LocalContentColor.current else RisoTheme.colors.disabled
    Column(
        modifier = modifier.semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = labelColor,
                style = RisoTheme.typography.label,
                fontWeight = FontWeight.Bold,
            )
        }
        choices()
    }
}
