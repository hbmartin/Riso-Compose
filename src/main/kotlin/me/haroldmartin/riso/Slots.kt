package me.haroldmartin.riso

private const val PAIR_SIZE = 2
private const val TRIPLE_SIZE = 3

// What a layout with a fixed number of slots measures, one for each slot in order. Compose hands over as many as the
// layout's content has, so another number is a mistake in the layout itself.
internal fun <T> twoSlots(slots: List<T>): Pair<T, T> {
    check(slots.size == PAIR_SIZE) { "Expected $PAIR_SIZE slots, but got ${slots.size}" }
    return slots[0] to slots[1]
}

internal fun <T> threeSlots(slots: List<T>): Triple<T, T, T> {
    check(slots.size == TRIPLE_SIZE) { "Expected $TRIPLE_SIZE slots, but got ${slots.size}" }
    return Triple(first = slots[0], second = slots[1], third = slots[2])
}
