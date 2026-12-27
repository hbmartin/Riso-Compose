package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.haroldmartin.riso.RisoActionRow
import me.haroldmartin.riso.RisoAdaptivePaneLayout
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoConfirmationDialog
import me.haroldmartin.riso.RisoDialog
import me.haroldmartin.riso.RisoDialogHeight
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
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.risoVerticalScroll

private const val SAMPLE_ITEM_COUNT = 12
private const val LONG_DIALOG_LINES = 24
private val ADAPTIVE_DEMO_BREAKPOINT = 480.dp
private val ADAPTIVE_DEMO_MIN_HEIGHT = 140.dp
private val ADAPTIVE_DEMO_HEIGHT = 200.dp

@Composable
internal fun ColumnScope.ScaffoldDemo() {
    var notes by rememberSaveable { mutableIntStateOf(0) }
    RisoSurface(Modifier.fillMaxWidth().height(320.dp)) {
        RisoScaffold(
            primaryPane = {
                Text("Notes added: $notes", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                repeat(SAMPLE_ITEM_COUNT) { Text("Notebook item " + (it + 1)) }
            },
            floatingActionButton = {
                RisoFloatingActionButton(onClick = { notes++ }) { Text("Add note") }
            },
        )
    }
}

@Composable
internal fun ColumnScope.AdaptivePaneLayoutDemo() {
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
    // Showcase hosts demos inside a single-pane scaffold, so scale the demo's Auto thresholds to fit its preview box.
    RisoTheme(
        colors = RisoTheme.colors,
        typography = RisoTheme.typography,
        spacing = RisoTheme.spacing,
        borders = RisoTheme.borders,
        shapes = RisoTheme.shapes,
        layout = RisoTheme.layout.copy(
            twoPaneBreakpoint = ADAPTIVE_DEMO_BREAKPOINT,
            twoPaneMinimumHeight = ADAPTIVE_DEMO_MIN_HEIGHT,
        ),
        fields = RisoTheme.fields,
    ) {
        RisoAdaptivePaneLayout(
            modifier = Modifier.fillMaxWidth().height(ADAPTIVE_DEMO_HEIGHT),
            layoutMode = mode,
            activePane = pane,
            primaryPane = { PaneSample("Primary pane") },
            secondaryPane = { PaneSample("Secondary pane") },
        )
    }
}

@Composable
private fun PaneSample(text: String) {
    RisoSurface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .risoVerticalScroll(rememberScrollState())
                .padding(RisoTheme.spacing.medium),
        ) {
            Text(text)
        }
    }
}

@Composable
internal fun ColumnScope.DialogDemo() {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var height by rememberSaveable { mutableStateOf(RisoDialogHeight.FitContent) }
    var isLong by rememberSaveable { mutableStateOf(false) }
    RisoButton(onClick = { isOpen = true }) { Text("Open dialog") }
    RisoOptionGroup(
        options = listOf(
            "Fit content" to RisoDialogHeight.FitContent,
            "Fill height" to RisoDialogHeight.Fill,
        ),
        selected = height,
        onSelectionChange = { height = it },
        label = "Dialog height",
    )
    RisoSwitchRow(checked = isLong, onCheckedChange = { isLong = it }) { Text("Long content") }
    if (isOpen) {
        RisoDialog(onDismissRequest = { isOpen = false }, height = height) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .risoVerticalScroll(rememberScrollState())
                    .padding(RisoTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
            ) {
                Text(
                    text = "Notebook details",
                    style = RisoTheme.typography.title,
                    modifier = Modifier.semantics { heading() },
                )
                Text("This outlined surface is a dialog. Use Back, tap outside it, or press Close to dismiss it.")
                if (isLong) {
                    repeat(LONG_DIALOG_LINES) { index ->
                        Text("Section ${index + 1}: extra details so the dialog reaches its height cap and scrolls.")
                    }
                }
                RisoButton(onClick = { isOpen = false }) { Text("Close") }
            }
        }
    }
}

@Composable
internal fun ColumnScope.PickerDialogDemo() {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var paper by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    Text(
        text = paper.ifEmpty { "No paper size selected" },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    RisoActionRow(
        onClick = {
            draft = paper
            isOpen = true
        },
    ) { Text("Choose paper size") }
    if (isOpen) {
        RisoPickerDialog(
            onDismissRequest = { isOpen = false },
            title = "Paper size",
            primaryPane = {
                RisoRadioGroup(
                    options = listOf("A4", "A5", "Letter"),
                    selected = draft,
                    onSelectionChange = { draft = it },
                    modifier = Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState()),
                ) { Text(it) }
            },
            dismiss = RisoPickerAction("Cancel", onClick = { isOpen = false }),
            confirm = RisoPickerAction(
                label = "Apply",
                enabled = draft.isNotEmpty(),
                onClick = {
                    paper = draft
                    isOpen = false
                },
            ),
        )
    }
}

@Composable
internal fun ColumnScope.ConfirmationDialogDemo() {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf("Article kept") }
    Text(text = status, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoButton(onClick = { isOpen = true }) { Text("Remove sample article") }
    if (isOpen) {
        RisoConfirmationDialog(
            title = "Remove this article?",
            message = "Removing the sample article clears its offline copy from this device. " +
                "You can keep it or confirm removal below.",
            confirm = RisoPickerAction(
                label = "Remove",
                onClick = {
                    status = "Article removed"
                    isOpen = false
                },
            ),
            dismissLabel = "Keep article",
            onDismissRequest = {
                status = "Article kept"
                isOpen = false
            },
        )
    }
}

@Composable
internal fun ColumnScope.VerticalScrollDemo() {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf("Choose a chapter") }
    Text(selected, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoButton(onClick = { scope.launch { scroll.scrollTo(0) } }, enabled = scroll.canScrollBackward) {
        Text("Return to top")
    }
    RisoSurface(Modifier.fillMaxWidth().height(192.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(RisoTheme.borders.standard)
                .risoVerticalScroll(scroll),
        ) {
            repeat(SAMPLE_ITEM_COUNT) { index ->
                val chapter = "Chapter " + (index + 1)
                RisoActionRow(onClick = { selected = chapter }) { Text(chapter) }
            }
        }
    }
}

@Composable
internal fun ColumnScope.HideSystemBarsDemo() {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    RisoButton(onClick = { isOpen = true }) { Text("Open with hidden system bars") }
    if (isOpen) {
        RisoDialog(onDismissRequest = { isOpen = false }, height = RisoDialogHeight.Fill) {
            RisoHideSystemBars()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .risoVerticalScroll(rememberScrollState())
                    .padding(RisoTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
            ) {
                Text("The dialog hides the system bars.")
                RisoButton(onClick = { isOpen = false }) { Text("Restore system bars") }
            }
        }
    }
}
