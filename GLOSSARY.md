# Riso

Riso is a Jetpack Compose design system for e-ink displays. This glossary fixes the words used for its concepts in code, docs
and issues.

## Language

### Medium and principles

**Riso**:
The design system for **E-ink displays** that this library provides.
_Avoid_: eink-ui, Eink

**E-ink display**:
A reflective, slow-refresh, mostly monochrome screen, the medium Riso is designed for.
_Avoid_: e-paper, EPD

**Emphasis**:
A control's visual weight, either Standard or Strong.
_Avoid_: variant, style

**Touch target**:
The minimum interactive area every control keeps, regardless of how small it is drawn.
_Avoid_: hit area

**Page**:
The visible height of a scrolling container less an overlap of one body line, the distance that page keys, page
buttons and swipes move its content. A page of a **Paged column** is the whole rows that fit instead.
_Avoid_: screen, viewport

**Page turn**:
A move to another **Page**, whatever caused it.
_Avoid_: scroll, flip

**Pager**:
Anything whose **Pages** can be turned from outside it: a **Paged column**, a scrolling **Pane**, or a **Paged scroll**
or other content the app scrolls with a page state.

**Page buttons**:
The previous and next buttons on screen that turn a **Pager's** pages. The device's own are its page keys.
_Avoid_: scroll buttons, arrows

**Focus ring**:
The static outline drawn inside a control while it has keyboard or D-pad focus: inset from the outline of a control
that has one, and along the edge of a borderless row or link. It is a black band with a thinner white band inside it,
so one of the two stands out from any background of one color.
_Avoid_: focus indicator, highlight

### Components

**Tab bar** (`RisoTabBar`) switches between an app's main destinations. Each `RisoTab` has a name and an icon.
A **segmented control** chooses among options on one screen.

**Round toggle** (`RisoRoundToggleButton`) is a circular checked control with a short mark and a full spoken name.

**Hold button** (`RisoHoldButton`) requires a sustained touch. The strip below the label fills in discrete steps.
Keyboard and accessibility activation take one action.

**Number entry** (`RisoNumberEntry`) combines a quantity display, keypad, validation and submission.

**Icon label** (`RisoIconLabel`) pairs a decorative leading icon with the text of an action.

**Text fitting** (`RisoTextAutoSize`) selects the largest text size within limits that fits at natural line breaks.

**Surface**:
An opaque, outlined container.
_Avoid_: panel, box

**Card**:
A **Surface** with default styling.

**Glyph**:
A vector mark that Riso draws itself, such as an arrow, close mark, check, ellipsis, gear or **Disclosure**.
_Avoid_: icon

**Disclosure**:
The triangle **Glyph** that shows whether an **Expandable section** is open.
_Avoid_: chevron, caret

**Section heading**:
The name above a group of rows, announced as a heading.
_Avoid_: list header, subheader, divider title

**Selected item**:
The **List item** that the rest of the screen is about, such as the one a second **Pane** shows. It has a strong
outline and a bold title. A selected item isn't a checked one: a checkbox says whether an item is included or done.
_Avoid_: active item, highlighted item, current row

**Expandable section**:
An outlined block whose content is revealed through its **Disclosure** row.
_Avoid_: accordion, collapsible

**Action row**:
A full-width row that opens a dialog or another screen, such as a **Picker dialog**, marked with an ellipsis **Glyph**
before its content or at its far end. It is announced as a button, never as expanded or collapsed, which sets it apart
from a **Disclosure** row.
_Avoid_: launcher, navigation row

**Value row**:
An **Action row** for a setting: its name, and the value it has now at the row's far end or below the name.
_Avoid_: setting row, preference row

**Option group**:
A labeled set of separate, mutually exclusive choice buttons that wrap onto more lines.
_Avoid_: option row

**Toggle button**:
A button that is on or off, one of a set whose choices can each be on. When on it looks like the selected choice of an
**Option group**.
_Avoid_: chip, pill, filter

**Segmented control**:
Two to four mutually exclusive choices joined in one outline. It usually changes what a screen shows.
_Avoid_: tabs, toggle group

**Chip field**:
A text field for a list of **Entries**, which stand above it as **Chips**, with suggestions below it.
_Avoid_: tag input, token field, multi-select

**Entry**:
One item of the list a **Chip field** edits, such as a guest or a tag.
_Avoid_: token, tag, item

**Chip**:
The button that shows an **Entry** of a **Chip field** and removes it on a click. A suggestion is a chip with a plus
that adds an entry.
_Avoid_: pill, badge, tag

**Select field**:
A form field that shows the chosen option and opens a **Picker dialog** to choose another.
_Avoid_: dropdown, spinner, menu

**Search picker**:
A search field above a **Paged column** of options, one of which is selected, for a choice among too many options to
page through.
_Avoid_: autocomplete, combo box, searchable dropdown

**Paged column**:
A lazy list that shows whole rows a **Page** at a time.
_Avoid_: lazy column, pager

**Paged scroll**:
A column of the app's own content that scrolls a **Page** at a time and can show **Page buttons**.
_Avoid_: scroll view, scroll area

**Month grid**:
A month laid out as six weeks of seven days, each drawn by the app. A date picker is built on one.
_Avoid_: calendar view, month view

**Day cell**:
One day of a **Month grid**: its number, filled when chosen and outlined for today, with the app's content below it.
_Avoid_: day view, date cell

**Adjacent days**:
The days of the months before and after that fall in a **Month grid's** six weeks. A **Day cell** writes their
numbers in gray.
_Avoid_: overflow days, out-of-month days

**List item**:
A row with a title, and optionally supporting text and a control at either end. Its body and its controls are separate
**Touch targets**.
_Avoid_: tile, cell

**Banner**:
A message about the state of the whole screen that stays until the state changes.
_Avoid_: alert, notification

**Undo bar**:
A **Banner** that says what just changed and offers to undo it. It has no timeout.
_Avoid_: snackbar, toast

**Empty state**:
What a list or **Pane** shows when it has nothing in it.
_Avoid_: placeholder, blank slate

**Loading state**:
The still text a list or **Pane** shows while its content loads.
_Avoid_: spinner, progress indicator, skeleton

### Layout templates

**Pane arrangement** is the result of resolving a layout mode against available space. Bars and panes read
`LocalRisoPaneArrangement.current` for single, side-by-side or stacked placement.

**Page key target** is the pager that receives a hardware key. With two panes, `pageKeyPane` controls the
fallback after touch. `activePane` still chooses the single visible pane.

**Window colors** (`RisoWindowColors`) apply the palette to the enclosing window and its system icons on request.

**Pane**:
One content region of an adaptive layout, either Primary or Secondary.
_Avoid_: column, panel, detail

**Active pane**:
The **Pane** shown when only one fits.

**Layout mode**:
How **Panes** are arranged: Auto, SinglePane, TwoPane or Stacked. Auto decides from the available size.

**Stacked**:
Two **Panes** shown one above the other, the Primary on top, each as wide as a single pane. Side by side is the other
way to show both.
_Avoid_: vertical split, column layout

**Scaffold**:
The screen template made of a background, padding, one or two scrolling **Panes**, optional bars above and below them,
and an optional action docked at the bottom end.
_Avoid_: settings screen

**Top bar**:
A screen's title, with an optional Back button and actions. It never scrolls.
_Avoid_: app bar, toolbar, header

**Dialog**:
An outlined modal surface with finite bounds. The caller arranges its content and handles dismissal.

**Picker dialog**:
A **Dialog** with a text title, one or two **Panes**, and optional auxiliary, dismiss and confirm **Picker actions**.
One opened from another has a Back button before its title.

**Picker action**:
A labeled button with a caller-supplied callback and enabled state. An auxiliary action comes first, then dismiss, then
confirm, which has strong emphasis. None of them closes the **Picker dialog** automatically.

### Color

**Palette color**:
One of Riso's nine fixed, named colors.
_Avoid_: swatch

**Content color**:
The color of text and marks drawn on a surface or a **Palette color**: black or white on a palette color, whichever
reads better.
_Avoid_: on-color, foreground

**Color choice**:
What a user picks in the color chooser: a **Palette color** or **Random**.
_Avoid_: selection

**Random**:
A **Color choice** that defers picking a **Palette color** until the caller needs one.
_Avoid_: shuffle
