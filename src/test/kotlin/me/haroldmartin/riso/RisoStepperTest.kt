package me.haroldmartin.riso

import org.junit.Assert.assertEquals
import org.junit.Test

class RisoStepperTest {
    @Test
    fun `stepping past Int bounds clamps instead of wrapping`() {
        assertEquals(Int.MAX_VALUE, steppedValue(value = Int.MAX_VALUE - 1, delta = 2, range = 0..Int.MAX_VALUE))
        assertEquals(Int.MIN_VALUE, steppedValue(value = Int.MIN_VALUE + 1, delta = -2, range = Int.MIN_VALUE..0))
    }

    @Test
    fun `stepping from outside the range lands inside it`() {
        assertEquals(5, steppedValue(value = 10, delta = -1, range = 0..5))
        assertEquals(0, steppedValue(value = -10, delta = 1, range = 0..5))
    }

    @Test
    fun `stepping inside the range moves by the delta`() {
        assertEquals(3, steppedValue(value = 1, delta = 2, range = 0..5))
        assertEquals(0, steppedValue(value = 1, delta = -2, range = 0..5))
    }
}
