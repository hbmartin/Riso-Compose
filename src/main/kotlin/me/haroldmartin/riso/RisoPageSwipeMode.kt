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
