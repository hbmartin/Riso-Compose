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
supports `minSdk` 23.

## Principles

- Every state is understandable in black and white. An optional accent reinforces focus and selection but never
  carries meaning on its own.
- Components draw no ripple, elevation, shadow, or authored transition animation.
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
replaced independently. The default theme is light-only. `RisoTheme` also maps its tokens onto a light `MaterialTheme`,
so Material 3 `Text` inside Riso components picks up their content color.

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
active pane and all navigation state.

The vocabulary used throughout the API is defined in [GLOSSARY.md](GLOSSARY.md). API docs are published at
<https://hbmartin.github.io/Riso-Compose/>.

## License

[GNU General Public License v3.0](LICENSE). An app that ships Riso is distributed under the GPL-3.0's terms.
