package io.github.maltsoup.calcvault.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorEngineTest {

    private fun evalText(expression: String, degrees: Boolean = true): String {
        return when (val result = CalculatorEngine.evaluate(expression, degrees)) {
            is EvalResult.Success -> CalculatorEngine.format(result.value)
            is EvalResult.Failure -> "ERR:" + result.message
        }
    }

    private fun assertEval(expected: String, expression: String, degrees: Boolean = true) {
        assertEquals(expression, expected, evalText(expression, degrees))
    }

    @Test
    fun basicArithmeticAndPrecedence() {
        assertEval("14", "2+3×4")
        assertEval("20", "(2+3)×4")
        assertEval("2.5", "10÷4")
        assertEval("7", "10-3")
        assertEval("9", "2+3+4")
        assertEval("-6", "2-8")
        assertEval("0.3", "0.1+0.2")
        assertEval("2.5", "5/2")
        assertEval("-7", "2*-3-1")
    }

    @Test
    fun unaryMinusAndPowers() {
        assertEval("-4", "-2^2")
        assertEval("4", "(-2)^2")
        assertEval("512", "2^3^2")
        assertEval("0.125", "2^-3")
        assertEval("8", "2^3")
        assertEval("1", "2^0")
        assertEval("-0.5", "-1÷2")
    }

    @Test
    fun implicitMultiplication() {
        assertEval("14", "2(3+4)")
        assertEval("21", "(1+2)(3+4)")
        assertEval("6.28318530718", "2π")
        assertEval("0.5", "sin(30)")
        assertEval("6", "2(3)")
        assertEval("6", "(2)(3)")
        assertEval("2000", "2e3")
        assertEval("5.43656365692", "2e")
    }

    @Test
    fun percentagesWorkLikeACalculator() {
        assertEval("110", "100+10%")
        assertEval("45", "50-10%")
        assertEval("0.1", "10%")
        assertEval("20", "200×10%")
        assertEval("115.5", "100+5%+10%")
    }

    @Test
    fun scientificFunctionsAndConstants() {
        assertEval("0.5", "sin(30)")
        assertEval("0", "sin(180)")
        assertEval("1", "cos(0)")
        assertEval("0", "cos(90)")
        assertEval("1", "tan(45)")
        assertEval("1", "sin(π÷2)", degrees = false)
        assertEval("90", "asin(1)")
        assertEval("0", "acos(1)")
        assertEval("45", "atan(1)")
        assertEval("1", "ln(e)")
        assertEval("3", "log(1000)")
        assertEval("5", "√(25)")
        assertEval("5", "sqrt(25)")
        assertEval("7", "abs(-7)")
        assertEval("3.14159265359", "π")
    }

    @Test
    fun factorials() {
        assertEval("120", "5!")
        assertEval("1", "0!")
        assertEval("12", "3!×2")
        assertEval("ERR:Math error", "(-1)!")
        assertEval("ERR:Math error", "2.5!")
    }

    @Test
    fun autoClosingParentheses() {
        assertEval("0.5", "sin(30")
        assertEval("14", "2×(3+4")
        assertEval("9", "(1+2)×(2+1")
        assertEval("ERR:Format error", "2+3)")
    }

    @Test
    fun errorsAreReportedNotThrown() {
        assertEval("ERR:Can't divide by zero", "1÷0")
        assertEval("ERR:Can't divide by zero", "5/(3-3)")
        assertEval("ERR:Format error", "2+")
        assertEval("ERR:Format error", "×5")
        assertEval("ERR:Format error", "abc")
        assertEval("ERR:Format error", "")
        assertEval("ERR:Format error", "1..2")
        assertEval("ERR:Math error", "ln(0)")
        assertEval("ERR:Math error", "log(-5)")
        assertEval("ERR:Math error", "sqrt(-4)")
        assertEval("ERR:Math error", "asin(2)")
    }

    @Test
    fun formattingMatchesCalculatorStyle() {
        assertEquals("0", CalculatorEngine.format(-0.0))
        assertEquals("2.5", CalculatorEngine.format(2.5))
        assertEquals("0.333333333333", CalculatorEngine.format(1.0 / 3.0))
        assertEquals("1E12", CalculatorEngine.format(1e12))
        assertEquals("1E-10", CalculatorEngine.format(1e-10))
        assertEquals("0.000000001", CalculatorEngine.format(1e-9))
        assertEquals("123456789012", CalculatorEngine.format(123456789011.6))
        assertEquals("1.23456789E15", CalculatorEngine.format(1234567890123456.0))
    }

    @Test
    fun roundTripThroughFormattedResult() {
        val first = CalculatorEngine.evaluate("1÷3")
        assertTrue(first is EvalResult.Success)
        val text = CalculatorEngine.format((first as EvalResult.Success).value)
        assertEquals("0.333333333333", text)
        // A formatted scientific result must still parse and format consistently.
        assertEquals("9.9E12", evalText("9.9E12+1"))
        assertEquals("990000000001", evalText("990000000000+1"))
    }

    @Test
    fun pinCandidatesAreDetected() {
        assertTrue(CalculatorEngine.isRawDigits("1234"))
        assertTrue(CalculatorEngine.isRawDigits("012345"))
        assertTrue(!CalculatorEngine.isRawDigits("1234+"))
        assertTrue(!CalculatorEngine.isRawDigits("12.34"))
        assertTrue(CalculatorEngine.isBareNumber("1234"))
        assertTrue(!CalculatorEngine.isBareNumber("12+3"))
    }
}
