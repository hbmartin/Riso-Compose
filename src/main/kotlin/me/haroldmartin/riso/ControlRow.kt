package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The mark is decorative. The row owns focus, the click and the merged description of its state.
@Composable
@Suppress("LongParameterList")
internal fun ControlRow(
    role: Role,
    onClick: () -> Unit,
    state: SemanticsPropertyReceiver.() -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    verticalPadding: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = role, onClick = onClick)
            .semantics(mergeDescendants = true) {
                state()
                if (!enabled) disabled()
            }
            .ringSpace(horizontalSpace = HorizontalRingSpace.Reserved, verticalPadding = verticalPadding),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        content()
    }
}
