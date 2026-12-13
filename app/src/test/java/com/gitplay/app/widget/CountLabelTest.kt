package com.gitplay.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class CountLabelTest {
    @Test
    fun unknownShowsADash() = assertEquals("–", countLabel(null))

    @Test
    fun smallNumbersShowAsTheyAre() {
        assertEquals("0", countLabel(0))
        assertEquals("42", countLabel(42))
        assertEquals("99", countLabel(99))
    }

    @Test
    fun largeNumbersAreCapped() {
        assertEquals("99+", countLabel(100))
        assertEquals("99+", countLabel(12345))
    }
}
