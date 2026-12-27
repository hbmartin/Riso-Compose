package me.haroldmartin.riso

/** How a [RisoDialog] sizes itself vertically within [RisoLayoutTokens.dialogHeightFraction]. */
public enum class RisoDialogHeight {
    /** Sizes to its content, up to [RisoLayoutTokens.dialogHeightFraction] of the window height. */
    FitContent,

    /** Fills [RisoLayoutTokens.dialogHeightFraction] of the window height. */
    Fill,
}
