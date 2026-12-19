# Riso Compose refactor plan

**Goal** — Make the standard controls and picker predictable on e-ink displays. Give applications a bounded
dialog for custom layouts. Keep one Android library, one published artifact and caller-owned state.

**Decision** — Replace the picker API in one breaking change. Remove the old composable title and action
slots, their sizing heuristics and their implementation-specific tests together. No deprecated overload,
adapter, feature flag or parallel picker implementation will remain.

## Pull request sequence

R1–R7 are proposed pull requests in this repository. A1 is a separate change to the GoL app. The IDs indicate
the suggested merge order, independent of GitHub issue numbers.

| PR | Reviewable outcome | Depends on | Public impact |
| --- | --- | --- | --- |
| [R1](#r1) | Capture two real picker workflows and establish the test baseline | Current main | Tests only |
| [R2](#r2) | Controls track focus and a shared modifier draws the ring | R1 | Internal |
| [R3](#r3) | Use a normal column for the field while retaining editor and translation behavior | R2 | Internal |
| [R4](#r4) | Share the layout and interaction of selection and disclosure rows | R2 | Consistent disclosure touch target |
| [R5](#r5) | Measure borderless controls once with explicit spacing rules | R4 | Documented layout change |
| [R6](#r6) | Extract a bounded `RisoDialog` for custom content | R1 | New public primitive |
| [R7](#r7) | Replace the picker API, implement standard actions and delete fallback sizing | R5, R6 | Breaking API change |
| [A1](#a1) | Adopt the new picker in both GoL screens and verify the release candidate | R3, R5, R7 | App only |

R6 can proceed while the control work is underway. R3 can wait for keyboard or accessibility testing without
blocking R4–R7. R5 removes the row calls into `Intrinsics.kt` so R7 can delete the file. Prepare A1 against
R7 locally before publishing anything. Verify the field, rows and dialogs together before release.

## Design decisions

| Responsibility | Owner | Limit |
| --- | --- | --- |
| Focus and click behavior | The interactive control or editor | Replacing decoration cannot reset focus observation. |
| Focus ring | A shared drawing modifier | Drawing reads focus. It never asks children for space. |
| Room for the ring | The component's layout | Choose a rule by control type. Focus changes never change size. |
| Field text, selection, keyboard input | The caller's `TextFieldState` and `BasicTextField` | A label change cannot restart editing. |
| Label, error and translation | Field decoration and its semantics | Each translatable string has its own identity. |
| Dialog bounds and dismissal requests | `RisoDialog` | The caller controls visibility and arranges custom content. |
| Title, action buttons and overflow | `RisoPickerDialog` | Riso renders a text title and up to two actions. |
| Pane content and scrolling | The app inside each finite picker pane | Lists, forms and custom controls go here. |

Keep the current theme tokens, glyphs, palette, stepper arithmetic, system bar handling, and pane navigation
model. Keep `RisoScaffold.scrollPanes` and the distinction between a visible, hidden and removed pane.
Preserve opaque surfaces, monochrome state cues, static focus, no ripple or authored motion, and the default
48dp touch target wherever parent constraints allow it. Use the configured `minimumTouchTarget` in code.

### Target public API

These are signature sketches. Use `RisoPickerDialog` for standard choices. Use `RisoDialog` for a custom
title, a scrolling footer, or more actions. Keep existing package and naming conventions. Document every
parameter and property in KDoc and use the current theme for styling.

```kotlin
@Composable
public fun RisoDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
)

public data class RisoPickerAction(
    public val label: String,
    public val onClick: () -> Unit,
    public val enabled: Boolean = true,
)

@Composable
public fun RisoPickerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
    dismiss: RisoPickerAction? = null,
    confirm: RisoPickerAction? = null,
)
```

The caller resolves strings, supplies current callbacks and controls when the dialog closes. Back and outside
taps call `onDismissRequest`. Each enabled button calls only its own callback, once. A caller can pass the same
function to both dismissal paths. A null action has no button, focus stop or reserved space. Dismiss uses
standard emphasis and confirm uses strong emphasis. Keep both actions optional for pickers that apply a choice
immediately.

## Implementation

<a id="r1"></a>
### R1 · Capture consumer behavior before changing internals

**Scope** — New `RisoPickerWorkflowTest.kt` alongside [the existing tests](src/test/kotlin/me/haroldmartin/riso).
Use public components, deterministic fake data and the current API. Keep the fixtures small enough to migrate
directly in R7. Do not add a dependency on the GoL checkout or duplicate its business logic.

- [ ] Model the [calendar picker](https://github.com/hbmartin/onyx-boox-screensaver-gol/blob/b5be8cd6cd674b2bf09456365bec7e2abffb4c25/app/src/main/java/me/haroldmartin/golwallpaper/ui/CalendarSection.kt#L163-L213).
  Give a keyed `LazyColumn` enough multiline checkbox rows to require scrolling. Toggle the last item. Confirm
  must receive the updated draft. In a separate run, cancel must leave the committed selection alone.
- [ ] Model the [pattern picker](https://github.com/hbmartin/onyx-boox-screensaver-gol/blob/b5be8cd6cd674b2bf09456365bec7e2abffb4c25/app/src/main/java/me/haroldmartin/golwallpaper/ui/PatternPicker.kt#L70-L157).
  Open it from a scrolling parent. Scroll its pane to a labelled field and an inline Apply button. Enter an
  invalid value, show a supporting error, edit it away, then apply successfully. Only Cancel is in the footer.
- [ ] Exercise a normal size and a compact 200 × 160dp dialog. Check actual click results, current state and
  scroll reachability. Use native graphics for text wrapping and pixel assertions. Preserve the existing
  independent tests for pane state, focus rings, touch targets and outside taps.

**Exit** — Record the baseline commit and results. The starting tree at `e6983b3` has 129 tests. Keep all of
them through R4. If a new scenario already fails, isolate the failing interaction, record the reproduction and
land its assertion with the responsible fix. Keep every merge green.

<a id="r2"></a>
### R2 · Separate focus observation from ring drawing

**Scope** — [Interaction.kt](src/main/kotlin/me/haroldmartin/riso/Interaction.kt),
[RisoTextField.kt](src/main/kotlin/me/haroldmartin/riso/RisoTextField.kt) and focus tests. Leave field
measurement and borderless spacing unchanged in this PR.

- [ ] Observe the focus target directly with `onFocusChanged` before the clickable modifier. A parent can
  request focus during initial composition before an interaction collector starts. Keep a null indication
  and keep the click target outside shape clipping.
- [ ] Have the editor observe its own focus above any label key. Pass a focus reader to
  the input box. Use a shared `Modifier.risoFocusRing(outline, isFocused)` that reads focus in
  `drawWithContent` after drawing the content. Avoid a second focus target or click handler on the editor.
- [ ] Preserve the square edge ring on borderless controls and the inset, shape-matched ring on outlined
  controls. Use the same theme-derived band widths for drawing and spacing, with black and white minima of
  2dp and 1dp. Remove `rememberRisoFocusIndication`, `RisoFocusIndication`, `FocusRingNode` and their collector.
- [ ] Extend [RisoFocusRingTest.kt](src/test/kotlin/me/haroldmartin/riso/RisoFocusRingTest.kt) to change
  shape and border widths during focus. Verify the ring follows the new geometry, moves to the next control
  and disappears on blur. Keep the corner-tap and contrast tests unchanged.

**Exit** — Focus survives theme and label changes. Pixels return to the unfocused appearance on blur.
The field still uses its original layout, and the API dump is unchanged. This PR can stand alone if R3
uncovers an editor lifecycle problem.

<a id="r3"></a>
### R3 · Simplify the text field and isolate Android semantics

**Scope** — `RisoTextField.kt`, an internal `FieldSemantics.kt` and focused field tests. Keep the public
field signature, transformations, line limits, keyboard actions and caller state.

- [ ] Replace `FieldLayout` and `LabelledBlock` with a `Column` inside the existing `BasicTextField` decorator.
  Order the drawn label, outlined input box and supporting text vertically. Apply caller size to the whole
  field. Place extra height below the helper.
- [ ] Keep the full-height label semantics on the column keyed by the label source. Keep the input and helper
  in separately remembered movable content. Invoke the current inner editor exactly once. Key the helper by
  its own source so label changes preserve its translation while late responses for old strings are ignored.
- [ ] Group the translation state, substitution actions, spoken description and helper text layout action
  together. Preserve a single editable label, helper character and line navigation, and one error
  announcement with the localized fallback when necessary. Keep visible and spoken translations in sync.
- [ ] Delete both custom measure policies and offset correction. Limit intrinsic queries and responses
  to heights Compose can encode. Preserve unbounded measurement in a scrolling form. Test very tall
  inputs and helpers both at intrinsic width and in a row sized to its intrinsic height.
- [ ] Move the field cases and Android translation helpers out of
  [RisoComponentsTest.kt](src/test/kotlin/me/haroldmartin/riso/RisoComponentsTest.kt) into
  `RisoTextFieldTest.kt` and `RisoFieldSemanticsTest.kt` in a mechanical commit.
  Preserve the assertions for partial visibility, fixed and minimum heights, very tall input and helpers,
  and all four intrinsic queries. Add a focused edit across a label change with a nonempty selection.

**Exit** — The combined R2/R3 prototype passed the original 129 tests, API check, lint and Detekt. Rerun
them on each PR. On a device, change the label during active IME composition, then type, select, correct an
error and move focus. Verify the keyboard stays open, selection and composition survive, and the ring stays
visible. Check TalkBack with a partially scrolled field and show and clear a system translation on a device
that supports it. A speech simulation alone cannot verify those interactions. If editing restarts, keep R2
and revise the decoration identity in R3 before shipping.

<a id="r4"></a>
### R4 · Give interactive rows one layout and one click target

**Scope** — [Selections.kt](src/main/kotlin/me/haroldmartin/riso/Selections.kt),
[Disclosure.kt](src/main/kotlin/me/haroldmartin/riso/Disclosure.kt), a small internal `ControlRow.kt` and
`RisoControlRowTest.kt`. Keep the current ring spacing algorithm for this review.

- [ ] Extract the common full-width row with minimum height, one interaction source, one click handler,
  centered vertical alignment, leading mark, theme gap and `RowScope` content. Preserve caller modifiers
  and weights. Give disclosure the same explicit minimum touch target as selection rows.
- [ ] Keep behavior in the public wrappers. Checkbox and switch supply toggle state, radio supplies selected
  state, disclosure supplies localized expanded state and expand or collapse actions. Keep disabled semantics
  and merged labels. Pass null callbacks to the leading checkbox, switch and radio button. Keep the
  disclosure glyph decorative.
- [ ] Keep standalone controls independently interactive. Keep the disclosure's preferred vertical spacing
  separate from the minimum touch target so R5 can let that spacing shrink. Avoid a public row configuration
  object or a second family of controls.
- [ ] Cover each row with a weighted label, a multiline label and a trailing noninteractive mark. Tap the
  leading mark, label and empty space separately. Each tap must invoke exactly one callback. Verify keyboard
  activation, one focus stop, correct role and state, and no callback when disabled.

**Exit** — All four rows share the same layout. The calendar row still exposes its name and account.
Disclosure retains its direct accessibility actions. Document the minimum height change in its KDoc.

<a id="r5"></a>
### R5 · Allocate focus ring space with one measurement

**Scope** — `Interaction.kt`, `ControlRow.kt`, `Selections.kt`, [Buttons.kt](src/main/kotlin/me/haroldmartin/riso/Buttons.kt),
and [Intrinsics.kt](src/main/kotlin/me/haroldmartin/riso/Intrinsics.kt).

Move spacing out of `risoClickable`. Each control chooses one of the following rules. One ring depth is
the sum of the black and white band widths, 3dp by default.

| Control | Horizontal space | Vertical space |
| --- | --- | --- |
| Full-width selection and disclosure rows | Reserve one depth per edge. When height is bounded, let the mark gap shrink by up to the two insets. | Use spare height after measuring the content. Shrink decorative space first. |
| Links | Reserve one depth per edge if the link's own text can wrap within the available height. Otherwise keep the full width. | Give content priority, then use spare height. |
| Standalone borderless controls | Give content priority, then use spare width. | Give content priority, then use spare height. |
| Outlined buttons, swatches and the input box | Keep the existing outline and internal padding. | Keep the existing outline and internal padding. |

- [ ] On each flexible axis, lower the incoming minimum by twice the preferred inset, clamped at zero.
  Keep the maximum. Measure the child once, constrain its size plus the preferred insets to the original
  bounds and center it in the result. Keep the outer touch target. In a constrained axis the ring may
  overlap the content edge. Use relative placement and handle a one-pixel remainder consistently.
- [ ] For rows, deduct the fixed horizontal insets from both width bounds before measuring, clamping to
  available space. Treat disclosure's vertical padding as preferred space. Avoid double padding.
  This horizontal rule deliberately protects filling labels. The initial experiment yielded on both axes,
  so this refinement needs its own tests.
- [ ] Delete `ringRoom`, `roomAlong` and `maxIntrinsicWidthOrNull`. The two height helpers stay only until
  R7 replaces the picker. Leave [Scrolling.kt](src/main/kotlin/me/haroldmartin/riso/Scrolling.kt) with the
  color chooser, whose known swatch set has a separate scrolling requirement.
- [ ] Replace the assertion in `tightRowMeasuresAViewThatCantReportItsSize` that requires an unspecified
  width query. Assert zero such queries in a bounded row, a bounded final measure, positive width and
  visibility. Make the custom label fixture record intrinsic requests so catching an exception cannot
  produce a false pass. Verify genuine measurement failures still propagate.
- [ ] Update [README.md](README.md), [CLAUDE.md](CLAUDE.md) and affected KDoc with the spacing table's
  priorities. Keep the existing clipping guidance for callers drawing their own rounded edges.

**Exit** — With default tokens, a 180 × 48dp selection row accommodates two 24dp lines when the text fits
the inner width. With room to grow, the same row can reach 54dp. The tight 48dp link still wraps correctly.
Check LTR and RTL, large fonts, a filling label, a weighted label, custom border widths, and pixel captures
before, during and after focus. Assert identical content bounds across focus changes and unobstructed
start and end edges for rows. No borderless control probes caller content during ordinary measurement.

<a id="r6"></a>
### R6 · Extract the bounded dialog primitive

**Scope** — [Templates.kt](src/main/kotlin/me/haroldmartin/riso/Templates.kt), new `RisoDialog.kt`,
`RisoDialogTest.kt`, docs and [the API dump](api/riso-compose.api). This PR introduces the custom layout
path and exercises it through the existing picker.

- [ ] Move the existing `Dialog`, `fractionOfWindow` and strong outlined
  [RisoSurface](src/main/kotlin/me/haroldmartin/riso/Surfaces.kt) into the public `RisoDialog`. Keep the
  surface as the only dialog root. Apply the window fractions and width cap, then the caller modifier,
  then fill the remaining bounds. A smaller requested size must still work.
- [ ] Pass a finite content area through `BoxScope`. Let the app arrange and pad its children, choose
  its scroll containers and supply custom controls. The primitive adds no title, pane logic, footer,
  scrolling, navigation or automatic system bar changes.
- [ ] Replace only the outer window code in the picker with `RisoDialog`. Preserve the body algorithm
  until R7. Move window tests from [RisoTemplatesTest.kt](src/test/kotlin/me/haroldmartin/riso/RisoTemplatesTest.kt)
  and keep a picker integration test covering outside taps.
- [ ] Add a custom dialog example with a weighted lazy list and a separate custom footer. Prove the list
  receives a finite viewport, its last item is reachable and the footer stays usable. Check content color,
  outside margin, width cap, caller sizing, Back and inside versus outside taps.
- [ ] Document the primitive in README, KDoc and [GLOSSARY.md](GLOSSARY.md). Regenerate the API dump.

**Exit** — Both dialogs use the same sizing and dismissal code. An outside tap or Back produces a single
request. A tap inside the surface produces none. Only the new dialog primitive is added to the public API.

<a id="r7"></a>
### R7 · Replace the generic picker with a standard picker

**Scope** — One breaking PR across `Templates.kt`, new `RisoPickerDialog.kt`, `RisoPickerAction.kt`,
`PickerLayout.kt`, picker tests, usage examples and the API dump. Review the geometry, API switch and
test changes separately within the PR. Merge them together so every call site builds on main.

#### Geometry

Use a small pure Kotlin function for placement, with integer pixel sizes as inputs. Keep Compose nodes,
state, measurement and density conversion at the call site. Unit-test the function in `PickerLayoutTest.kt`.

1. Start with the visible surface size. Retain the full-size layout outside the vertical scroll so its
   minimum height inside the scroll gives the viewport height. Put padding inside the scroll, with overscroll
   disabled. Derive the inner width from the surface width less two medium insets, clamped at zero.
2. Measure the title and each present button once against that width. Allow them to grow vertically at
   their natural height. Only Riso's own text and buttons receive this unbounded height.
3. Use a small gap between actions. When both widths plus the gap fit, place them on one end-aligned line
   with the taller button determining the height. Otherwise stack them end-aligned, dismiss first. Return
   start-relative offsets and mirror exactly once with `placeRelative`.
4. Subtract top and bottom padding, title height, action block height and the medium gaps between present
   sections from the viewport height. With zero actions, omit the footer gap. Give the pane region the
   greater of the remaining height and one minimum touch target.
5. Measure the existing `RisoAdaptivePaneLayout` once at the finite pane height. Use the actual pane bounds
   for automatic layout mode. Let panes scroll their own content. The outer scroll handles only overflow
   of the stacked sections, including padding. Report at least the viewport height.

**Worked case** — With a 200 × 160dp viewport, 16dp medium spacing, a measured 28dp title and two stacked
48dp buttons separated by 8dp, the actions take 104dp. The pane keeps 48dp. The total is
`32 + 28 + 32 + 48 + 104 = 244dp`, giving 84dp of outer scrolling. With no actions the pane gets 84dp
and there is no outer scrolling. Run exact pixel cases at a fixed density. Test equality at the wrapping
threshold, one pixel below, unequal button heights, zero and one action, and a viewport shorter than a
touch target. The last case permits scrolling to the target even if it cannot fit all at once.

#### Public switch and deletions

- [ ] Replace the old signature with the one above. Render the title with `RisoTheme.typography.title`
  and both actions with `RisoButton` and multiline `Text`. Read the latest action label, callback and
  enabled state after recomposition. Keep `activePane` and all selection state with the caller.
- [ ] Reuse R6's dialog and the existing adaptive pane implementation. Leave the scaffold and pane state
  code in `Templates.kt`. Remove the old picker declaration, `PickerBody` implementation,
  `measureNaturally`, `UNKNOWN_HEIGHT_SCREENS`, general-purpose `ActionLines` and `wrapActions`.
  Delete `Intrinsics.kt` and its exception catches after checking the last references.
- [ ] Account for all 14 original test call sites, including the window tests moved in R6. Convert the
  remaining picker calls and both R1 workflows. Replace
  `title = { Text(...) }` with a string and `confirmButton` or `dismissButton` with action values.
  Keep arbitrary content in the panes or compose it with `RisoDialog`.
- [ ] Update README, glossary, CLAUDE.md, KDoc and examples in the same PR. Explain who scrolls each region,
  the callback behavior and when to choose the custom dialog. Regenerate the dump. Expect one picker
  declaration, the action type and the existing R6 primitive. Review the change in generated file class.

#### Test migration

| Baseline coverage | Destination and assertion |
| --- | --- |
| Width caps, outer margin, smaller sizes and outside taps | R6 window tests and a picker integration check |
| Compact picker, 72dp height, multiline labels, wrapping and RTL | `RisoPickerDialogTest.kt` checks actual bounds, uncut labels, reachable panes and actionable buttons |
| Long forms, scrollable actions, lazy lists and `BoxWithConstraints` | Move meaningful content into a bounded pane or R6 custom dialog. Reach the last row, retain lazy composition and activate the footer. |
| Infinite, throwing or oversize intrinsic reports on arbitrary actions, four-screen counts | Delete the synthetic action fixtures and obsolete expectations. Add a pane fixture that records zero intrinsic probes and a finite measurement. |
| Hidden, removed and still-visible panes | Preserve existing state tests. Change layout mode while a picker is open and verify the same behavior inside it. |

**Exit** — Verify all four action combinations, disabled confirm, callback replacement, a long translated
title and labels, large font scale, LTR and RTL, default and compact sizes, and both R1 workflows. Use touch
and keyboard navigation to select an item and reach its action. No content-specific fallback, catch-all
intrinsic query or obsolete public overload remains. Account for deleted tests by behavior in the PR description.

<a id="a1"></a>
### A1 · Adopt the picker in GoL

**Scope** — A separate PR in [onyx-boox-screensaver-gol](https://github.com/hbmartin/onyx-boox-screensaver-gol).
Use a local candidate for testing before release. Update the version catalog to a new published version
before merging the app PR. Keep release numbering and publication separate from the library refactor.

- [ ] In `CalendarSection.kt` keep the keyed lazy list, multiline identity rows, draft selection and existing
  callbacks. Replace the two button lambdas with actions. A representative call follows.

  ```kotlin
  RisoPickerDialog(
      onDismissRequest = onDismiss,
      title = stringResource(R.string.calendar_choose),
      primaryPane = { CalendarList(sources, selectedIds, onToggle) },
      dismiss = RisoPickerAction(stringResource(R.string.calendar_cancel), onDismiss),
      confirm = RisoPickerAction(stringResource(R.string.calendar_done), onConfirm),
  )
  ```

  Here `CalendarList` stands for the existing pane body. Keep the list inline if preferred.
- [ ] In `PatternPicker.kt` pass the localized title and dismiss action. Keep immediate pattern selection,
  the scrolling form, validation and Apply inside the pane. Omit confirm. Check whether the app's height
  caps still serve a design purpose before removing them.
- [ ] Extend [CalendarSectionTest](https://github.com/hbmartin/onyx-boox-screensaver-gol/blob/b5be8cd6cd674b2bf09456365bec7e2abffb4c25/app/src/androidTest/java/me/haroldmartin/golwallpaper/CalendarSectionTest.kt)
  with scrolling and separate confirm and cancel runs. Extend
  [PatternPickerTest](https://github.com/hbmartin/onyx-boox-screensaver-gol/blob/b5be8cd6cd674b2bf09456365bec7e2abffb4c25/app/src/androidTest/java/me/haroldmartin/golwallpaper/PatternPickerTest.kt)
  through invalid input, correction and application. Verify the opening control by its visible label and
  action. The existing test looks for a decorative “Triangle” description.
- [ ] In `gradle/libs.versions.toml`, replace the current `riso` version with the new release after it is
  available. Keep `implementation(libs.riso.compose)` in `app/build.gradle.kts`.

From a sibling GoL checkout, use a [Gradle composite build](https://docs.gradle.org/current/userguide/composite_builds.html)
to exercise the source candidate. Check the dependency report for the included Riso project before relying
on the results. Do not commit a local path.

```sh
./gradlew --include-build ../Riso-Compose :app:dependencyInsight \
  --configuration debugRuntimeClasspath --dependency me.haroldmartin:riso-compose
./gradlew --include-build ../Riso-Compose :app:assembleDebug :app:testDebugUnitTest
./gradlew --include-build ../Riso-Compose :app:connectedDebugAndroidTest
```

**Exit** — Repeat the app build against the packaged release candidate in an isolated local Maven repository
with no source substitution. Verify the resolved version, merged manifest and release build. Run the app's
normal `./gradlew assemble test detektMain` checks and device tests against the final dependency before merge.

## Verification and completion

Use the [existing CI workflow](.github/workflows/pre-merge.yml) for each library PR. When R6 and R7 change
public API, first run `./gradlew releaseApiDump`, inspect the diff and include `api/riso-compose.api` in the
same PR. An intentional break still needs a reviewed API snapshot. Run the full checks with JDK 21.

```sh
./gradlew assemble testDebugUnitTest lintDebug detektMain releaseApiCheck \
  createDebugUnitTestCoverageReport dokkaGenerate
```

**Before release**, record the tested revision, device or emulator, Android version, font scale, locale,
input method and result for the following checks. Use the consumer flows or a small test-only host.
Record unavailable device coverage explicitly.

| Scenario | Evidence of success |
| --- | --- |
| Compact calendar, large text, long localized labels | Last choice reachable, draft preserved, both actions reachable and each fires once |
| Pattern form, keyboard open, label or error changes | Cursor, selection, composing text and focus survive. TalkBack speaks the current label and error once. |
| Translation shown, source changes, late reply arrives | Visible and spoken strings agree, old replies are ignored and the unchanged helper retains navigation |
| Wide to narrow to wide, then remove the secondary pane | Visible state survives movement, hidden saveable state returns, removed state is discarded |
| D-pad on an e-ink device, monochrome and accent themes | Focus stays distinct from selection. No layout jump, ripple, clipping under supported bounds or inaccessible action. |
| Custom dialog with its own scrolling list | Finite list height, reachable footer, working Back and outside dismissal |

**Completion rule** — The standard picker and custom dialog have distinct documented responsibilities. The
old sizing machinery is gone. The consumer workflows and device checks cover the promised interactions.
For a new review finding, identify the supported interaction it breaks and add a failing example at that
boundary. If a request needs control over a custom footer, demonstrate it with `RisoDialog` before expanding
the standard picker.
