package me.haroldmartin.riso

/** Where a row places its mark, such as the ellipsis of a [RisoActionRow], relative to its content. */
public enum class RisoMarkPosition {
    /**
     * Before the content: on the left, or on the right in a right-to-left layout. With the default
     * [RisoLayoutTokens], the content then lines up with the labels of checkbox and radio rows, whose
     * marks are as wide.
     */
    Start,

    /** At the far end of the row: on the right, or on the left in a right-to-left layout. */
    End,
}
