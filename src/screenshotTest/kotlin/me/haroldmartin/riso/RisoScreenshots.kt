@file:Suppress("MagicNumber")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.tools.screenshot.PreviewTest
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

private val COMPACT_MONTH_HEIGHT = 200.sp
private val SEARCH_PICKER_HEIGHT = 340.sp

// Every screenshot renders left to right and right to left, at the default font scale and at twice that.
@Preview(name = "ltr", showBackground = true, widthDp = 400)
@Preview(name = "rtl", showBackground = true, widthDp = 400, locale = "ar")
@Preview(name = "ltr-large", showBackground = true, widthDp = 400, fontScale = 2f)
@Preview(name = "rtl-large", showBackground = true, widthDp = 400, locale = "ar", fontScale = 2f)
internal annotation class RisoPreviews

@Composable
internal fun Gallery(content: @Composable () -> Unit) {
    RisoTheme {
        Column(
            modifier = Modifier.padding(RisoTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        ) {
            content()
        }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun Buttons() = Gallery {
    RisoButton(onClick = {}, emphasis = RisoButtonEmphasis.Strong) { Text("Strong action") }
    RisoButton(onClick = {}) { Text("Standard action") }
    RisoButton(onClick = {}, enabled = false) { Text("Disabled action") }
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoLink(text = "OK", onClick = {})
        RisoLink(text = "Help", onClick = {})
        RisoIconButton(onClick = {}, contentDescription = "Close") { RisoGlyph(glyph = RisoGlyphKind.Close) }
        RisoFloatingActionButton(onClick = {}) { Text("New") }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun Selections() = Gallery {
    RisoCheckboxRow(checked = true, onCheckedChange = {}) { Text("Checked") }
    RisoCheckboxRow(checked = false, onCheckedChange = {}, enabled = false) { Text("Disabled") }
    RisoSwitchRow(checked = true, onCheckedChange = {}) { Text("On") }
    RisoSwitchRow(checked = false, onCheckedChange = {}) { Text("Off") }
    RisoRadioGroup(options = listOf("One", "Two"), selected = "One", onSelectionChange = {}, label = "Pick one") {
        Text(it)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoCheckbox(checked = true, onCheckedChange = {})
        RisoSwitch(checked = true, onCheckedChange = {}, enabled = false)
        RisoRadioButton(selected = true, onClick = {})
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun Options() = Gallery {
    RisoOptionGroup(
        options = listOf("Slow" to 1, "Medium" to 2, "Fast" to 3),
        selected = 2,
        onSelectionChange = {},
        label = "Speed",
    )
    RisoChoiceButton(selected = true, onClick = {}) { Text("Chosen") }
    RisoStepper(value = 2, onValueChange = {}, valueRange = 0..4, modifier = Modifier.fillMaxWidth(), label = "Copies")
    RisoColorChooser(selection = RisoColorChoice.Random, onSelectionChange = {})
}

// Each button is as wide as its checked form, so checking one moves none of the others.
@PreviewTest
@RisoPreviews
@Composable
private fun ToggleButtons() = Gallery {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { day ->
            RisoToggleButton(checked = day == "Mon" || day == "Wed", onCheckedChange = {}) { Text(day) }
        }
    }
    RisoToggleButton(checked = true, onCheckedChange = {}, enabled = false) { Text("Disabled") }
}

@PreviewTest
@RisoPreviews
@Composable
private fun TextFields() = Gallery {
    RisoTextField(state = rememberTextFieldState("B3/S23"), label = "Rule")
    RisoTextField(state = rememberTextFieldState("B3/S"), label = "Rule", isError = true)
    RisoTextField(
        state = rememberTextFieldState("B3/S"),
        label = "Rule",
        isError = true,
        supportingText = "Add the survival counts",
    )
    RisoTextField(state = rememberTextFieldState("B3/S23"), label = "Rule", enabled = false)
}

@PreviewTest
@RisoPreviews
@Composable
private fun TextFieldSlots() = Gallery {
    RisoTextField(state = rememberTextFieldState(), label = "Item", placeholder = "Milk, eggs, bread")
    RisoTextField(
        state = rememberTextFieldState("4.50"),
        label = "Price",
        isError = true,
        supportingText = "Enter whole dollars",
        leading = { Text("$") },
        trailing = { Text("each") },
    )
    RisoTextField(
        state = rememberTextFieldState("Groceries"),
        label = "List",
        leading = { RisoGlyph(glyph = RisoGlyphKind.Check) },
        trailing = { RisoLink(text = "Clear", onClick = {}) },
    )
    RisoSecureTextField(state = rememberTextFieldState("hunter2"), label = "Password")
}

// Entries above the field with a suggestion below, then a name the app refused, then a disabled field.
@PreviewTest
@RisoPreviews
@Composable
private fun ChipFields() = Gallery {
    RisoChipField(
        entries = listOf("Ana", "Ben", "Chidi Anagonye"),
        onAdd = {},
        onRemove = {},
        state = rememberTextFieldState("Da"),
        label = "Guests",
        suggestions = listOf("Dana", "Dario"),
    ) { it }
    RisoChipField(
        entries = listOf("Ana"),
        onAdd = {},
        onRemove = {},
        state = rememberTextFieldState("Ana"),
        label = "Guests",
        isError = true,
        supportingText = "Already invited",
    ) { it }
    RisoChipField(
        entries = listOf("Ana", "Ben"),
        onAdd = {},
        onRemove = {},
        state = rememberTextFieldState(),
        label = "Guests",
        enabled = false,
        placeholder = "A name",
    ) { it }
}

@PreviewTest
@RisoPreviews
@Composable
private fun SegmentedControls() = Gallery {
    RisoSegmentedControl(
        options = listOf("All", "Open", "Done"),
        selected = "Open",
        onSelectionChange = {},
        label = "Show",
    ) { it }
    RisoSegmentedControl(options = listOf("Day", "Week"), selected = "Day", onSelectionChange = {}, enabled = false) {
        it
    }
    RisoSegmentedControl(
        options = listOf("Newest first", "Oldest first", "By name"),
        selected = "Newest first",
        onSelectionChange = {},
        label = "Sort",
    ) { it }
}

@PreviewTest
@RisoPreviews
@Composable
private fun SelectFields() = Gallery {
    RisoSelectField(
        options = listOf("Never", "Every day"),
        selected = "Every day",
        onSelectionChange = {},
        label = "Repeat",
    ) { it }
    RisoSelectField(
        options = listOf("Home", "Work"),
        selected = null,
        onSelectionChange = {},
        label = "List",
        placeholder = "Choose a list",
        isError = true,
        supportingText = "Every task needs a list",
    ) { it }
    RisoSelectField(
        options = listOf("Home", "Work"),
        selected = "Work",
        onSelectionChange = {},
        label = "List",
        enabled = false,
    ) { it }
}

@PreviewTest
@RisoPreviews
@Composable
private fun ListItems() = Gallery {
    RisoListItem(
        title = { Text("Return the library books") },
        onClick = {},
        supporting = { Text("Today") },
        leading = { RisoCheckbox(checked = false, onCheckedChange = {}) },
        trailing = {
            RisoIconButton(onClick = {}, contentDescription = "Delete") { RisoGlyph(glyph = RisoGlyphKind.Close) }
        },
    )
    RisoListItem(
        title = { Text("Plan the trip to the mountains with everyone") },
        onClick = {},
        leading = { RisoCheckbox(checked = true, onCheckedChange = {}) },
    )
    RisoListItem(title = { Text("Storage") }, supporting = { Text("12 GB of 64 GB used") })
    RisoListItem(title = { Text("Sync") }, onClick = {}, enabled = false, supporting = { Text("Offline") })
}

@PreviewTest
@RisoPreviews
@Composable
private fun Bars() = Gallery {
    RisoTopBar(title = "Groceries", onBack = {}) {
        RisoIconButton(onClick = {}, contentDescription = "Close") { RisoGlyph(glyph = RisoGlyphKind.Close) }
    }
    RisoTopBar(title = "Settings")
    RisoBanner(message = "You're offline. Changes sync when you're back.", glyph = RisoGlyphKind.Error) {
        RisoButton(onClick = {}) { Text("Try again") }
    }
    RisoBanner(message = "Synced")
    RisoUndoBar(message = "Task deleted", onUndo = {}, onDismiss = {})
}

@PreviewTest
@RisoPreviews
@Composable
private fun States() = Gallery {
    RisoEmptyState(
        message = "Nothing due today",
        modifier = Modifier.height(280.dp),
        supporting = "Tasks with a due date show up here",
        glyph = RisoGlyphKind.Check,
    ) { RisoButton(onClick = {}) { Text("Add a task") } }
    RisoLoadingState(modifier = Modifier.height(160.dp), supporting = "120 of 400")
}

@PreviewTest
@RisoPreviews
@Composable
private fun DatePicker() = Gallery {
    RisoDatePicker(
        date = LocalDate.of(2026, 9, 10),
        onDateChange = {},
        today = LocalDate.of(2026, 9, 24),
        minDate = LocalDate.of(2026, 9, 7),
    )
}

@PreviewTest
@RisoPreviews
@Composable
private fun MonthGrid() = Gallery {
    val month = YearMonth.of(2026, 9)
    val notes = mapOf(3 to "Rent", 10 to "Dentist", 11 to "Gym", 24 to "Library", 29 to "Gym")
    RisoMonthGrid(month = month, showWeekNumbers = true, showAdjacentDays = true) { day ->
        val isInMonth = YearMonth.from(day) == month
        RisoDayCell(
            date = day,
            onClick = {},
            selected = isInMonth && day.dayOfMonth == 10,
            today = isInMonth && day.dayOfMonth == 24,
            enabled = !isInMonth || day.dayOfMonth != 7,
            adjacent = !isInMonth,
        ) {
            notes[day.dayOfMonth]?.takeIf { isInMonth }?.let { note ->
                Text(text = note, softWrap = false, maxLines = 1, style = RisoTheme.typography.supporting)
            }
        }
    }
    // A fixed height, shared by the weeks. It grows with the text, which a fixed height in dp wouldn't.
    val height = with(LocalDensity.current) { COMPACT_MONTH_HEIGHT.toDp() }
    RisoMonthGrid(month = month, modifier = Modifier.height(height), firstDayOfWeek = DayOfWeek.MONDAY) { day ->
        RisoDayCell(date = day, today = day.dayOfMonth == 24)
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun TimePickers() = Gallery {
    RisoTimePicker(time = LocalTime.of(14, 35), onTimeChange = {}, is24Hour = false)
    RisoTimePicker(time = LocalTime.of(14, 32), onTimeChange = {}, is24Hour = true)
}

@PreviewTest
@RisoPreviews
@Composable
private fun PinFields() = Gallery {
    RisoPinField(state = TextFieldState("12"), label = "PIN", supportingText = "4 digits")
    RisoPinField(state = TextFieldState("123456"), length = 6, isRevealed = true, label = "Code")
    RisoPinField(state = TextFieldState("1234"), label = "PIN", isError = true, supportingText = "Wrong PIN")
    RisoPinField(state = TextFieldState("12"), enabled = false, label = "PIN")
}

// Rows of different heights: a page ends after the last one that fits, and the buttons keep their own space.
@PreviewTest
@RisoPreviews
@Composable
private fun PagedColumn() = Gallery {
    RisoPagedColumn(
        items = (1..12).toList(),
        itemKey = { it },
        modifier = Modifier.height(320.dp),
    ) { item ->
        RisoCheckboxRow(checked = item == 1, onCheckedChange = {}) {
            Text(if (item == 2) "Item 2 has a longer title that wraps onto a second line" else "Item $item")
        }
    }
}

// The matches for a query with one of them selected, and then a query that matches nothing. The heights follow the
// text size, so the larger text has room for its rows too.
@PreviewTest
@RisoPreviews
@Composable
private fun SearchPickers() = Gallery {
    val cities = listOf("Amsterdam", "Berlin", "Bern", "Copenhagen", "Hamburg", "Rotterdam", "Vienna", "Zurich")
    val listHeight = with(LocalDensity.current) { SEARCH_PICKER_HEIGHT.toDp() }
    RisoSearchPicker(
        state = rememberTextFieldState("er"),
        options = cities.filter { it.contains(other = "er", ignoreCase = true) },
        selected = "Bern",
        onSelectionChange = {},
        label = "City",
        modifier = Modifier.height(listHeight),
    ) { it }
    RisoSearchPicker(
        state = rememberTextFieldState("Atlantis"),
        options = emptyList<String>(),
        selected = "Bern",
        onSelectionChange = {},
        label = "City",
        modifier = Modifier.height(listHeight / 2),
    ) { it }
}

// A column of the app's own with the page buttons a scaffold pane shows, and then the same buttons placed by the app
// under a column that scrolls with the modifier.
@PreviewTest
@RisoPreviews
@Composable
private fun PagedScroll() = Gallery {
    RisoSurface(modifier = Modifier.fillMaxWidth().height(240.dp)) {
        RisoPagedScroll(modifier = Modifier.padding(RisoTheme.spacing.small)) {
            (1..12).forEach { Text("Line $it of content taller than its frame") }
        }
    }
    // The state publishes its page after the first frame, which a screenshot doesn't wait for, so the preview sets
    // the page a device would show.
    val pageState = remember {
        RisoPageState().also { it.page = RisoPageInfo(number = 1, total = 4, hasPrevious = false, hasNext = true) }
    }
    RisoSurface(modifier = Modifier.fillMaxWidth().height(106.dp)) {
        Column(
            modifier = Modifier
                .padding(RisoTheme.borders.standard)
                .risoVerticalScroll(state = rememberScrollState(), pageState = pageState)
                .padding(RisoTheme.spacing.small),
        ) {
            (1..12).forEach { Text("Note $it") }
        }
    }
    RisoPageButtons(pager = pageState)
}

// Side by side and then stacked, each with a third of the room for the primary pane.
@PreviewTest
@RisoPreviews
@Composable
private fun PaneArrangements() = Gallery {
    listOf(RisoLayoutMode.TwoPane, RisoLayoutMode.Stacked).forEach { mode ->
        RisoAdaptivePaneLayout(
            primaryPane = { PanePreview(text = "Primary") },
            modifier = Modifier.fillMaxWidth().height(if (mode == RisoLayoutMode.Stacked) 240.dp else 120.dp),
            layoutMode = mode,
            primaryPaneFraction = 1f / 3f,
            secondaryPane = { PanePreview(text = "Secondary") },
        )
    }
}

@Composable
private fun PanePreview(text: String) {
    RisoSurface(modifier = Modifier.fillMaxSize()) {
        Text(text = text, modifier = Modifier.padding(RisoTheme.spacing.small))
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun PickerWithBack() = Gallery {
    RisoSurface(
        modifier = Modifier.fillMaxWidth().height(300.dp),
        borderWidth = RisoTheme.borders.strong,
    ) {
        PickerContent(
            title = "More paper sizes",
            onBack = {},
            auxiliary = null,
            dismiss = RisoPickerAction(label = "Cancel", onClick = {}),
            confirm = RisoPickerAction(label = "Apply", onClick = {}),
            paging = RisoPaging(),
            minimumPaneHeight = RisoTheme.layout.minimumTouchTarget,
        ) {
            RisoRadioGroup(options = listOf("B5", "Legal"), selected = "B5", onSelectionChange = {}) { Text(it) }
        }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun Disclosure() = Gallery {
    RisoDisclosureRow(expanded = false, onExpandedChange = {}) { Text("Collapsed") }
    RisoExpandableSection(expanded = true, onExpandedChange = {}, title = { Text("Expanded") }) {
        Text("Section content")
    }
    RisoCard { Text("Card content", modifier = Modifier.padding(RisoTheme.spacing.medium)) }
}

// Every glyph at its default size, and then at twice that with the standard stroke, in the order of the enum.
@PreviewTest
@RisoPreviews
@Composable
private fun Glyphs() = Gallery {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoGlyphKind.entries.forEach { glyph -> RisoGlyph(glyph = glyph) }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoGlyphKind.entries.forEach { glyph ->
            RisoGlyph(
                glyph = glyph,
                modifier = Modifier.size(RisoTheme.layout.glyphSize * 2),
                strokeWidth = RisoTheme.borders.standard,
            )
        }
    }
}

// Action rows beside a checkbox row, so the start mark's alignment with other rows shows.
@PreviewTest
@RisoPreviews
@Composable
private fun ActionRows() = Gallery {
    RisoCheckboxRow(checked = true, onCheckedChange = {}) { Text("Wrap edges") }
    RisoActionRow(onClick = {}) { Text("Pattern: Glider") }
    RisoActionRow(onClick = {}, markPosition = RisoMarkPosition.End) { Text("Rule: B3/S23") }
    RisoActionRow(onClick = {}, enabled = false) { Text("Calendars") }
}

// A value that fits beside its name and one that doesn't, then a list whose second item is the selected one.
@PreviewTest
@RisoPreviews
@Composable
private fun Rows() = Gallery {
    RisoSectionHeading(text = "Calendar")
    RisoValueRow(label = "Week starts on", value = "Monday", onClick = {})
    RisoValueRow(
        label = "Length of a new event without an end time",
        value = "One hour and thirty minutes",
        onClick = {},
    )
    RisoValueRow(label = "Time zone", value = "Berlin", onClick = {}, markPosition = RisoMarkPosition.End)
    RisoValueRow(label = "Account", value = "Signed out", onClick = {}, enabled = false)
    RisoSectionHeading(text = "Notebooks")
    RisoListItem(title = { Text("Groceries") }, onClick = {}, supporting = { Text("12 notes") })
    RisoListItem(title = { Text("Work") }, onClick = {}, selected = true, supporting = { Text("48 notes") })
    RisoListItem(
        title = { Text("Travel") },
        onClick = {},
        selected = true,
        leading = { RisoCheckbox(checked = false, onCheckedChange = {}) },
    )
}

@PreviewTest
@RisoPreviews
@Composable
private fun Cards() = Gallery {
    RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Clickable card") }
    RisoCard(modifier = Modifier.fillMaxWidth()) {
        Text("Passive card", modifier = Modifier.padding(RisoTheme.spacing.medium))
    }
    RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) { Text("Disabled card") }
}

@PreviewTest
@RisoPreviews
@Composable
private fun DarkTheme() = RisoTheme(colors = RisoThemeDefaults.darkColors) {
    Column(
        modifier = Modifier
            .background(RisoTheme.colors.background)
            .padding(RisoTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoButton(onClick = {}, emphasis = RisoButtonEmphasis.Strong) { Text("Strong action") }
        RisoButton(onClick = {}, enabled = false) { Text("Disabled action") }
        RisoCheckboxRow(checked = true, onCheckedChange = {}) { Text("Checked") }
        RisoSwitchRow(checked = false, onCheckedChange = {}) { Text("Off") }
        RisoTextField(state = rememberTextFieldState("B3/S23"), label = "Rule")
        RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Clickable card") }
        RisoCard(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) { Text("Disabled card") }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun ScaffoldWithPageButtons() = RisoTheme {
    Box(modifier = Modifier.height(400.dp)) {
        RisoScaffold(
            primaryPane = {
                (1..12).forEach { Text("Line $it of a pane taller than the screen") }
            },
        )
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun SearchFields() = Gallery {
    RisoSearchField(
        state = rememberTextFieldState(),
        label = "Search articles",
        onSearch = {},
        onClear = {},
        modifier = Modifier.fillMaxWidth(),
        placeholder = "Title or topic",
    )
    RisoSearchField(
        state = rememberTextFieldState("E-ink paging"),
        label = "Search articles",
        onSearch = {},
        onClear = {},
        modifier = Modifier.fillMaxWidth(),
    )
    Box(modifier = Modifier.width(140.dp)) {
        RisoSearchField(
            state = rememberTextFieldState("Notes"),
            label = "Search",
            onSearch = {},
            onClear = {},
            modifier = Modifier.fillMaxWidth(),
        )
    }
    RisoSearchField(
        state = rememberTextFieldState("Archived"),
        label = "Search articles",
        onSearch = {},
        onClear = {},
        modifier = Modifier.fillMaxWidth(),
        enabled = false,
    )
}

@PreviewTest
@RisoPreviews
@Composable
private fun SearchFieldFocusedInput() = Gallery {
    val fieldFocus = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    DisposableEffect(Unit) {
        inputMode.requestInputMode(InputMode.Keyboard)
        fieldFocus.requestFocus()
        onDispose {}
    }
    RisoSearchFieldContent(
        state = rememberTextFieldState("Focused query"),
        label = "Search articles",
        onSearch = {},
        onClear = {},
        modifier = Modifier.fillMaxWidth(),
        fieldFocus = fieldFocus,
    )
}

@PreviewTest
@RisoPreviews
@Composable
private fun SearchFieldFocusedClear() = Gallery {
    val clearFocus = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    DisposableEffect(Unit) {
        inputMode.requestInputMode(InputMode.Keyboard)
        clearFocus.requestFocus()
        onDispose {}
    }
    RisoSearchFieldContent(
        state = rememberTextFieldState("Focused clear"),
        label = "Search articles",
        onSearch = {},
        onClear = {},
        modifier = Modifier.fillMaxWidth(),
        clearFocus = clearFocus,
    )
}

@PreviewTest
@RisoPreviews
@Composable
private fun ConfirmationDialogs() = Gallery {
    RisoSurface(
        modifier = Modifier.fillMaxWidth(),
        borderWidth = RisoTheme.borders.strong,
    ) {
        ConfirmationDialogContent(
            title = "Remove this article?",
            message = "Removing this article clears its saved copy from this device.",
            confirm = RisoPickerAction(label = "Remove", onClick = {}),
            dismissLabel = "Keep article",
            onDismissRequest = {},
            isWindowBehaviorEnabled = false,
        )
    }
    Box(modifier = Modifier.width(200.dp)) {
        RisoSurface(
            modifier = Modifier.fillMaxWidth(),
            borderWidth = RisoTheme.borders.strong,
        ) {
            ConfirmationDialogContent(
                title = "Remove archive?",
                message = "Stacked actions keep full touch targets.",
                confirm = RisoPickerAction(label = "Remove archive", onClick = {}),
                dismissLabel = "Keep archive",
                onDismissRequest = {},
                isWindowBehaviorEnabled = false,
            )
        }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun ConfirmationDialogOverflowing() = Gallery {
    RisoSurface(
        modifier = Modifier.fillMaxWidth().height(260.dp),
        borderWidth = RisoTheme.borders.strong,
    ) {
        ConfirmationDialogContent(
            title = "Clear offline reading archive?",
            message = "Clearing the offline reading archive removes downloaded chapters, annotations, " +
                "and reading positions stored on this device. Your original source list stays intact, " +
                "but offline access requires syncing again when connected. Long explanations scroll " +
                "by whole pages inside this bounded area so both buttons remain anchored below.",
            confirm = RisoPickerAction(label = "Clear archive", onClick = {}),
            dismissLabel = "Keep archive",
            onDismissRequest = {},
            isWindowBehaviorEnabled = false,
        )
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun SearchAndConfirmationDark() = RisoTheme(colors = RisoThemeDefaults.darkColors) {
    Column(
        modifier = Modifier
            .background(RisoTheme.colors.background)
            .padding(RisoTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        RisoSearchField(
            state = rememberTextFieldState("E-ink paging"),
            label = "Search articles",
            onSearch = {},
            onClear = {},
            modifier = Modifier.fillMaxWidth(),
        )
        RisoSearchField(
            state = rememberTextFieldState("Archived"),
            label = "Search articles",
            onSearch = {},
            onClear = {},
            modifier = Modifier.fillMaxWidth(),
            enabled = false,
        )
        RisoSurface(
            modifier = Modifier.fillMaxWidth(),
            borderWidth = RisoTheme.borders.strong,
        ) {
            ConfirmationDialogContent(
                title = "Remove this article?",
                message = "Removing this article clears its saved copy from this device.",
                confirm = RisoPickerAction(label = "Remove", onClick = {}),
                dismissLabel = "Keep article",
                onDismissRequest = {},
                isWindowBehaviorEnabled = false,
            )
        }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun Navigation() = Gallery {
    val tabs = listOf(
        RisoTab("Home", icon = { RisoGlyph(RisoGlyphKind.Clock) }),
        RisoTab("Reading", icon = { RisoGlyph(RisoGlyphKind.Globe) }),
        RisoTab("Timer", icon = { RisoGlyph(RisoGlyphKind.Play) }),
    )
    RisoTabBar(tabs = tabs, selectedIndex = 0, onSelect = {})
    RisoTabBar(tabs = tabs, selectedIndex = 1, onSelect = {}, modifier = Modifier.width(210.dp))
    RisoTabBar(tabs = tabs, selectedIndex = 2, onSelect = {}, modifier = Modifier.width(150.dp))
    RisoTheme(colors = RisoThemeDefaults.darkColors) {
        RisoTabBar(tabs = tabs, selectedIndex = 1, onSelect = {})
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun RoundToggles() = Gallery {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
            RisoRoundToggleButton(
                checked = day == DayOfWeek.MONDAY || day == DayOfWeek.WEDNESDAY,
                onCheckedChange = {},
                contentDescription = day.name,
                enabled = day != DayOfWeek.SUNDAY,
            ) { Text(day.name.take(1)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        RisoRoundToggleButton(true, {}, "Play") { RisoGlyph(RisoGlyphKind.Play) }
        RisoRoundToggleButton(false, {}, "Pause") { RisoGlyph(RisoGlyphKind.Pause) }
        RisoRoundToggleButton(false, {}, "Stop", enabled = false) { RisoGlyph(RisoGlyphKind.Stop) }
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun TimedActions() = Gallery {
    Text(
        text = "12:34",
        autoSize = RisoTextAutoSize(minFontSize = 12.sp, maxFontSize = 96.sp),
        maxLines = 1,
        style = RisoTheme.typography.heading.copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
    )
    RisoButton(onClick = {}) { RisoIconLabel(label = "Share") { RisoGlyph(RisoGlyphKind.Share) } }
    RisoHoldButton(label = "Hold to stop", onClick = {})
    Column(modifier = Modifier.width(160.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HoldProgress(2, 4)
        HoldProgress(4, 4)
    }
}

@PreviewTest
@RisoPreviews
@Composable
private fun Quantities() = Gallery {
    RisoNumberEntry(
        value = "-12.5",
        onValueChange = {},
        submitLabel = "Apply",
        onSubmit = {},
        allowDecimals = true,
        allowNegative = true,
    ) { "$it%" }
}
