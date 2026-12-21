package me.haroldmartin.riso.showcase

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoMarkPosition
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTheme

@Composable
internal fun Showcase() {
    var selected by rememberSaveable { mutableStateOf<Demo?>(null) }
    val demo = selected
    val savedPages = rememberSaveableStateHolder()
    BackHandler(enabled = demo != null) { selected = null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RisoTheme.colors.background)
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = RisoTheme.layout.dialogMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = RisoTheme.layout.screenPadding),
        ) {
            if (demo != null) {
                RisoLink(stringResource(R.string.back_to_components), onClick = { selected = null })
            }
            Text(
                text = demo?.title ?: stringResource(R.string.app_name),
                style = RisoTheme.typography.title,
                modifier = Modifier
                    .padding(vertical = RisoTheme.spacing.small)
                    .semantics { heading() },
            )
        }
        savedPages.SaveableStateProvider(demo?.name ?: "catalog") {
            RisoScaffold(
                modifier = Modifier.weight(1f),
                primaryPane = {
                    if (demo == null) {
                        Catalog(onOpen = { selected = it })
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
                        ) {
                            demo.content()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun Catalog(onOpen: (Demo) -> Unit) {
    Column {
        Demo.entries.forEach { demo ->
            RisoActionRow(onClick = { onOpen(demo) }, markPosition = RisoMarkPosition.End) {
                Text(demo.title)
            }
        }
    }
}
