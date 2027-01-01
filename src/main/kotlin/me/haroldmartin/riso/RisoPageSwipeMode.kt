package me.haroldmartin.riso

/** How a vertical swipe in a [RisoPagedColumn] or a container configured with [RisoPaging] moves its content. */
public enum class RisoPageSwipeMode {
    /** Keep the page still and turn once when the swipe ends. */
    OnRelease,

    /** Follow the finger and settle instantly on a page at release. */
    FollowFinger,

    /** Leave vertical swipes to the surrounding UI. */
    PassThrough,
}

// A dialog has nothing around it to leave a swipe to, and its own scroll has no page buttons, so a swipe it passed on
// would leave what doesn't fit out of reach of touch.
internal fun RisoPaging.inDialog(): RisoPaging =
    if (swipeMode == RisoPageSwipeMode.PassThrough) copy(swipeMode = RisoPageSwipeMode.OnRelease) else this
