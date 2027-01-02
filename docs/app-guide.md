# Building an e-ink app

Use the [API index](api.md) to search Kotlin signatures and the [gallery](components.md) to see the controls.
The same index lives at `docs/api.md` in the library's sources JAR. For an installed dependency, that copy
describes exactly the version you compiled against.

## Start with a screen

All three examples run in the showcase under **Example: Tabs**. They share one navigation owner.

- [Settings](../showcase/src/main/kotlin/me/haroldmartin/riso/showcase/SettingsExample.kt) disables controls together
  and formats minutes with a [string resource](../showcase/src/main/res/values/strings.xml).
- [List and editor](../showcase/src/main/kotlin/me/haroldmartin/riso/showcase/ListEditorExample.kt) keeps the selection
  and data outside the panes. Opening a note selects the editor on a phone. When both panes fit, the list handles
  page keys after touch. A focused editor keeps its own keys.
- [Tabbed app](../showcase/src/main/kotlin/me/haroldmartin/riso/showcase/TabbedExample.kt) wraps the screens in shared
  bars, consumes safe drawing insets once and saves each tab's state. Remove the reminder to see Undo above the tabs.

For larger examples, [Todos](../showcase/src/main/kotlin/me/haroldmartin/riso/showcase/TodosExample.kt) adds validation,
dates and undo. [Collection](../showcase/src/main/kotlin/me/haroldmartin/riso/showcase/CollectionScreen.kt) shows
filtering, switching the paging target, a reader and modal dialogs.

## Decide who owns what

Keep persistent state, navigation and callbacks in your app. Let the library handle layout, focus rings and static
feedback. Give each pager its own state and each list row a stable key. Use a bounded area for a paged list.
Inside a scaffold, set `scrollPanes = false` when the child controls its own paging.

| Need | Start with |
| --- | --- |
| Open a screen or show a setting's current value | `RisoActionRow` for navigation, `RisoValueRow` for a visible value |
| Display a message or offer a reversal | `RisoBanner` for a message or retry, `RisoUndoBar` for undo |
| Change destinations or a filter | `RisoTabBar` for destinations, `RisoSegmentedControl` for a local choice |
| Select several short options | `RisoRoundToggleButton` with a full name for each option. Wrap when targets run out of room |
| Enter a number or a secret | `RisoNumberEntry` for quantities, `RisoPinField` for a PIN |
| Prevent accidental touches | `RisoHoldButton` for touch holds. Use `RisoConfirmationDialog` if every user must confirm |

### Page and volume keys

```kotlin
RisoTheme(paging = RisoPaging(keys = hardwarePaging, volumeKeys = volumePaging)) {
    RisoWindowColors()
    RisoScaffold(
        primaryPane = { Reader() },
        paging = RisoTheme.paging.copy(overlap = 48.dp),
    )
}
```

Dedicated keys work after a tap. Volume buttons require both flags. To reserve shortcuts on an alarm screen,
provide a nested theme with `paging = RisoTheme.paging.copy(keys = false)`. It keeps the colors and the other
tokens of the theme around it. A new `RisoPaging(overlap = 48.dp)` would enable dedicated keys again. Controls accepting just `keys` inherit the other supported settings.
Use [explicit routing](../README.md#page-buttons) for multiple unrelated lists. A disabled explicit handler still
suppresses the automatic fallback in that window.

### Windows and adaptive bars

Place `RisoHideSystemBars()` inside a full-screen page. A call inside a dialog affects that dialog only.
`RisoWindowColors()` is optional. The theme itself never changes Android window settings.

Give an edge-to-edge activity `android:windowSoftInputMode="adjustResize"`. Let `RisoScaffold` apply the keyboard inset
so `Auto` chooses its arrangement before the keyboard shortens the panes. An outer `imePadding()` or
`safeDrawingPadding()` can shorten the constraints used to choose the arrangement.

In a short window, a focused editor, bar, docked action or page button gets priority within the available height.
The scaffold fits the full focused Riso field in a pane when there is room for all of it. A field too tall to fit
gets the usual editing height, limited by the available space. With `scrollPanes = false`, the scaffold can give a
pane-sized field the same editing height when it sees that the field fits in the pane that remains after making room
for the bars, the padding and the gaps. A field that stays taller than that pane keeps priority when its full height
fits above the keyboard. If a search field in a bar has
focus, the scaffold gives the results pane up to one touch target of the space left by the controls before
adding vertical padding and gaps. Stacked panes get that space only when it gives the larger one a touch target.
Dismiss the keyboard to reach any bar or docked action that was set aside.

A bar and its panes can read `LocalRisoPaneArrangement.current`. For example, hide a top bar only when
`activePane == RisoPane.Secondary && LocalRisoPaneArrangement.current == RisoPaneArrangement.Single`.
To disable stacking, use `RisoTheme(layout = RisoTheme.layout.copy(stackedPaneBreakpoint = Dp.Infinity))`.
At the default thresholds 900 × 1000 dp of usable space then gives side-by-side panes and 700 × 1000 dp gives
one pane. Screen padding and a content width cap can change that result.

Keep tab labels short and localized. Icons should inherit `LocalContentColor.current`. Riso keeps equal widths
and tries labels beside icons, below them, then icons alone. Each tab still announces its label.

### Localized text and numbers

```kotlin
Text(
    text = time,
    style = RisoTheme.typography.heading.copy(lineHeight = TextUnit.Unspecified),
    maxLines = 1,
    softWrap = false,
    autoSize = RisoTextAutoSize(16.sp, 96.sp),
)
Text(
    text = heading,
    style = RisoTheme.typography.heading.copy(lineHeight = 1.2.em),
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    autoSize = RisoTextAutoSize(14.sp, 32.sp),
)
```

The policy checks whole lines at natural breaks. At the minimum, `Text` decides how to handle overflow.
For search, the simple picker matches “sao” to “São Paulo”. Supply `matches` for language-specific distinctions
or pass results to the stateful overload when your app owns filtering.

Keep the number entry's editable string with `rememberSaveable`. It uses a period internally so temporary input
like `-0.` survives locale changes. The pad and display use the locale's decimal separator. Apply units in
`valueFormatter` and process the validated `BigDecimal` in `onSubmit`. Typing does not open the system keyboard.
