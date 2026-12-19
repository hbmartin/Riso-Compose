# Riso Compose

Riso is a Jetpack Compose design system for e-ink displays. It is vendor-neutral and has no device SDK dependencies.

## Install

```kotlin
dependencies {
    implementation("me.haroldmartin:riso-compose:0.1.0")
}
```

Snapshots of `main` are published to Maven Central's snapshot repository:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        maven("https://central.sonatype.com/repository/maven-snapshots/") {
            mavenContent {
                snapshotsOnly()
                includeGroup("me.haroldmartin")
            }
        }
    }
}

// build.gradle.kts
dependencies {
    implementation("me.haroldmartin:riso-compose:0.1.0-SNAPSHOT")
}
```

Riso exposes Compose UI, Foundation and Material 3 as API dependencies. It requires `compileSdk` 37.1 or later and
`minSdk` 24 or later, the minimum its Compose dependencies declare.

## Principles

- Every state is understandable in black and white. An optional accent reinforces selection but never carries meaning
  on its own.
- Components draw no ripple, elevation, shadow, or authored transition animation. Keyboard and D-pad focus is a static
  focus ring drawn inside the control: inset from an outlined control's edge, so it stays distinct from the strong
  outline that marks selection and emphasis, and along the edge of borderless rows and links, which keep room for it
  inside their touch area. There it has square corners, whatever the theme's shapes, so it never covers their content.
  When a caller's size leaves a borderless control's content too little room for both, the content keeps its room and
  the ring may overlap its edge while focused. Content that can't report its size in advance, such as a lazy list, keeps
  the whole room. Because it never leaves the control's bounds, cards and other rectangular clipping containers can't
  hide it. It is a black band with a thinner white band inside it, at least 2dp and 1dp wide, so it stands out on any
  background of one color, light or dark, whatever the theme's colors. To draw your own edge around a borderless
  control, such as a link, put it on a wrapper with padding outside the control, for example
  `Modifier.border(2.dp, Color.Black).padding(2.dp)`, so the ring sits inside the edge instead of on it. Round its
  corners the same way: clip a wrapper whose padding is at least a third of the clip's corner radius, for example
  `Modifier.clip(CircleShape).padding(12.dp)` around a 48dp link, so the square ring stays whole inside the clip.
- Direct interaction remains intact, including scrolling, text entry, focus, and IME behavior.
- Controls use opaque colors, persistent outlines, and at least 48dp touch targets.
- Callers own public state. Built-in state is limited to presentational disclosure.

## Theme

```kotlin
RisoTheme(accent = Color(0xFF546E7A)) {
    RisoButton(onClick = ::save, emphasis = RisoButtonEmphasis.Strong) {
        Text("Save")
    }
}
```

`RisoColors`, `RisoTypography`, `RisoSpacing`, `RisoBorders`, `RisoShapes`, and `RisoLayoutTokens` can each be
replaced independently. The default theme is light-only. `RisoTheme` also maps its tokens onto a light `MaterialTheme`
and provides `RisoColors.content` as the content color. `RisoSurface` and `RisoCard` provide their own content color,
so Material 3 `Text` inside them stays legible with custom colors.

## Components

- Actions: `RisoButton`, `RisoIconButton`, `RisoFloatingActionButton`, `RisoLink`
- Selection: `RisoCheckboxRow`, `RisoSwitchRow`, `RisoRadioGroup`, `RisoOptionGroup`, `RisoChoiceButton`
- Forms: `RisoTextField` (backed by `TextFieldState`), `RisoStepper`, `RisoColorChooser`
- Structure: `RisoSurface`, `RisoCard`, `RisoExpandableSection`, `RisoDisclosureRow`
- Glyphs: `RisoGlyph` with `RisoGlyphs.ArrowUp`, `ArrowDown`, `Close`, `Check`, `DisclosureCollapsed`,
  `DisclosureExpanded`
- Templates: `RisoScaffold`, `RisoPickerDialog`, `RisoAdaptivePaneLayout`
- Utilities: `RisoHideSystemBars()` for full-screen dialogs, `RisoPaletteColor.random(except)` for resolving a
  `RisoColorChoice.Random`

Adaptive templates default to `RisoLayoutMode.Auto` and can be forced to `SinglePane` or `TwoPane`. Callers own the
active pane and all navigation state. A pane hidden in single-pane mode keeps only its `rememberSaveable` state, such as
the scaffold's scroll position, so hoist anything else it must keep.

`RisoScaffold` docks its action at the bottom end, below the panes, so pane content never sits underneath it. It
scrolls each pane by default; pass `scrollPanes = false` when a pane scrolls itself, for example with a `LazyColumn`.
`RisoPickerDialog` leaves a margin around its outline, and tapping there dismisses it. Its modifier can make it
smaller, but not larger than that margin allows. Its actions wrap onto another line when they don't fit side by side.
When a small picker can't fit everything, its panes keep at least a touch target's height and the whole dialog scrolls,
so every action stays reachable.
`RisoColorChooser` scrolls when it gets less height than its rows need, so every choice stays reachable at large text
sizes.

The vocabulary used throughout the API is defined in [GLOSSARY.md](GLOSSARY.md). API docs are published at
<https://hbmartin.github.io/Riso-Compose/>.

## License

[GNU General Public License v3.0](LICENSE). An app that ships Riso is distributed under the GPL-3.0's terms.
