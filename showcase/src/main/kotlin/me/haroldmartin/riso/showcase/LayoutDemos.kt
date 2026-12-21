package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoAdaptivePaneLayout
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoDialog
import me.haroldmartin.riso.RisoFloatingActionButton
import me.haroldmartin.riso.RisoHideSystemBars
import me.haroldmartin.riso.RisoLayoutMode
import me.haroldmartin.riso.RisoOptionGroup
import me.haroldmartin.riso.RisoPane
import me.haroldmartin.riso.RisoPickerAction
import me.haroldmartin.riso.RisoPickerDialog
import me.haroldmartin.riso.RisoRadioGroup
import me.haroldmartin.riso.RisoScaffold
import me.haroldmartin.riso.RisoSurface
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll

@Composable
internal fun ScaffoldDemo() {
    var notes by rememberSaveable { mutableIntStateOf(0) }
    RisoSurface(Modifier.fillMaxWidth().height(320.dp)) {
        RisoScaffold(
            primaryPane = {
                Text("Notes added: $notes")
                repeat(12) { Text("Notebook page " + (it + 1)) }
            },
            floatingActionButton = {
                RisoFloatingActionButton(onClick = { notes++ }) { Text("Add note") }
            },
        )
    }
}

@Composable
internal fun AdaptivePaneLayoutDemo() {
    var mode by rememberSaveable { mutableStateOf(RisoLayoutMode.Auto) }
    var pane by rememberSaveable { mutableStateOf(RisoPane.Primary) }
    RisoOptionGroup(
        options = listOf(
            "Auto" to RisoLayoutMode.Auto,
            "Single pane" to RisoLayoutMode.SinglePane,
            "Two panes" to RisoLayoutMode.TwoPane,
        ),
        selected = mode,
        onSelectionChange = { mode = it },
        label = "Layout mode",
    )
    if (mode != RisoLayoutMode.TwoPane) {
        RisoOptionGroup(
            options = listOf("Primary" to RisoPane.Primary, "Secondary" to RisoPane.Secondary),
            selected = pane,
            onSelectionChange = { pane = it },
            label = "Active pane in single-pane mode",
        )
    }
    RisoAdaptivePaneLayout(
        modifier = Modifier.fillMaxWidth().height(160.dp),
        layoutMode = mode,
        activePane = pane,
        primaryPane = { PaneSample("Primary pane") },
        secondaryPane = { PaneSample("Secondary pane") },
    )
}

@Composable
private fun PaneSample(text: String) {
    RisoSurface(Modifier.fillMaxWidth()) {
        Text(text, Modifier.padding(RisoTheme.spacing.medium))
    }
}

@Composable
internal fun DialogDemo() {
    var open by rememberSaveable { mutableStateOf(false) }
    RisoButton(onClick = { open = true }) { Text("Open dialog") }
    if (open) {
        RisoDialog(onDismissRequest = { open = false }) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .risoVerticalScroll(rememberScrollState())
                    .padding(RisoTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
            ) {
                Text("Notebook details", style = RisoTheme.typography.title)
                Text("This outlined surface is a dialog. Use Back, tap outside it, or press Close to dismiss it.")
                RisoButton(onClick = { open = false }) { Text("Close") }
            }
        }
    }
}

@Composable
internal fun PickerDialogDemo() {
    var open by rememberSaveable { mutableStateOf(false) }
    var paper by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    Text(paper.ifEmpty { "No paper size selected" })
    RisoButton(onClick = {
        draft = paper
        open = true
    }) { Text("Choose paper size") }
    if (open) {
        RisoPickerDialog(
            onDismissRequest = { open = false },
            title = "Paper size",
            primaryPane = {
                RisoRadioGroup(
                    options = listOf("A4", "A5", "Letter"),
                    selected = draft,
                    onSelectionChange = { draft = it },
                    modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState()),
                ) { Text(it) }
            },
            dismiss = RisoPickerAction("Cancel", onClick = { open = false }),
            confirm = RisoPickerAction(
                label = "Apply",
                enabled = draft.isNotEmpty(),
                onClick = {
                    paper = draft
                    open = false
                },
            ),
        )
    }
}

@Composable
internal fun VerticalScrollDemo() {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf("Choose a page") }
    Text(selected)
    RisoButton(onClick = { scope.launch { scroll.scrollTo(0) } }, enabled = scroll.canScrollBackward) {
        Text("Return to top")
    }
    RisoSurface(Modifier.fillMaxWidth().height(192.dp)) {
        Column(Modifier.fillMaxSize().risoVerticalScroll(scroll)) {
            repeat(12) {
                val page = "Page " + (it + 1)
                RisoActionRow(onClick = { selected = page }) { Text(page) }
            }
        }
    }
}

@Composable
internal fun HideSystemBarsDemo() {
    var open by rememberSaveable { mutableStateOf(false) }
    RisoButton(onClick = { open = true }) { Text("Open with hidden system bars") }
    if (open) {
        RisoDialog(onDismissRequest = { open = false }) {
            RisoHideSystemBars()
            Column(
                modifier = Modifier.fillMaxSize()
                    .risoVerticalScroll(rememberScrollState())
                    .padding(RisoTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
            ) {
                Text("The dialog hides the system bars.")
                RisoButton(onClick = { open = false }) { Text("Restore system bars") }
            }
        }
    }
}
