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

    /** A stroked plus, for an action that adds or creates something. */
    Plus,

    /** A stroked lens with a handle, for Search. */
    Search,

    /** A stroked gear, for Settings. */
    Settings,

    /** A stroked calendar page, for a date or an action that goes to one. */
    Calendar,

    /** A stroked pencil, for Edit. */
    Edit,

    /** A stroked bin, for Delete. */
    Delete,

    /** A stroked arrow going around clockwise, for Refresh. */
    Refresh,

    /** A right-pointing playback triangle in either layout direction. */
    Play,

    /** Two pause bars. */
    Pause,

    /** A solid stop square. */
    Stop,

    /** Three connected points for sharing. */
    Share,

    /** A dial with two hands. */
    Clock,

    /** A globe with a meridian and equator. */
    Globe,
}
