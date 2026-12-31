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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoLink
import me.haroldmartin.riso.RisoMarkPosition
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoTheme

@Composable
internal fun Showcase() {
    var selected by rememberSaveable { mutableStateOf<Demo?>(null) }
    var focusTarget by rememberSaveable { mutableStateOf<Demo?>(null) }
    val demo = selected
    val screenTitle = demo?.title ?: stringResource(R.string.app_name)
    val savedPages = rememberSaveableStateHolder()
    val navigateBack = {
        focusTarget = demo
        selected = null
    }
    BackHandler(enabled = demo != null, onBack = navigateBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RisoTheme.colors.background)
            .safeDrawingPadding()
            .semantics { paneTitle = screenTitle },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (demo?.isFullScreen != true) {
            ScreenHeader(title = screenTitle, onBack = navigateBack.takeIf { demo != null })
        }
        savedPages.SaveableStateProvider(demo?.name ?: "catalog") {
            if (demo?.isFullScreen == true) {
                demo.content(this, navigateBack)
            } else {
                RisoScaffold(
                    modifier = Modifier.weight(1f),
                    primaryPane = {
                        if (demo == null) {
                            Catalog(
                                focusTarget = focusTarget,
                                onClearFocusTarget = { focusTarget = null },
                                onOpen = { selected = it },
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
                            ) {
                                demo.content(this, navigateBack)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ScreenHeader(title: String, onBack: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .padding(horizontal = RisoTheme.layout.screenPadding)
            .widthIn(max = RisoTheme.layout.singlePaneMaxWidth)
            .fillMaxWidth()
            .padding(top = RisoTheme.spacing.medium, bottom = RisoTheme.spacing.small),
    ) {
        if (onBack != null) {
            RisoLink(stringResource(R.string.back_to_components), onClick = onBack)
        }
        Text(
            text = title,
            style = RisoTheme.typography.title,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun Catalog(focusTarget: Demo?, onClearFocusTarget: () -> Unit, onOpen: (Demo) -> Unit) {
    val focusRequesters = remember { Demo.entries.associateWith { FocusRequester() } }
    if (focusTarget != null) {
        SideEffect {
            focusRequesters[focusTarget]?.requestFocus()
            onClearFocusTarget()
        }
    }
    Column {
        focusRequesters.forEach { (demo, focusRequester) ->
            RisoActionRow(
                onClick = { onOpen(demo) },
                modifier = Modifier.focusRequester(focusRequester),
                markPosition = RisoMarkPosition.End,
            ) {
                Text(demo.title)
            }
        }
    }
}
