# Riso Compose

Riso is a Jetpack Compose design system for e-ink displays. It is vendor-neutral and has no device SDK dependencies.

Start with the [app guide](docs/app-guide.md), the [searchable Kotlin API index](docs/api.md)
or the [component gallery](docs/components.md). To test an unreleased revision, see
[local and CI builds](docs/contributing.md).

## Install

```kotlin
dependencies {
    implementation("me.haroldmartin:riso-compose:0.6.0")
}
```

The install snippet uses the published release. This README also covers the next version. Pick a tag from the
[releases](https://github.com/hbmartin/Riso-Compose/releases) and read the README there.

Riso exposes Compose BOM 2026.12.00 (Compose 1.13.1) along with Compose UI, Foundation and Material 3 as API
dependencies. Gradle resolves an older BOM in your app up to those versions, so use that BOM or a later one.
Compose 1.13.1 requires `compileSdk` 37.1 or later. Riso itself requires `minSdk` 26 or later, or 24 up to version
0.4.0. With AGP 9, set the minor API level in the `compileSdk` block:

```kotlin
android {
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        minSdk = 26
    }
}
```

Consumers need JDK 21 or later, and the Compose compiler plugin of their Kotlin version.

| Riso | `minSdk` | `compileSdk` | Compose BOM | AGP | Kotlin |
|---|---|---|---|---|---|
| 0.5.0 and 0.6.0 | 26 | 37.1 | 2026.12.00 | 9.1.0 or later | 2.4.0 or later |
| 0.2.0 to 0.4.0 | 24 | 37.1 | 2026.12.00 | 9.1.0 or later | 2.4.0 or later |

Riso is built with AGP 9.5.3 and Kotlin 2.5.0. The table's AGP and Kotlin versions are the oldest that built a small app
with Riso: AGP 9.0.1 is refused by Compose, and Kotlin 2.3.21 can't read Riso's classes.

## Build a screen

```kotlin
@Composable
fun TodosScreen(todos: List<Todo>, onDoneChange: (Todo, Boolean) -> Unit, onOpen: (Todo) -> Unit, onAdd: () -> Unit) {
    val listState = rememberRisoPagedListState()
    RisoTheme {
        RisoScaffold(
            primaryPane = {
                RisoPagedColumn(items = todos, itemKey = { it.id }, state = listState) { todo ->
                    RisoListItem(
                        title = { Text(todo.title) },
                        onClick = { onOpen(todo) },
                        leading = {
                            RisoCheckbox(
                                checked = todo.isDone,
                                onCheckedChange = { onDoneChange(todo, it) },
                                modifier = Modifier.semantics { contentDescription = "Done: ${todo.title}" },
                            )
                        },
                    )
                }
            },
            // The list turns its own pages.
            scrollPanes = false,
            topBar = {
                RisoTopBar(title = "Todos") { RisoButton(onClick = onAdd) { Text("Add") } }
            },
        )
    }
}
```

[`TodosExample.kt`](showcase/src/main/kotlin/me/haroldmartin/riso/showcase/TodosExample.kt) is a complete todo app in
one file to copy from: a filter, a paged list, an editor that validates, a due date dialog, undo, and offline and empty
states. [`CollectionScreen.kt`](showcase/src/main/kotlin/me/haroldmartin/riso/showcase/CollectionScreen.kt) (hosted by
[`CollectionExample.kt`](showcase/src/main/kotlin/me/haroldmartin/riso/showcase/CollectionExample.kt)) shows a reusable
two-pane collection and reader with `RisoSearchField`, `RisoSegmentedControl`, `RisoPagedColumn`,
`RisoConfirmationDialog`, `RisoUndoBar`, `RisoBanner`, and single-owner hardware page-key routing. The showcase app
runs both examples, and its tests check them.

### A screen that fills the window

A scaffold scrolls its panes and keeps a pane that has the whole width from growing wider than
`RisoLayoutTokens.singlePaneMaxWidth`, which suits a list or a form. A calendar, a board or a map wants all of the
window instead. Three arguments give it that:

```kotlin
@Composable
fun MonthScreen(month: YearMonth, day: LocalDate, events: List<Event>, onDayChange: (LocalDate) -> Unit) {
    RisoTheme {
        RisoScaffold(
            primaryPane = {
                // With a height to fill, the six weeks share it.
                RisoMonthGrid(month = month, modifier = Modifier.fillMaxSize(), showWeekNumbers = true) { date ->
                    RisoDayCell(date = date, onClick = { onDayChange(date) }, selected = date == day) {
                        events.filter { it.date == date }.forEach { Text(it.title, maxLines = 1) }
                    }
                }
            },
            secondaryPane = {
                // The day's events turn their own pages, with page buttons below them.
                RisoPagedScroll(modifier = Modifier.fillMaxSize()) {
                    RisoSectionHeading(text = "Events")
                    events.filter { it.date == day }.forEach { event ->
                        RisoListItem(title = { Text(event.title) }, supporting = { Text(event.time) })
                    }
                }
            },
            // 1. Each pane gets a height to fill, instead of scrolling as a whole.
            scrollPanes = false,
            // 2. The month takes three fifths of the window: of its width beside the events, or of its height
            //    above them.
            primaryPaneFraction = 0.6f,
            // 3. No limit on the width.
            maxContentWidth = Dp.Infinity,
            topBar = { RisoTopBar(title = "Calendar") },
        )
    }
}
```

`RisoLayoutMode.Auto` puts the panes side by side in a wide window, stacks them in a tall one and shows one of them in
a small one, where `activePane` says which. Pass `layoutMode = RisoLayoutMode.Stacked` to keep both on a small screen
too, the month above the events.

With `scrollPanes = false`, anything that scrolls or shares out a height works in a pane, because the pane's height is
bounded. For more than two regions, or regions that aren't panes, lay out a `Column` or a `Row` of your own in one
pane and give each region a `weight`: a `RisoMonthGrid`, a `RisoPagedScroll` for content of yours, a `RisoPagedColumn`
for a long list, or a `RisoSearchPicker`.

```kotlin
RisoScaffold(
    primaryPane = {
        Column(modifier = Modifier.fillMaxSize()) {
            RisoMonthGrid(month = month, modifier = Modifier.weight(3f)) { date -> RisoDayCell(date = date) }
            RisoPagedScroll(modifier = Modifier.weight(2f)) { Agenda(day) }
        }
    },
    scrollPanes = false,
    maxContentWidth = Dp.Infinity,
)
```

A day's content that is taller than its share of the month is cut off at the cell's edge, so show what matters first.

### Upgrading from 0.6.0

- Dedicated page keys now work after touch. Restore volume paging explicitly with
  `RisoTheme(paging = RisoPaging(volumeKeys = true)) { App() }`. Review [key routing](#page-buttons)
  if an alarm or another screen owns these shortcuts. A text field with focus keeps Page Up and Page Down,
  and the volume keys still turn pages behind it when volume paging is on.
- A `RisoTheme` inside another now keeps every group of tokens it isn't given, where it used to go back to the
  defaults. To get a default back, pass it: `RisoTheme(colors = RisoThemeDefaults.colors)`.
- Recompile consumers of `RisoPaging`, `RisoTheme`, `RisoScaffold`, `RisoConfirmationDialog` and `RisoStepper`.
  Their signatures changed. Use named arguments for an existing positional `secondaryPane` or `content`.
  The stepper accepts `enabled` and a composable formatter. Wrap stored functions as
  `valueFormatter = { format(it) }` or use a trailing lambda with `stringResource`.
- Add `Play`, `Pause`, `Stop`, `Share`, `Clock` and `Globe` to exhaustive matches over `RisoGlyphKind`.
  Switches now always have a pill track and circular thumb. `RisoShapes.control` still shapes other controls.
- Existing activity calls to `RisoHideSystemBars()` now take effect. Window colors remain opt-in.
- In an edge-to-edge window, `RisoScaffold` now makes room for the soft keyboard. Remove the old scaffold
  `Modifier.imePadding()` workaround so `Auto` can choose the arrangement before the keyboard shortens the panes.
  Keeping the modifier still applies the keyboard inset once. It also shortens the constraints that `Auto` uses,
  which can change the arrangement. If you use `Modifier.padding(WindowInsets.ime.asPaddingValues())`, remove it
  or consume the inset after it with `Modifier.consumeWindowInsets(WindowInsets.ime)` to prevent double padding.
- Simple searches now ignore accents. For the earlier behavior use
  `matches = { label, query -> label.contains(query, ignoreCase = true) }`.
- Recompile callers of `RisoSearchPicker`, `RisoSelectField` and `RisoPageButtons` against 0.7.0. Their JVM signatures
  changed when the `keys` parameter was added, so rebuild or update any precompiled libraries that call them too.
- If you pass a label function as the last positional argument to `RisoSearchPicker` or `RisoSelectField`, name it
  `optionLabel`. For example, change the final argument `zoneLabel` to `optionLabel = zoneLabel`. Calls that already
  name `optionLabel` or use a trailing lambda still compile. Page keys are on by default.

### Upgrading from 0.5.0

- Rename `RisoGlyphs` to `RisoGlyphKind`. The composable is still `RisoGlyph`.
- Add `Plus`, `Search`, `Settings`, `Calendar`, `Edit`, `Delete` and `Refresh` to any exhaustive `when` over
  `RisoGlyphKind`, and `Stacked` to any over `RisoLayoutMode`.
- `RisoLayoutMode.Auto` now stacks the panes, the primary one above the secondary, in an area that is taller than wide,
  at least 840dp high and at least 480dp wide. It showed one pane there before. To keep one pane, set
  `stackedPaneBreakpoint = Dp.Infinity` in `RisoLayoutTokens`.
- `RisoScaffold` chooses its arrangement from all the room it has, before its bars take theirs, so a bar that appears
  can't change the arrangement. Its bars and docked action are as wide as its panes in every arrangement.
- A vertical swipe on anything that takes `paging`, such as a scaffold's pane, now keeps the page still and turns one
  page when the finger lifts, as `RisoPagedColumn` already did. The content followed the finger before. Pass
  `RisoPaging(swipeMode = RisoPageSwipeMode.FollowFinger)` to keep that, which a top bar that collapses as the content
  scrolls needs.
- Full-width rows keep what they show 8dp (`RisoSpacing.small`) from their edges, where it was 3dp, so the title of
  a selected `RisoListItem` is clear of its outline: `RisoCheckboxRow`, `RisoSwitchRow`, `RisoRadioRow`,
  `RisoActionRow`, `RisoDisclosureRow`, and `RisoListItem` at a side without a control. A row has up to 10dp less
  for its label, so one that only just fit may wrap. Give a heading of your own above such rows 8dp at its sides, or
  use `RisoSectionHeading`.
- Recompile everything that uses Riso. `RisoLayoutTokens` has two new properties and `RisoPaging` has one, and
  `RisoAdaptivePaneLayout`, `RisoScaffold`, `RisoPickerDialog`, `RisoDatePicker`, `RisoListItem` and
  `Modifier.risoVerticalScroll` have new parameters, all with defaults. Pass arguments by name, because some of the new
  parameters come before existing ones.
- Riso now brings in `androidx.activity:activity-compose` 1.13.1, for the picker's Back button.

### Upgrading from 0.4.0

- Raise `minSdk` to 26. The date and time pickers use `java.time`.
- Recompile everything that uses Riso. `RisoTypography`, `RisoSpacing` and several composables have new parameters with
  defaults. Pass arguments by name, because some of the new parameters come before existing ones.
- `RisoDialog` now fits the height of its content. Pass `height = RisoDialogHeight.Fill` to keep the fixed height.
- Add `ArrowBack` and `ArrowForward` to any exhaustive `when` over `RisoGlyphKind`.
- Inside `RisoTheme`, Material 3's `headlineMedium` and `titleMedium` now use Riso's `heading` and `subheading`.
- The cursor in text fields no longer blinks.

The [release notes](https://github.com/hbmartin/Riso-Compose/releases) list what's new in each version.

## Try the component showcase

With JDK 21 and Android SDK 37.1 installed, run this command from the checkout to build the showcase.

```sh
./gradlew :showcase:assembleDebug
```

Copy `showcase/build/outputs/apk/debug/showcase-debug.apk` to your BOOX or other Android device and open it to install.
ADB can install the same APK when the device is connected with USB debugging enabled.

```sh
adb install -r showcase/build/outputs/apk/debug/showcase-debug.apk
```

Open **Riso Compose Showcase** and select a component to try it. **Example: Tabs** combines the settings,
notes editor and shared bars from the [app guide](docs/app-guide.md). **Example: Todos** and **Example: Collection**
show larger apps. Android's Back action returns to the same spot in the catalog. Change Android's theme to see the
showcase in light or dark.

## Principles

- Every state is understandable in black and white. Components draw state with shape, fill and weight, never with an
  accent color.
- Components draw no ripple, elevation, shadow, or authored transition animation, and dialogs open and close without
  the platform's window animation. The text cursor doesn't blink. Keyboard and D-pad focus is a static
  black and white ring inside the control. Outlined controls inset the ring past the outline. Borderless
  controls use square corners. Selection, disclosure and action rows reserve a ring on each horizontal edge, even
  with filling labels. The gap between the mark and the content shrinks only in a row too short for the touch target
  and both rings, to give labels more width there, so start-marked labels in an ordinary column start together.
  Links are at least 48dp wide, and wrap inside the ring when the text fits the available height. Otherwise they use
  the full width.
  Standalone controls give content priority on both axes. Vertical spacing shrinks to fit the content.
  Where space runs out, the ring can overlap the content edge.
  Focus never moves the content. Rectangular clips keep the whole ring visible.
  It is a black band with a thinner white band inside it, at least 2dp and 1dp wide unless a control's outline leaves
  less room, so it stands out on any background of one color, light or dark, whatever the theme's colors. To draw your
  own edge around a borderless control, such as a link, put it on a wrapper with padding outside the control, for
  example `Modifier.border(2.dp, Color.Black).padding(2.dp)`, so the ring sits inside the edge instead of on it. Round
  its corners the same way: clip a wrapper whose padding is at least a third of the clip's corner radius, for example
  `Modifier.clip(CircleShape).padding(12.dp)` around a 48dp link, so the square ring stays whole inside the clip.
- Direct interaction remains intact, including scrolling, text entry, focus, and IME behavior.
- Controls use opaque colors, persistent outlines, and at least 48dp touch targets.
- Scrolling moves by pages, which suit an e-ink display that redraws slowly. See [Paging](#paging).
- Callers own public state. Built-in state is limited to presentational UI state in convenience overloads
  (`RisoExpandableSection`, `RisoSelectField`, and `RisoDatePicker`).

## Theme

```kotlin
RisoTheme(layout = RisoLayoutTokens(checkboxSize = 32.dp, radioButtonSize = 32.dp)) {
    RisoButton(onClick = ::save, emphasis = RisoButtonEmphasis.Strong) {
        Text("Save")
    }
}
```

`RisoColors`, `RisoTypography`, `RisoSpacing`, `RisoBorders`, `RisoShapes`, `RisoLayoutTokens` and `RisoFieldTokens` can
each be replaced independently. `RisoLayoutTokens` sets the size of every control mark: the checkbox, radio button,
switch track and thumb, glyph, disclosure triangle and choice check. The default theme is light. `RisoTheme` also
maps every Material 3 color role onto its colors, so a Material component inside it draws in Riso's colors, and
provides `RisoColors.content` as the content color. `RisoSurface` and `RisoCard` provide their own content color, so
Material 3 `Text` inside them stays legible with custom colors.

Use `RisoTheme(colors = RisoThemeDefaults.darkColors)` for a black background with charcoal surfaces and white text.
Pass `RisoThemeDefaults.systemThemeColors()` as the colors to follow Android's theme.

```kotlin
RisoTheme(colors = RisoThemeDefaults.systemThemeColors()) {
    Text("Uses Android's light or dark theme")
}
```

A `RisoTextField` in error draws a heavier outline and an error glyph, and shows "Invalid input" below the field when
you give no supporting text. A field too narrow for both the glyph and its text hides the glyph. `RisoFieldTokens` turns
the glyph and that fallback text off for the whole theme, and each field's `showErrorGlyph` and `showFallbackError`
override the theme when they aren't `null`. The field announces the error either way.

Call `RisoWindowColors()` inside the app theme to match the window background and system icons to the palette.
Call it separately inside a dialog for that window. `RisoHideSystemBars()` targets the same enclosing
activity or dialog and restores its previous bar visibility and swipe behavior after the last call leaves.

## Components

[See what they look like](docs/components.md).

- Actions: `RisoHoldButton`, `RisoIconLabel`, `RisoButton`, `RisoIconButton`, `RisoFloatingActionButton`, `RisoLink`, `RisoActionRow`, `RisoValueRow`
- Selection: `RisoCheckbox`, `RisoCheckboxRow`, `RisoSwitch`, `RisoSwitchRow`, `RisoRadioButton`, `RisoRadioRow`,
  `RisoRadioGroup`, `RisoOptionGroup`, `RisoChoiceButton`, `RisoToggleButton`, `RisoSegmentedControl`,
  `RisoSelectField`, `RisoSearchPicker`, `RisoRoundToggleButton`
- Forms: `RisoTextField`, `RisoSearchField`, and `RisoSecureTextField` (backed by `TextFieldState`; `RisoTextField`
  also takes a `String` and a callback), `RisoChipField`, `RisoPinField`, `RisoStepper`, `RisoDatePicker`,
  `RisoTimePicker`, `RisoColorChooser`, `RisoNumberEntry`
- Calendars: `RisoMonthGrid`, `RisoDayCell`
- Lists: `RisoPagedColumn`, `RisoListItem`, `RisoSectionHeading`, `RisoPagedScroll`
- Status: `RisoBanner`, `RisoUndoBar`, `RisoEmptyState`, `RisoLoadingState`
- Structure: `RisoSurface`, `RisoCard`, `RisoExpandableSection`, `RisoDisclosure`, `RisoDisclosureRow`
- Glyphs: `RisoGlyph` with `RisoGlyphKind.ArrowUp`, `ArrowDown`, `ArrowBack`, `ArrowForward`, `Close`, `Check`,
  `DisclosureCollapsed`, `DisclosureExpanded`, `Error`, `Ellipsis`, `Plus`, `Search`, `Settings`, `Calendar`, `Edit`,
  `Delete`, `Refresh`, `Play`, `Pause`, `Stop`, `Share`, `Clock`, `Globe`
- Navigation: `RisoTabBar`, `RisoTab`
- Templates: `RisoScaffold`, `RisoTopBar`, `RisoDialog`, `RisoPickerDialog`, `RisoConfirmationDialog`,
  `RisoAdaptivePaneLayout`
- Interaction: `Modifier.risoClickable`, `Modifier.risoFocusRing` and `Modifier.risoFocusRingPadding` for
  [your own controls](#your-own-controls), `RisoPageKeys` for the device's page buttons, `RisoPageButtons` for the
  ones on screen
- Utilities: `Modifier.risoVerticalScroll` for paging content you scroll yourself, `RisoHideSystemBars()` for
  full-screen activities and dialogs, `RisoWindowColors()`, `RisoTextAutoSize`, `RisoPaletteColor.random(except)` for resolving a `RisoColorChoice.Random`,
  `RisoPaletteColor.displayName()` for localized palette color names, `RisoPaletteColor.contentColor` for text and
  marks on a palette color

### Which selection control to use

| To choose | Use |
|---|---|
| Whether a setting is on, right away | `RisoSwitchRow` |
| Whether an item is included or done, or several of a list | `RisoCheckboxRow`, or `RisoCheckbox` in a `RisoListItem` |
| What a screen shows, from two to four short choices | `RisoSegmentedControl` |
| One of a few short choices in a form | `RisoOptionGroup` |
| Any number of a few short choices, such as weekdays | `RisoToggleButton` |
| One of a few choices that need a line each | `RisoRadioGroup` |
| One of many, in one line of a form | `RisoSelectField` |
| One of so many that it has to be searched for, such as a time zone | `RisoSearchPicker` |
| A number in a small range | `RisoStepper` |

The callbacks follow one rule. A control with its own on and off reports `onCheckedChange(Boolean)`. One option of a
set, which only knows it was clicked, reports `onClick()`. A whole set reports `onSelectionChange(option)`. A control
that holds a value names it: `onValueChange`, `onDateChange`, `onTimeChange`. None of them changes until you pass the
new value back.

### More about some components

Pass `onClick` to `RisoCard` to make the whole card actionable. It takes the same composable content slot, adds the
standard touch target and static focus ring, defaults `contentPadding` to at least `RisoTheme.spacing.medium` (unlike
the passive `RisoCard`, which adds no internal padding), and lets the caller own the action and any resulting state
change.

Adaptive templates default to `RisoLayoutMode.Auto` and can be forced to `SinglePane`, `TwoPane` or `Stacked`. `Auto`
stacks the panes, the primary one on top, in an area that is taller than wide and at least
`RisoLayoutTokens.stackedPaneBreakpoint` high. It puts them side by side in an area at least `twoPaneBreakpoint` wide,
and shows one pane anywhere else. Callers own the active pane and all navigation state. A pane hidden in single-pane
mode keeps only its `rememberSaveable` state, such as the scaffold's scroll position, so hoist anything else it must
keep. Changing between side by side and stacked keeps all of a pane's state, and its focus.

`primaryPaneFraction` is the primary pane's share of the width side by side, or of the height when stacked. A pane
with the full width to itself, alone or stacked, is centered and stops at `RisoLayoutTokens.singlePaneMaxWidth`. Pass
`maxContentWidth` for another limit, or `Dp.Infinity` to fill the window. `Auto` chooses from that limit where the
window is wider, so panes you hold to a narrow width aren't put side by side.

```kotlin
// A list that takes two fifths of a window, which a month or a map fills beside it or below it.
RisoScaffold(
    primaryPane = { Agenda() },
    secondaryPane = { Month() },
    primaryPaneFraction = 0.4f,
    maxContentWidth = Dp.Infinity,
    scrollPanes = false,
)
```

`RisoScaffold` docks its action at the bottom end, below the panes, so pane content never sits underneath it. Each
pane stacks its children with `RisoTheme.spacing.extraLarge` (32dp by default) between them, so wrap children in a
`Column` of your own for tighter groups. `topBar` and `bottomBar` take space of their own too, so turning a page
redraws only the pane. It scrolls each pane by default; pass `scrollPanes = false` when a pane scrolls itself, for
example with a `RisoPagedColumn`. Paging, page buttons and pane scrolling are independent settings:

```kotlin
// Page keys and snapping, without the page buttons.
RisoScaffold(primaryPane = { Settings() }, pageButtons = false)

// Compose's standard keys and flings. The page buttons still appear, and each moves one page without snapping.
RisoScaffold(primaryPane = { Settings() }, paging = RisoPaging.Disabled)

// The pane scrolls itself, so the scaffold's paging and pageButtons have no effect.
RisoScaffold(
    primaryPane = { RisoPagedColumn(items = rows, itemKey = { it.id }) { row -> RowItem(row) } },
    scrollPanes = false,
)
```

Pass both `pageButtons = false` and `paging = RisoPaging.Disabled` for plain Compose scrolling (still without
overscroll). To keep paging in a pane you scroll yourself, use [`Modifier.risoVerticalScroll`](#paging).

Give an edge-to-edge activity `android:windowSoftInputMode="adjustResize"` so the scaffold receives the keyboard inset.
When the scaffold handles the inset, `Auto` chooses the pane arrangement before the keyboard reduces the available
height. An ancestor that makes room for the keyboard can still change the constraints that `Auto` sees.

When space above the keyboard is tight, the scaffold gives the focused editor, bar, docked action or page buttons
first claim on the available height. It fits the full focused Riso field in a pane when there is room for all of
it, and an editing pane can omit its page buttons to make that room. A field too tall to fit gets the usual editing
height, limited by the available space. With `scrollPanes = false`, the scaffold can give a pane-sized field the
usual editing height when it sees that the field fits in the pane that remains after making room for the bars, the
padding and the gaps. A field that stays taller than that pane keeps priority when its full height fits above the
keyboard. The top bar, docked action and bottom bar keep their
places in that order while each fits. A pane without focus can use up to one touch target of the space left by those controls before the
scaffold adds vertical padding and gaps. Stacked panes use it only when it gives the larger one a touch target.
Dismiss the keyboard to restore controls that were set aside.

Use `RisoActionRow` for a row that opens a dialog or another screen, such as a `RisoPickerDialog`. It shows an ellipsis
and is announced as a button. A `RisoDisclosureRow` tells accessibility services that it expands in place, so keep it
for content that opens below the row. Pass `markPosition = RisoMarkPosition.End` to put the ellipsis at the row's far
end. The default, `Start`, lines labels up with checkbox and radio rows.

```kotlin
RisoActionRow(onClick = { showPatterns = true }) {
    Text("Pattern: ${pattern.name}")
}
```

`RisoValueRow` is an action row for a setting: its name, and the value it has now at the row's far end. When the two
don't fit on one line, the value goes below the name, so neither is cut short. `RisoSectionHeading` names a group of
rows and is announced as a heading. It starts where the rows below it start, 8dp from the edge.

```kotlin
RisoSectionHeading(text = "Calendar")
RisoValueRow(label = "Week starts on", value = weekStart.name, onClick = { showWeekStarts = true })
```

Pass `selected = true` to the `RisoListItem` that the rest of the screen is about, such as the note a second pane
shows. It gets a strong outline and a bold title, and takes no more room than before. The focus ring of a selected
item shows inside the outline.

Use `RisoDialog` for custom titles, scrolling footers or other controls. Back, Escape and outside taps request
dismissal. The caller controls visibility and scrolling. The surface fills the theme's dialog width within its cap and,
by default (`RisoDialogHeight.FitContent`), hugs its content vertically up to `RisoLayoutTokens.dialogHeightFraction`.
Because the content slot receives a finite maximum height, a scrollable `Column`, `Modifier.risoVerticalScroll` or
`LazyColumn` fits short content and scrolls inside the frame once it reaches the cap. Pass `height = RisoDialogHeight.Fill` to keep
0.4.0's fixed height—for example, when a weighted list should fill the dialog above a pinned footer.

```kotlin
RisoDialog(onDismissRequest = onDismiss) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .risoVerticalScroll(rememberScrollState())
            .padding(RisoTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.medium),
    ) {
        Text("Delete note?", style = RisoTheme.typography.title)
        Text("This can't be undone.")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small, Alignment.End),
        ) {
            RisoButton(onClick = onDismiss) { Text("Keep") }
            RisoButton(onClick = onDelete, emphasis = RisoButtonEmphasis.Strong) { Text("Delete") }
        }
    }
}
```

`RisoPickerDialog` renders a localized title and up to three `RisoPickerAction` buttons. An auxiliary one, such as
"Clear", comes first, then dismiss, then the emphasized confirm button. The buttons stack when their labels need
more room. A button calls its own callback. Back and outside taps call `onDismissRequest`. In every case the caller
decides when to close the picker.

A picker that was opened from another one takes `onBack`. It shows a Back button before the title, and the system's
Back and the Escape key call `onBack` in place of `onDismissRequest`, so going back from a list of time zones doesn't
close the editor under it. Change the one picker's title and panes for the second page, and its window stays open:

```kotlin
RisoPickerDialog(
    onDismissRequest = onCancel,
    title = if (isChoosingZone) "Time zone" else "Edit event",
    primaryPane = { if (isChoosingZone) ZoneList() else EventForm(onChooseZone = { isChoosingZone = true }) },
    onBack = if (isChoosingZone) { { isChoosingZone = false } } else null,
)
```

The picker fixes the pane area's height and passes bounded constraints to each pane, so don't give a pane an
explicit height of its own. Give it its own scrolling content: `RisoPagedColumn` for a list, or
`Modifier.risoVerticalScroll` for a form. `RisoDatePicker` and `RisoTimePicker` scroll on their own. The picker's
`paging` covers only its body. The picker reserves at least one touch target of height for the panes, or
`minimumPaneHeight` if that's more. If the title, panes, buttons and padding exceed the available height, the whole
body scrolls so every section is reachable. `Auto` uses the available pane area.

```kotlin
RisoPickerDialog(
    onDismissRequest = onCancel,
    title = "Calendars",
    primaryPane = {
        RisoPagedColumn(items = calendars, itemKey = { it.id }) { calendar ->
            RisoCheckboxRow(
                checked = calendar.id in draft,
                onCheckedChange = { checked -> setSelected(calendar.id, checked) },
            ) { Text(calendar.name) }
        }
    },
    dismiss = RisoPickerAction("Cancel", onCancel),
    confirm = RisoPickerAction("Done", onConfirm, enabled = draft.isNotEmpty()),
    minimumPaneHeight = 144.dp,
)
```

To migrate, pass the title string directly and replace `dismissButton` and `confirmButton` lambdas with
`dismiss` and `confirm` values. Omit an action to hide it. Use `RisoDialog` for arbitrary footer content.

`RisoConfirmationDialog` handles the common two-action confirmation with tight vertical wrapping for short messages,
bounded paged scrolling for multi-page explanations, and cancel-then-confirm actions that stack on narrow widths.
Initial keyboard focus starts on dismissal (without stealing accessibility focus from the title in touch mode), and
Back, outside taps, or Enter without explicit confirm focus never confirm:

```kotlin
val target = pendingRemoval
if (target != null) {
    RisoConfirmationDialog(
        title = stringResource(R.string.remove_title),
        message = stringResource(R.string.remove_message, target.title),
        confirm = RisoPickerAction(
            label = stringResource(R.string.remove),
            onClick = { requestRemoval(target.id) },
            enabled = canRemove(target.id),
        ),
        dismissLabel = stringResource(R.string.keep_article),
        onDismissRequest = { cancelRemoval() },
    )
}
```

`RisoSearchField` wraps `RisoTextField` for single-line search queries with `ImeAction.Search`, deterministic Enter
submission, a trailing clear button shown only while text is nonempty, and reserved side-by-side space (stacking the
clear button below on unusually narrow widths). `onClear` requests clearing: clear the caller-owned `TextFieldState`
(for example with `androidx.compose.foundation.text.input.clearText`) and update the applied query together:

```kotlin
val input = rememberTextFieldState()
val results = rememberRisoPagedListState()
RisoSearchField(
    state = input,
    label = stringResource(R.string.search_articles),
    onSearch = { query ->
        applyQuery(query)
        results.showItem(0)
    },
    onClear = {
        input.clearText()
        applyQuery("")
        results.showItem(0)
    },
)
```

For live filtering, observe one stream of distinct `input.text` values and treat `onSearch` as an explicit secondary
action rather than running the same query twice.

`RisoTextField` also takes the text as a `String`, for a screen that holds its form in one state object. That
overload always shows the value you pass: an edit that `onValueChange` doesn't answer with the new text is taken back.
Set the value inside `onValueChange`, in Compose state or in a `MutableStateFlow` you collect on the main thread. A
value that arrives later, from a database or through a flow that changes threads, loses what was typed in the meantime,
so use the `TextFieldState` overload with a holder like that.

```kotlin
RisoTextField(value = event.title, onValueChange = { title -> event = event.copy(title = title) }, label = "Title")
```

`RisoChipField` is a text field for a list of entries, such as the guests of an event. The entries stand above the
field as chips, and a click on a chip removes its entry. The keyboard's action button and Enter call `onAdd` with the
text: add the entry and clear the field there, or leave the text and set `isError`. Suggestions stand below the field,
each a button that adds one. Pass `keyboardOptions` for another keyboard, such as the one for an email address.

```kotlin
val address = rememberTextFieldState()
RisoChipField(
    entries = guests,
    onAdd = { text ->
        guests += text.trim()
        address.clearText()
    },
    onRemove = { guests -= it },
    state = address,
    label = "Guests",
    suggestions = recentGuests - guests.toSet(),
    onSuggestionClick = { guests += it },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
) { it }
```

`RisoSearchPicker` is a search field above a paged list of options, for a choice among too many to page through.
It fills its space, so give it a bounded height: a pane of a `RisoPickerDialog`, or a `RisoScaffold` with
`scrollPanes = false`. It keeps the query and shows the options whose label contains it. A new query returns the list
to its first page, and the list opens on the page of the selected option.

```kotlin
RisoSearchPicker(
    options = zones,
    selected = zone,
    onSelectionChange = { zone = it },
    label = "Search time zones",
) { it.id }
```

The default matcher trims the query and ignores case and accents. “sao” finds “São Paulo”.
Supply `matches` to compare the original label with the trimmed query. For a large dataset or custom ranking,
use the overload taking a `TextFieldState` and the already filtered options.

The editor keeps its keys. Set `keys = false` to disable hardware paging for the list, or switch it off
for an entire screen in the theme. When the picker's page buttons don't fit, the Up and Down arrow
keys can move focus directly to a result on the previous or next page with either `keys` setting.
If Up or Down would turn the page, use Left from the first visible result to reach controls above the list, or Right
from the last to reach controls below it. A control on the side takes focus first. Left and Right swap roles in
right-to-left layouts.

`RisoToggleButton` is a button that stays on, for a row of choices that can each be on: the days an alarm repeats.
It is always as wide as its checked form, so checking one moves none of the others.

`RisoDatePicker` and `RisoTimePicker` follow the device locale for names, numerals, first day of the week
(overridable via `firstDayOfWeek`), and 12/24-hour formatting (overridable via `is24Hour`). Both keep caller-owned
values and work cleanly with draft state inside `RisoPickerDialog`; see
[`TodosExample.kt`](showcase/src/main/kotlin/me/haroldmartin/riso/showcase/TodosExample.kt) for a complete working
due-date dialog.

`RisoMonthGrid` lays out a month for a calendar of your own: seven equal columns and always six weeks, with optional
weekday names, week numbers and the days of the months around it. It places the days and you draw them, usually with
`RisoDayCell`, which puts your content below the day's number and writes an `adjacent` day's number in gray. With a fixed height the weeks share it, so a month
fills a window. Otherwise each week is as tall as its tallest day.

```kotlin
RisoMonthGrid(month = month, modifier = Modifier.fillMaxSize(), showWeekNumbers = true) { day ->
    RisoDayCell(date = day, onClick = { onDayClick(day) }, selected = day == selectedDay, today = day == today) {
        events(day).forEach { event -> Text(text = event.title, softWrap = false, maxLines = 1) }
    }
}
```

`RisoColorChooser` scrolls when it gets less height than its rows need, so every choice stays reachable at large text
sizes. `RisoOptionGroup` does the same. The chooser needs a color display: several palette colors look alike in
grayscale, so on a monochrome e-ink display only the spoken names tell them apart.

## Paging

An e-ink display redraws slowly and ghosts during continuous scrolling, so Riso's scrolling containers move by pages:
the scaffold's panes, the picker body, `RisoColorChooser`, `RisoOptionGroup` and the date and time pickers. Each takes
a `paging` parameter. For a list, see [Lists](#lists).

- Page Up and Page Down move one page, including after a tap. Volume keys require explicit opt-in.
- By default (`RisoPageSwipeMode.OnRelease`), a vertical swipe keeps the page still and turns one page on release,
  avoiding mid-drag redraws. Pass `RisoPaging(swipeMode = RisoPageSwipeMode.FollowFinger)` to follow the finger and
  settle instantly on the nearest page (or the next page on a fast fling), or `RisoPageSwipeMode.PassThrough` to leave
  vertical swipes to the surrounding UI.
- With `OnRelease`, nested scroll parents only get a pull that has no page to turn to. That's enough for pull to
  refresh, but a top bar that collapses as the content scrolls needs `FollowFinger`.
- A page is the visible height less an overlap, one body line by default, so the last line of one page is the first
  of the next.
- The scaffold shows previous and next page buttons at the bottom end of a pane when the pane is tall enough to keep at
  least one touch target of content above them and wide enough to fit them. When it has room, the pane reserves space
  for the buttons so content doesn't move when they appear, and shows them while its content overflows that remaining
  space. Pass `pageButtons = false` to leave them out (independently of `paging = RisoPaging.Disabled`). With
  `RisoPaging.Disabled` they still appear, and each moves exactly one page without snapping.

```kotlin
RisoScaffold(
    primaryPane = { Article() },
    paging = RisoTheme.paging.copy(overlap = 48.dp),
)

RisoOptionGroup(options, selected, onSelectionChange, paging = RisoPaging.Disabled, optionLabel = { it.name })
```

To page content you scroll yourself, such as a form in a picker pane or a scaffold pane with `scrollPanes = false`,
use `Modifier.risoVerticalScroll` in place of `verticalScroll`. Like `verticalScroll`, it requires a bounded height:
pass `scrollPanes = false` in `RisoScaffold`, or give a nested scroll an explicit bounded height. It takes the same
`paging` settings and draws no overscroll effect. Inside another paged scroll, a paging key that can't move the inner
content moves the enclosing one.

```kotlin
Column(Modifier.fillMaxSize().risoVerticalScroll(rememberScrollState())) {
    patterns.forEach { pattern ->
        RisoChoiceButton(selected = pattern == selected, onClick = { onSelect(pattern) }) { Text(pattern.name) }
    }
}
```

`RisoPagedScroll` is that column with the scaffold's page buttons at its bottom end, for a region of a screen you lay
out yourself. Give it, or the modifier, a `RisoPageState` to read the page and to turn pages from elsewhere.
`RisoPageButtons` puts the same two buttons wherever you want them, for any pager:

```kotlin
val pageState = rememberRisoPageState()
RisoPagedScroll(modifier = Modifier.weight(1f), state = pageState, pageButtons = false) { Agenda() }
Row(verticalAlignment = Alignment.CenterVertically) {
    pageState.page?.let { page -> Text("Page ${page.number} of ${page.total}") }
    RisoPageButtons(pager = pageState)
}
```

### Lists

A `LazyColumn` keeps Compose's standard scrolling. `RisoPagedColumn` is a lazy list that pages: it shows as many whole
rows as fit, and turning the page replaces them all.

- It composes and measures only the page it shows and the one it turns to, so thousands of rows of different heights
  are fine.
- Rows added or removed above the page don't move it. When the row at its top goes away, the next one takes its place.
  To go to a row you've just added, call `showItem(index)`.
- `RisoPagedListState` reports the rows on the page rather than a page number, which a list of uneven rows would have to
  measure entirely to know: `state.position?.run { "${firstIndex + 1}–${lastIndex + 1} of $itemCount" }`.
- Swiping sideways on a row is up to you. The list only takes vertical drags.

### Page buttons

A single list or scroll handles Page Up and Page Down after a tap without registration.
Focused controls get the first chance. A text field with focus keeps Page Up and Page Down, and the volume keys
still turn pages. With two visible panes, the fallback is `activePane`. Override it with `pageKeyPane` without
changing which pane appears on a narrow display. The other pane gets the keys only while that pane has nothing
to page. A list inside a scrolling pane or dialog pages first, then the scroll around it. A fresh press at an
edge passes through. When you hold Page Up or Page Down, the pager that first turned handles the repeats until
you release the key, even after it reaches its last page.

```kotlin
RisoTheme(paging = RisoPaging(keys = hardwarePaging, volumeKeys = useVolume)) {
    RisoScaffold(
        primaryPane = { Article() },
        paging = RisoTheme.paging.copy(overlap = 48.dp),
    )
}
```

Nested themes and controls inherit supported settings. An explicit `RisoPaging` replaces all settings.
A standalone `keys` argument changes only that flag. The volume buttons control volume unless both
`keys` and `volumeKeys` are enabled. With `keys = false` a confirmation dialog remains readable using
arrow keys and Tab. Standard Compose focus movement or continuous scrolling can still use Page Up and Down.

If several independent lists can page, the automatic fallback leaves the key alone. A list that doesn't take
the key doesn't count: one with `keys = false`, or one without volume paging when the key is a volume key.
Use `RisoPageKeys(pager = chosen)` to select one. Any explicit registration in a window,
even a disabled one, suppresses automatic handling of unclaimed presses there. The most recently enabled
registration that can turn wins. Disable focused handling as well when reserving shortcuts for an app.
A claimed press keeps its release even after settings change. A dialog routes only within its own window.
On Android 8, use a `ComponentActivity` host for unhandled keys.

## Your own controls

`Modifier.risoClickable` gives a control of your own Riso's behavior: no ripple, and a static focus ring inside its
bounds. Apply it before any `clip`, which would shrink the touch target. With an outline, pass its shape so the ring
sits inside it. Without one, make room for the ring with `risoFocusRingPadding`.

```kotlin
val shape = RisoTheme.shapes.control
Box(
    Modifier
        .risoClickable(role = Role.Button, outline = shape, onClick = onClick)
        .border(RisoTheme.borders.standard, RisoTheme.colors.outline, shape)
        .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
)
```

Use `Modifier.risoFocusRing` for a control that handles its own input, for example with `draggable`.

The vocabulary used throughout the API is defined in [GLOSSARY.md](GLOSSARY.md). API docs for the latest release
are published at <https://hbmartin.github.io/Riso-Compose/>.

## License

[GNU General Public License v3.0](LICENSE). An app that ships Riso is distributed under the GPL-3.0's terms.
