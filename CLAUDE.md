# Riso Compose

An Android Jetpack Compose design system for e-ink displays, published to Maven Central as
`me.haroldmartin:riso-compose`. The library is the root Gradle project, and `:showcase` is the installable component
showcase app. Use the terms in `GLOSSARY.md`.

## Commands

- `./gradlew testDebugUnitTest`: unit tests, including the Compose UI tests for both `:` and `:showcase`, which run on
  Robolectric.
- `./gradlew :showcase:assembleDebug`: builds the sideloadable showcase APK at
  `showcase/build/outputs/apk/debug/showcase-debug.apk`.
- `./gradlew detektMain`: detekt 2 with `allRules = true`, compose-rules and hbmartin-detekt-rules across both `:` and
  `:showcase`. Must report zero issues. `./gradlew detektDebug --auto-correct` fixes formatting (the option isn't
  accepted on `detektMain`).
- `./gradlew lintDebug`: Android Lint with `abortOnError` and `warningsAsErrors`, no baseline, across both `:` and
  `:showcase`.
- `./gradlew releaseApiCheck` / `releaseApiDump`: checks or updates the committed public API dump in
  `api/riso-compose.api`. Run `releaseApiDump` and commit the result whenever the public API changes on purpose.
- `./gradlew validateDebugScreenshotTest` / `updateDebugScreenshotTest`: Compose Preview Screenshot Testing. The
  `@PreviewTest` previews live in `src/screenshotTest`, never in `main`, and their reference images in
  `src/screenshotTestDebug/reference`. Run `updateDebugScreenshotTest` and commit the images whenever a component's
  appearance changes on purpose.
- CI (`.github/workflows/pre-merge.yml`) runs `assemble testDebugUnitTest lintDebug detektMain releaseApiCheck
  validateDebugScreenshotTest createDebugUnitTestCoverageReport dokkaGenerate`.

## Publishing

- Releases: publishing a GitHub release runs `publish.yml`, which requires the release tag to equal the Gradle version,
  runs the checks without publishing secrets, and then publishes and releases to Maven Central. Release Drafter names
  the draft after the Gradle version (skipping if that tag already exists). The docs site (`pages.yml`) deploys after
  the latest release publishes, or by hand against a published release tag.
- After a release is on Maven Central, update the version in the README's install snippet and its compatibility table.
  The README on `main` describes the next version, and CI fails when the install snippet names a version that Maven
  Central doesn't have.
- Snapshots: run the "Publish snapshot to Maven Central" workflow (`publish-snapshot.yml`) by hand on `main`. It
  refuses versions without `-SNAPSHOT` and uploads to `https://central.sonatype.com/repository/maven-snapshots/`.

## Build constraints

- AGP 9 built-in Kotlin: there is no `org.jetbrains.kotlin.android` plugin, and `gradle.properties` must not opt out
  with `android.builtInKotlin=false` or `android.newDsl=false`.
- `compileSdk` is 37.1 because Compose 1.13.1's AARs require it. `minSdk` is 26 for `java.time` in the date and time
  pickers, and 24 is the least Compose allows. A library's manifest doesn't merge its dependencies' manifests, so a
  `minSdk` below theirs still builds here but fails in every consumer. Bytecode targets JVM 21.
- `explicitApi()` is strict. detekt's `RedundantVisibilityModifier` is off because it conflicts with this.
- Dokka must be applied after `com.android.library` (Kotlin/dokka#4415). Configure its source sets with
  `configureEach`, not `named("release")` (Kotlin/dokka#4499).
- KGP's own ABI validation doesn't work under built-in Kotlin yet (KT-83410), so the API dump comes from
  `io.github.tjokinen.android-bcv-bridge`. Compose's generated `ComposableSingletons$*` classes are excluded from the
  dump in `build.gradle.kts`.
- JaCoCo needs `isIncludeNoLocationClasses = true` on test tasks, or the Robolectric tests report almost no coverage.
- The publish workflows (`publish.yml` and `publish-snapshot.yml`) split verification and publishing into separate jobs
  so signing and Maven Central secrets never enter a runner that executed tests, lint, or detekt; the publish job
  checks out the verified commit SHA with `cache-disabled: true` and `--no-daemon`. The verify job runs
  `./gradlew --version` before `printVersion`, so the wrapper's download log doesn't leak into the captured version.

## API conventions

- Name callbacks by what they report: `onCheckedChange` for a control that's on or off, `onClick` for one option of a
  set, `onSelectionChange` for the whole set, and `onDateChange` and the like for a named value.
- A pageable component's state implements `RisoPager`, so `RisoPageKeys` works with it. A list reports the range of
  items it shows, never a page number: numbering pages of uneven rows would mean measuring all of them.
- `PaneLayout` keeps each pane at one place in the tree and changes only the measure policy that arranges them, so a
  pane keeps its state and focus between side by side and stacked. Don't move the panes with `movableContentOf`:
  Compose Runtime crashes when content that moves gains nested movable content while new movable content appears after
  it (#115), and `RisoTextField` has some. `RisoScaffold` resolves `Auto` from its whole body, bars included, so a bar
  can't change the arrangement, and gives its bars the width of its panes. The body applies the keyboard inset after
  `Auto` resolves. A parent that applies the inset reduces the constraints `Auto` sees. Consume the padding from
  Material's `Scaffold` before the body handles the IME so it counts the navigation bar once. In a tight keyboard
  viewport the body sizes the focused pane or docked slot first. A pane gets the editing target up to the available
  height. It reserves the full height of a taller focused Riso field when that fits. Bars and page buttons keep their
  places when they fit in the space left for them. A field in a self-scrolling pane can report an unbounded height
  or a fixed height within unbounded space. A caller modifier such as `fillParentMaxHeight` can read layout state
  to size a field from the pane. Clearing the height limits gives the field its own height when no retained width
  constraint can still size it from the pane. A caller modifier can measure the field more than once. Publish only
  the final measurement of that pass, and allow for an earlier state read to be reused. Reserve the height the
  field has now, never one it had in another pane. When that height may be the pane's and would take room from a
  bar, the padding or a gap, show the pane that leaves that room before setting anything aside, one pane height
  per measure pass. Allow time for a size callback to reach composition. Keep the bars only for a field that fits
  that pane. A field that stays taller keeps the editor's priority. Don't show it the smaller pane again until its
  limits change, so a bar is set aside only once. A loose numeric limit leaves the field's own height intact. When
  one comes to touch that height, measure the field without it. A height that still fits is the field's own, and
  that measurement stands: a field cut to a limit doesn't measure its parents again when its text grows. Measure a
  height that no longer fits again with the limit. When `scrollPanes = false`, report the pane size before measuring
  the fields. The scaffold-scrolled path reports its viewport after measurement. A field in another
  window reports only to a pane in that window. Use the same rounded split to place stacked panes and calculate
  their reservations. When focus is outside the panes, docked slots still have first claim. Give the panes up to a
  touch target of what remains before using that space for padding and gaps. Stacked panes take enough for
  the larger pane to show a touch target when it fits. Equal panes each get a target when both fit. Page buttons have
  their own focus area. Capture the editor's reservation before focus moves directly to those buttons. Keep the
  captured height while they have focus, and release it when the editor is removed. Recheck the slot's actual focus
  after transfers because Compose can skip callbacks when a child redirects focus. Keep the slots composed so their
  state survives. An explicit `maxContentWidth` below a breakpoint keeps the panes from the arrangement that
  breakpoint starts.
- Nothing times out, blinks or spins. A message stays until the caller removes it.
- Inside an extension function or a function with a receiver, a class property loses to a member of the receiver with
  the same name, without a warning: `length` in `TextFieldBuffer.transformInput()`, or `locale` in an extension of
  `DateTimeFormatter`. Name the property something else.
- Add new components to `tools/components.md.in`, to `Demo.kt` in the showcase and to the README's list.
  Run `./gradlew generateComponentDocs` to refresh the gallery and API index. CI checks both and the linked images.
- Every public symbol has KDoc (detekt's `UndocumentedPublic*` rules are on). Document every parameter, and every
  primary constructor property with `@property`.
- Theme tokens are data classes, so adding a field is a breaking change: note it in the release, and give it a default.
  Control mark sizes belong in `RisoLayoutTokens`.
- Scrolling containers other than `RisoPagedColumn` take a `RisoPaging` parameter and scroll with the internal `pagedVerticalScroll`. Callers get
  the same behavior from the public `Modifier.risoVerticalScroll`, which only delegates to it. A scaffold pane,
  `RisoPagedScroll` and that modifier with a `RisoPageState` all go through `ObservedScroll.kt`, so a page is the same
  step in each. The page state is published after the first frame, so a screenshot preview that needs it sets it.
- Page keys work after touch. Focus takes priority, then explicit `RisoPageKeys` registrations or the automatic target
  in the same window: whatever shows, takes the key and has pages. Containers inside one another page from the inside
  out, so each has a `PageTargetNode` in the tree; beside one another they are left alone. With two panes the
  `pageKeyPane` one comes first and the other pages while it has nothing to page. Each layout applies its own pane
  preference. An owned Page Up or Page Down repeat stays with its pager even at the edge, where an enclosing Compose
  scroll might otherwise move by a raw viewport. A fresh press can reach an enclosing pager. A focused text field
  keeps Page Up and Page Down. A volume key it leaves alone reaches window routing only from a pager with no pages:
  one with pages keeps the key at its edge, as it does from any focused control. Inherit `RisoTheme.paging` and pass
  overrides down to both a dialog and its list. A dialog's own scroll never passes swipes on (`RisoPaging.inDialog()`).
  Volume paging requires both `keys` and `volumeKeys`. With hardware paging off, arrows scroll a confirmation and Tab
  reaches actions.
- `RisoTheme`'s parameters default to the theme around it, so a nested theme changes only what it names.
- Public state belongs to callers. Components take a value and a change callback; only presentational UI state
  (`RisoExpandableSection`, `RisoSelectField`, and `RisoDatePicker`'s convenience overloads) keeps its own state.
  `RisoTextField`'s `String` overload keeps a `TextFieldState` only to leave the keyboard's composing text alone, and
  puts the caller's value back after every composition (`ControlledText.kt`). A programmatic edit is an undo step of
  its own, so an edit the caller rewrites comes out of the undo history before the caller's text goes in: left in,
  undo stops at the rewritten text for good. The cursor then keeps its distance from the end of the text when the text
  after it is unchanged, and collapses to the end of the selection when the caller's text is what undo already shows.
  An undo or redo the caller refuses is stepped back with its opposite, which keeps the history; only a step answered
  with a third text ends it. The state doesn't say which of the two the step was, so the step back goes to the
  neighbor that has the caller's text, and, when both have it, the same ends of the history as the place the step
  began. The selection the user had there goes back in afterwards, in place of the one the step back brings. The
  state is saved with `TextFieldState.Saver`, so the cursor and the history outlast a configuration change; if the
  caller comes back with a different text, the restored state is reset before the field is first read so stale text
  never flashes and old history can't be undone into. Robolectric types a letter for Ctrl+Z, so its test undoes
  through `TextFieldState.undoState`.
- A control that must not change size with its state measures both looks: `RisoToggleButton` composes its label once
  for each and draws one, and `RisoSegmentedControl` measures its labels in bold. A look changes only what it must of
  the style around it, so a toggle button's label takes that style the way a `RisoButton`'s does.
- Interactive components use the internal `risoClickable` (no ripple; a static focus ring drawn inside the bounds), keep
  the `minimumTouchTarget`, and never convey state with color: there is no accent. Apply `risoClickable` before any
  `clip`: Compose hit-tests against the clip shape, so a clip first shrinks the touch target. A control that draws its own
  outline passes that shape as `outline`, so the ring is inset past the outline in the same shape, inside the control's
  own padding. Apply ringSpace inside the click target on borderless controls. Full-width rows reserve
  horizontal room for the square ring, and keep what they show `rowInset()` from their edges: `RisoSpacing.small`, or
  more when the borders are thick, which clears the outline of a selected `RisoListItem` and a ring inside it.
  `RisoSectionHeading` starts there too. A group's label (`LabeledGroup`) doesn't: it stays at the group's edge, in
  line with the labels of fields, so the rows of a `RisoRadioGroup` start further in than their label. Give the
  content that padding, and up to both ring depths of the gap between the mark and the content, only when the row's
  height is bounded below the touch target plus both ring depths and the content needs it, so start-marked labels in
  an ordinary column start together.
  Measure caller content once without probing its intrinsics. A multi-slot layout still answers a parent's intrinsic
  queries with the same split it measures with: the defaults report each slot's cross-axis size as the query bound,
  so height queries see each slot as wide as the whole query. Take a layout's slots apart with `twoSlots()` or
  `threeSlots()`, which check how many there are: detekt rejects an unchecked destructuring. Only links check
  the intrinsic height of their own text at the inset width. Give them the full width when wrapping
  would overflow. Use spare height for the ring and disclosure padding.
  The ring can overlap the content edge when space runs out. Focus must never change measurement.
  Read focus in the ring's draw block, never in its `drawWithCache` build block: a node that moves in the tree keeps its
  cached drawing, but Compose stops observing what the build block read.
  The ring is black with a white band inside it, visible on any background of one color, so never color it from the
  theme or compute a color for it. Its bands follow `borders.strong` and `borders.standard` but never get thinner than
  2dp and 1dp, except when an outline leaves less room than that: when the bands don't fit with room inside them, both
  take those minimums, then shrink together, so focus shows both while any room is left inside the inset. An edge a
  caller draws around a borderless control belongs on a wrapper with padding, so the ring sits inside it, and so does a
  rounded clip, with padding of at least a third of its corner radius so the square ring stays whole.
- Use `RisoPickerDialog` for a localized text title, bounded panes and up to three optional `RisoPickerAction` values.
  Auxiliary, dismiss and confirm invoke their own callbacks. The caller owns visibility, selection and scrolling within
  each pane. Only the Back button, the title and the buttons can receive unbounded height. Keep placement in
  `PickerLayout.kt` in start-relative pixels. Use `placeRelative` once. Use `RisoDialog` for a custom title, footer or
  layout. With `onBack`, the system's Back goes to it through a `BackHandler` on the dialog window's own dispatcher.
  Escape needs the dialog's key listener: Compose's dialog answers Escape by asking for dismissal, past the dispatcher.
  Only a press that began in the dialog goes back, so a repeat of a press the content took doesn't count. Find the
  dialog through the view tree's `OnBackPressedDispatcherOwner`: a window's callback may be wrapped.
- `RisoMonthGrid` splits its width the way a `Row` of equal weights does, so `RisoDatePicker`, which is built on it,
  keeps its reference images. With a fixed height its weeks share it, and a Compose test's root fixes the height: a
  test that wants the grid's own height puts it in a scrolling parent. A week with nothing drawn takes the height of
  the shortest week that has something, so every month takes six weeks' room. A day's place with nothing in it
  reports no height, and the grid finds such weeks by `measuredHeight`: `height` is held to the week's share of a
  least height, so it can't tell an empty place from a day. `RisoDayCell` places its content with a
  layout of its own: a `Column` whose height is unbounded gives a weighted child only what its least height leaves.
  A day says whether it is selected only when it can be chosen or is the chosen one: "not selected" on a day that
  only shows is noise. `CalendarText` formats numbers under a lock, because a `NumberFormat` can't be shared between
  threads.
- A selected `RisoListItem` draws its outline on the row's edge, where every row keeps room for it, so selecting
  moves nothing. The ring would lie on that outline, so it goes inside it wherever the body lies on the row's edge:
  above, below, and at a side without a control. Beside a control the body's edge is inside the row, and the ring
  stays on it (`SidewaysOutline`).
  `RisoValueRow` asks its two texts for their widths to decide between one line and two, and its intrinsic sizes ask
  the same way; in a tight-height `ControlRow` it stays at the normal inset width while its texts fit, borrowing
  tight-row slack only when needed. Row tests that need text to wrap run with `@GraphicsMode(NATIVE)`: Robolectric's
  own text is one pixel wide for each letter.
- `RisoChipField`'s chips aren't keyed: the chip after a removed one takes its place and its focus, and only the
  last chip's focus has to be sent on, to the field. Suggestions pass focus on the same way when one is added. A
  chip's text is silent, because the chip's description names it: Compose reads a clickable parent's description
  beside its children's text, not in place of it. `RisoSearchPicker` keys its rows by their place among the
  options shown, because options needn't be unique or fit in a `Bundle`, and marks only the first that equals the
  selected one. A paged column keeps rows in the tree that aren't on the page, so its tests ask whether a row is
  displayed, never whether it exists.
- detekt allows no `CompositionLocal` that isn't private. Pass what a child needs as a parameter, as `adjacent` on
  `RisoDayCell`.
- Library string resources use the `riso_` prefix (enforced by `resourcePrefix`) and are translated in all six locales.
- Draw marks with `RisoGlyph` instead of adding new inline `Canvas` drawings.
