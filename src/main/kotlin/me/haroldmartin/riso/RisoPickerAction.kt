package me.haroldmartin.riso

/**
 * An action in a [RisoPickerDialog] footer.
 *
 * @property label The localized, possibly multiline button text.
 * @property onClick Called when activated. The caller decides whether to close the dialog.
 * @property enabled Whether the action can be activated.
 */
public data class RisoPickerAction(
    public val label: String,
    public val onClick: () -> Unit,
    @Suppress("BooleanPropertyNaming")
    public val enabled: Boolean = true,
)
