package io.github.maltsoup.calcvault.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorHelpersTest {

    @Test
    fun prettyKeepsScientificExponentMinus() {
        assertEquals("1E-10", pretty("1E-10"))
        assertEquals("1.5E-3×2", pretty("1.5E-3*2"))
        assertEquals("3−2÷4", pretty("3-2/4"))
        assertEquals("2×π", pretty("2*π"))
    }

    @Test
    fun previewShowsLiveResults() {
        assertEquals("14", computePreview("2+3*4", true, false))
        assertEquals("0.5", computePreview("sin(30)", true, false))
        assertEquals("15", computePreview("12+3+", true, false))
        assertEquals("1", computePreview("2^0", true, false))
        assertEquals("110", computePreview("100+10%", true, false))
    }

    @Test
    fun previewStaysQuietWhenItShould() {
        assertNull(computePreview("", true, false))
        assertNull(computePreview("1234", true, false))
        assertNull(computePreview("-12.5", true, false))
        assertNull(computePreview("42", true, true)) // already evaluated
        assertNull(computePreview("1÷0", true, false)) // real error, not just incomplete
        assertNull(computePreview("-", true, false))
    }
}
