# Riso Compose

Riso is a Jetpack Compose design system for e-ink displays. It is vendor-neutral and has no device SDK dependencies.

## Install

```kotlin
dependencies {
    implementation("me.haroldmartin:riso-compose:0.2.0")
}
```

Riso exposes Compose UI, Foundation and Material 3 as API dependencies. It requires `compileSdk` 37.1 or later and
`minSdk` 24 or later, the minimum its Compose dependencies declare.

## Principles

- Every state is understandable in black and white. Components draw state with shape, fill and weight, never with an
  accent color.
- Components draw no ripple, elevation, shadow, or authored transition animation, and dialogs open and close without
  the platform's window animation. Keyboard and D-pad focus is a static
  black and white ring inside the control. Outlined controls inset the ring past the outline. Borderless
  controls use square corners. Selection and disclosure rows reserve a ring on each horizontal edge, even
  with filling labels. The gap after the mark shrinks only in a row too short for the touch target and both rings,
  to give labels more width there, so labels in an ordinary column start together.
  Links are at least 48dp wide, and wrap inside the ring when the text fits the available height. Otherwise they use
  the full width.
  Standalone controls give content priority on both axes. Vertical spacing shrinks to fit the content.
  Where space runs out, the ring can overlap the content edge.
  Focus never moves the content. Rectangular clips keep the whole ring visible.
  It is a black band with a thinner white band inside it, at least 2dp and 1dp wide, so it stands out on any
  background of one color, light or dark, whatever the theme's colors. To draw your own edge around a borderless
  control, such as a link, put it on a wrapper with padding outside the control, for example
  `Modifier.border(2.dp, Color.Black).padding(2.dp)`, so the ring sits inside the edge instead of on it. Round its
  corners the same way: clip a wrapper whose padding is at least a third of the clip's corner radius, for example
  `Modifier.clip(CircleShape).padding(12.dp)` around a 48dp link, so the square ring stays whole inside the clip.
- Direct interaction remains intact, including scrolling, text entry, focus, and IME behavior.
- Controls use opaque colors, persistent outlines, and at least 48dp touch targets.
- Scrolling moves by pages, which suit an e-ink display that redraws slowly. See [Paging](#paging).
- Callers own public state. Built-in state is limited to presentational disclosure.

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
switch track and thumb, glyph, disclosure triangle and choice check. The default theme is light-only. `RisoTheme` also
maps every Material 3 color role onto its colors, so a Material component inside it draws in Riso's colors, and
provides `RisoColors.content` as the content color. `RisoSurface` and `RisoCard` provide their own content color, so
Material 3 `Text` inside them stays legible with custom colors.

A `RisoTextField` in error draws a heavier outline and an error glyph, and shows "Invalid input" below the field when
you give no supporting text. `RisoFieldTokens` turns the glyph and that fallback text off for the whole theme, and each
field's `showErrorGlyph` and `showFallbackError` override the theme when they aren't `null`. The field announces the
error either way.

## Components

- Actions: `RisoButton`, `RisoIconButton`, `RisoFloatingActionButton`, `RisoLink`
- Selection: `RisoCheckboxRow`, `RisoSwitchRow`, `RisoRadioGroup`, `RisoOptionGroup`, `RisoChoiceButton`
- Forms: `RisoTextField` (backed by `TextFieldState`), `RisoStepper`, `RisoColorChooser`
- Structure: `RisoSurface`, `RisoCard`, `RisoExpandableSection`, `RisoDisclosureRow`
- Glyphs: `RisoGlyph` with `RisoGlyphs.ArrowUp`, `ArrowDown`, `Close`, `Check`, `DisclosureCollapsed`,
  `DisclosureExpanded`, `Error`
- Templates: `RisoScaffold`, `RisoDialog`, `RisoPickerDialog`, `RisoAdaptivePaneLayout`
- Utilities: `RisoHideSystemBars()` for full-screen dialogs, `RisoPaletteColor.random(except)` for resolving a
  `RisoColorChoice.Random`

Adaptive templates default to `RisoLayoutMode.Auto` and can be forced to `SinglePane` or `TwoPane`. Callers own the
active pane and all navigation state. A pane hidden in single-pane mode keeps only its `rememberSaveable` state, such as
the scaffold's scroll position, so hoist anything else it must keep.

`RisoScaffold` docks its action at the bottom end, below the panes, so pane content never sits underneath it. Each
pane stacks its children with `RisoTheme.spacing.extraLarge` (32dp by default) between them, so wrap children in a
`Column` of your own for tighter groups. It scrolls each pane by default; pass `scrollPanes = false` when a pane scrolls
itself, for example with a `LazyColumn`.

Use `RisoDialog` for custom titles, scrolling footers or other controls. Back and outside taps request
dismissal. The caller controls visibility. The surface provides a finite area within the theme's window
fractions and width cap. Supply your own padding and scroll containers. A weighted list can scroll while
a custom footer stays in place.

```kotlin
RisoDialog(onDismissRequest = onDismiss) {
    Column(Modifier.fillMaxSize().padding(RisoTheme.spacing.medium)) {
        LazyColumn(Modifier.weight(1f)) {
            items(100) { index -> Text("Item $index") }
        }
        RisoLink("Close", onClick = onDismiss)
    }
}
```

`RisoPickerDialog` renders a localized title and up to two `RisoPickerAction` buttons. Dismiss comes
first, then the emphasized confirm button. The buttons stack when their labels need more room. A button
calls its own callback. Back and outside taps call `onDismissRequest`. In every case the caller decides
when to close the picker.

Give each pane its own scrolling content, such as a lazy list or a scrolling form. The picker reserves at
least one touch target of height for the panes. If the title, panes, buttons and padding exceed the
available height, the whole body scrolls so every section is reachable. `Auto` uses the available pane area.

```kotlin
RisoPickerDialog(
    onDismissRequest = onCancel,
    title = "Calendars",
    primaryPane = {
        LazyColumn {
            items(calendars, key = { it.id }) { calendar ->
                RisoCheckboxRow(
                    checked = calendar.id in draft,
                    onCheckedChange = { checked -> setSelected(calendar.id, checked) },
                ) { Text(calendar.name) }
            }
        }
    },
    dismiss = RisoPickerAction("Cancel", onCancel),
    confirm = RisoPickerAction("Done", onConfirm, enabled = draft.isNotEmpty()),
)
```

To migrate, pass the title string directly and replace `dismissButton` and `confirmButton` lambdas with
`dismiss` and `confirm` values. Omit an action to hide it. Use `RisoDialog` for arbitrary footer content.

`RisoColorChooser` scrolls when it gets less height than its rows need, so every choice stays reachable at large text
sizes. `RisoOptionGroup` does the same. The chooser needs a color display: several palette colors look alike in
grayscale, so on a monochrome e-ink display only the spoken names tell them apart.

## Paging

An e-ink display redraws slowly and ghosts during continuous scrolling, so Riso's scrolling containers move by pages:
the scaffold's panes, the picker body, `RisoColorChooser` and `RisoOptionGroup`. Each takes a `paging` parameter.

- Page Up and Page Down, and the volume keys, move one page while focus is inside. A volume key goes to the system as
  usual when the content can't move that way.
- A fling or drag settles on the nearest page, or on the next page in the direction of a fast fling, without animating.
- A page is the visible height less an overlap, one body line by default, so the last line of one page is the first
  of the next.
- The scaffold shows previous and next page buttons at the bottom end of a pane when the pane is tall enough to keep at
  least one touch target of content above them and wide enough to fit them. When it has room, the pane reserves space
  for the buttons so content doesn't move when they appear, and shows them while its content overflows that remaining
  space. Pass `pageButtons = false` to leave them out (independently of `paging = RisoPaging.Disabled`).

```kotlin
RisoScaffold(
    primaryPane = { Article() },
    paging = RisoPaging(overlap = 48.dp),
)

RisoOptionGroup(options, selected, onSelectionChange, paging = RisoPaging.Disabled, optionLabel = { it.name })
```

The vocabulary used throughout the API is defined in [GLOSSARY.md](GLOSSARY.md). API docs for the latest release
are published at <https://hbmartin.github.io/Riso-Compose/>.

## License

[GNU General Public License v3.0](LICENSE). An app that ships Riso is distributed under the GPL-3.0's terms.
