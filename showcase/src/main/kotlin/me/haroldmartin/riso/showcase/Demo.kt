package me.haroldmartin.riso.showcase

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable

internal enum class Demo(val title: String, val content: @Composable ColumnScope.() -> Unit) {
    Button("RisoButton", { ButtonDemo() }),
    IconButton("RisoIconButton", { IconButtonDemo() }),
    FloatingActionButton("RisoFloatingActionButton", { FloatingActionButtonDemo() }),
    Link("RisoLink", { LinkDemo() }),
    ActionRow("RisoActionRow", { ActionRowDemo() }),
    Checkbox("RisoCheckbox", { CheckboxDemo() }),
    CheckboxRow("RisoCheckboxRow", { CheckboxRowDemo() }),
    Switch("RisoSwitch", { SwitchDemo() }),
    SwitchRow("RisoSwitchRow", { SwitchRowDemo() }),
    RadioButton("RisoRadioButton", { RadioButtonDemo() }),
    RadioRow("RisoRadioRow", { RadioRowDemo() }),
    RadioGroup("RisoRadioGroup", { RadioGroupDemo() }),
    ChoiceButton("RisoChoiceButton", { ChoiceButtonDemo() }),
    OptionGroup("RisoOptionGroup", { OptionGroupDemo() }),
    TextField("RisoTextField", { TextFieldDemo() }),
    Stepper("RisoStepper", { StepperDemo() }),
    ColorChooser("RisoColorChooser", { ColorChooserDemo() }),
    Surface("RisoSurface", { SurfaceDemo() }),
    Card("RisoCard", { CardDemo() }),
    Disclosure("RisoDisclosure", { DisclosureDemo() }),
    DisclosureRow("RisoDisclosureRow", { DisclosureRowDemo() }),
    ExpandableSection("RisoExpandableSection", { ExpandableSectionDemo() }),
    Glyph("RisoGlyph", { GlyphDemo() }),
    Scaffold("RisoScaffold", { ScaffoldDemo() }),
    AdaptivePaneLayout("RisoAdaptivePaneLayout", { AdaptivePaneLayoutDemo() }),
    Dialog("RisoDialog", { DialogDemo() }),
    PickerDialog("RisoPickerDialog", { PickerDialogDemo() }),
    VerticalScroll("risoVerticalScroll", { VerticalScrollDemo() }),
    HideSystemBars("RisoHideSystemBars", { HideSystemBarsDemo() }),
}
