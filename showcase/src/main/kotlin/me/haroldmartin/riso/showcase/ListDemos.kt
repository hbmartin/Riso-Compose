package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.haroldmartin.riso.RisoButton
import me.haroldmartin.riso.RisoCheckbox
import me.haroldmartin.riso.RisoEmptyState
import me.haroldmartin.riso.RisoGlyph
import me.haroldmartin.riso.RisoGlyphKind
import me.haroldmartin.riso.RisoIconButton
import me.haroldmartin.riso.RisoListItem
import me.haroldmartin.riso.RisoLoadingState
import me.haroldmartin.riso.RisoPageButtons
import me.haroldmartin.riso.RisoPageKeys
import me.haroldmartin.riso.RisoPageState
import me.haroldmartin.riso.RisoPagedColumn
import me.haroldmartin.riso.RisoPagedListState
import me.haroldmartin.riso.RisoPagedScroll
import me.haroldmartin.riso.RisoSurface
import me.haroldmartin.riso.RisoSwitchRow
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.rememberRisoPageState
import me.haroldmartin.riso.rememberRisoPagedListState
import me.haroldmartin.riso.risoVerticalScroll

private const val LONG_LIST_SIZE = 5000
private const val FAR_ITEM = 4000
private const val ADDED_ITEMS = 10
private const val TALL_ROW_INTERVAL = 4
private const val PARAGRAPHS = 24

@Composable
internal fun ColumnScope.ListItemDemo() {
    var message by rememberSaveable { mutableStateOf("Choose a row") }
    var isDone by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("Inbox") }
    Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    RisoListItem(
        title = { Text("Water the plants") },
        onClick = { message = "Row opened" },
        onClickLabel = "Open",
        supporting = { Text("Every Friday") },
        leading = {
            RisoCheckbox(
                checked = isDone,
                onCheckedChange = { isDone = it },
                modifier = Modifier.semantics { contentDescription = "Done: Water the plants" },
            )
        },
        trailing = {
            RisoIconButton(onClick = { message = "More options" }, contentDescription = "More options") {
                RisoGlyph(RisoGlyphKind.Ellipsis)
            }
        },
    )
    RisoListItem(title = { Text("A row with only a title") }, onClick = { message = "Plain row opened" })
    RisoListItem(title = { Text("Disabled row") }, onClick = {}, enabled = false)
    // The selected row is the one another pane would show.
    listOf("Inbox", "Archive").forEach { folder ->
        RisoListItem(
            title = { Text(folder) },
            onClick = {
                selected = folder
                message = "$folder selected"
            },
            selected = folder == selected,
            supporting = { Text("Selects on a click") },
        )
    }
}

// Thousands of rows of different heights, to try on a device. Adding rows above the page leaves it where it is.
@Composable
internal fun ColumnScope.PagedColumnDemo() {
    var firstNumber by rememberSaveable { mutableIntStateOf(1) }
    val items = remember(firstNumber) { (firstNumber..LONG_LIST_SIZE).toList() }
    val listState = rememberRisoPagedListState()
    ListPosition(listState)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoButton(onClick = { listState.showItem(FAR_ITEM - firstNumber) }) { Text("Go to $FAR_ITEM") }
        RisoButton(onClick = { firstNumber -= ADDED_ITEMS }) { Text("Add $ADDED_ITEMS above") }
    }
    RisoSurface(Modifier.fillMaxWidth().height(320.dp)) {
        RisoPagedColumn(
            items = items,
            itemKey = { it },
            modifier = Modifier.fillMaxSize().padding(RisoTheme.spacing.extraSmall),
            state = listState,
        ) { number ->
            RisoListItem(
                title = { Text("Row $number") },
                supporting = if (number % TALL_ROW_INTERVAL == 0) {
                    { Text("Some rows take more lines than others, so a page holds a different number of them.") }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
internal fun ColumnScope.PageKeysDemo() {
    var isOn by rememberSaveable { mutableStateOf(true) }
    val items = remember { (1..LONG_LIST_SIZE).toList() }
    val listState = rememberRisoPagedListState()
    RisoPageKeys(pager = listState, enabled = isOn)
    RisoSwitchRow(checked = isOn, onCheckedChange = { isOn = it }) { Text("Turn pages with the page buttons") }
    ListPosition(listState)
    RisoSurface(Modifier.fillMaxWidth().height(240.dp)) {
        RisoPagedColumn(
            items = items,
            itemKey = { it },
            modifier = Modifier.fillMaxSize().padding(RisoTheme.spacing.extraSmall),
            state = listState,
            keys = isOn,
        ) { number -> RisoListItem(title = { Text("Row $number") }) }
    }
}

// Content of the app's own that turns by pages, with the page buttons a scaffold pane shows.
@Composable
internal fun ColumnScope.PagedScrollDemo() {
    val pageState = rememberRisoPageState()
    PagePosition(pageState)
    RisoSurface(Modifier.fillMaxWidth().height(280.dp)) {
        RisoPagedScroll(
            modifier = Modifier.fillMaxSize().padding(RisoTheme.spacing.small),
            state = pageState,
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            repeat(PARAGRAPHS) { Text("Paragraph ${it + 1} of a chapter that is longer than its frame.") }
        }
    }
}

// The same buttons outside the content they turn, which scrolls with the modifier.
@Composable
internal fun ColumnScope.PageButtonsDemo() {
    val pageState = rememberRisoPageState()
    RisoSurface(Modifier.fillMaxWidth().height(200.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(RisoTheme.borders.standard)
                .risoVerticalScroll(state = rememberScrollState(), pageState = pageState)
                .padding(RisoTheme.spacing.small),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            repeat(PARAGRAPHS) { Text("Note ${it + 1}, in a column the app scrolls itself.") }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PagePosition(pageState)
        RisoPageButtons(pager = pageState)
    }
}

// The state has no page until its region is laid out, which is not the same as one page.
@Composable
private fun PagePosition(pageState: RisoPageState) {
    val page = pageState.page
    Text(
        text = if (page == null) "" else "Page ${page.number} of ${page.total}",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ListPosition(listState: RisoPagedListState) {
    val position = listState.position
    Text(
        text = if (position == null) {
            "Rows"
        } else {
            "Rows ${position.firstIndex + 1} to ${position.lastIndex + 1} of ${position.itemCount}"
        },
    )
}

@Composable
internal fun ColumnScope.EmptyStateDemo() {
    var isEmpty by rememberSaveable { mutableStateOf(true) }
    Column(modifier = Modifier.height(280.dp)) {
        if (isEmpty) {
            RisoEmptyState(
                message = "Nothing due today",
                supporting = "Todos with a date show up here",
                glyph = RisoGlyphKind.Check,
            ) { RisoButton(onClick = { isEmpty = false }) { Text("Add a todo") } }
        } else {
            RisoListItem(title = { Text("Water the plants") }, onClick = { isEmpty = true }, onClickLabel = "Remove")
        }
    }
}

@Composable
internal fun ColumnScope.LoadingStateDemo() {
    RisoLoadingState(modifier = Modifier.height(200.dp), message = "Syncing…", supporting = "120 of 400")
}
