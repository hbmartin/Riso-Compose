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
buttons and flings move its content.
_Avoid_: screen, viewport

**Focus ring**:
The static outline drawn inside a control while it has keyboard or D-pad focus: inset from the outline of a control
that has one, and along the edge of a borderless row or link. It is a black band with a thinner white band inside it,
so one of the two stands out from any background of one color.
_Avoid_: focus indicator, highlight

### Components

**Surface**:
An opaque, outlined container.
_Avoid_: panel, box

**Card**:
A **Surface** with default styling.

**Glyph**:
A vector mark that Riso draws itself, such as an arrow, close mark, check, ellipsis or **Disclosure**.
_Avoid_: icon

**Disclosure**:
The triangle **Glyph** that shows whether an **Expandable section** is open.
_Avoid_: chevron, caret

**Expandable section**:
An outlined block whose content is revealed through its **Disclosure** row.
_Avoid_: accordion, collapsible

**Action row**:
A full-width row that opens a dialog or another screen, such as a **Picker dialog**, marked with an ellipsis **Glyph**
before its content or at its far end. It is announced as a button, never as expanded or collapsed, which sets it apart
from a **Disclosure** row.
_Avoid_: launcher, navigation row

**Option group**:
A labeled set of mutually exclusive choice buttons.
_Avoid_: option row, segmented control

### Layout templates

**Pane**:
One content region of an adaptive layout, either Primary or Secondary.
_Avoid_: column, panel, detail

**Active pane**:
The **Pane** shown when only one fits.

**Layout mode**:
How **Panes** are arranged: Auto, SinglePane or TwoPane. Auto decides from the available size.

**Scaffold**:
The screen template made of a background, padding, one or two scrolling **Panes**, and an optional action docked at the
bottom end.
_Avoid_: settings screen

**Dialog**:
An outlined modal surface with finite bounds. The caller arranges its content and handles dismissal.

**Picker dialog**:
A **Dialog** with a text title, one or two **Panes**, and optional dismiss and confirm **Picker actions**.

**Picker action**:
A labeled button with a caller-supplied callback and enabled state. Dismiss appears first and confirm has
strong emphasis. Neither closes the **Picker dialog** automatically.

### Color

**Palette color**:
One of Riso's nine fixed, named colors.
_Avoid_: swatch

**Color choice**:
What a user picks in the color chooser: a **Palette color** or **Random**.
_Avoid_: selection

**Random**:
A **Color choice** that defers picking a **Palette color** until the caller needs one.
_Avoid_: shuffle
