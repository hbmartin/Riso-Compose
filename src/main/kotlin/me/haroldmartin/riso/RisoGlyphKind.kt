package me.haroldmartin.riso

/** The vector marks [RisoGlyph] can draw. */
public enum class RisoGlyphKind {
    /** A stroked arrow pointing up, with round caps. */
    ArrowUp,

    /** A stroked arrow pointing down, with round caps. */
    ArrowDown,

    /** A stroked arrow pointing toward the start, for Back: left, or right in a right-to-left layout. */
    ArrowBack,

    /** A stroked arrow pointing toward the end, for Next: right, or left in a right-to-left layout. */
    ArrowForward,

    /** A stroked X, with round caps. */
    Close,

    /** A stroked checkmark, with square caps. */
    Check,

    /**
     * A filled triangle pointing toward the end, for a closed [RisoDisclosure]: right, or left in a right-to-left
     * layout.
     */
    DisclosureCollapsed,

    /** A filled triangle pointing down, for an open [RisoDisclosure]. */
    DisclosureExpanded,

    /** A stroked circle around an exclamation mark, for a field in error. */
    Error,

    /**
     * Three filled dots in a row, for a control that opens a dialog or another screen, such as a [RisoActionRow], or
     * for [RisoLoadingState].
     */
    Ellipsis,
}
