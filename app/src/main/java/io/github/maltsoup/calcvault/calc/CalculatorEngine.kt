package io.github.maltsoup.calcvault.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

sealed interface EvalResult {
    data class Success(val value: Double) : EvalResult
    data class Failure(val message: String) : EvalResult
}

/**
 * Pure-Kotlin expression calculator.
 *
 * Supports: + − × ÷ ^, unary minus, parentheses, implicit multiplication (2π, 2(3+4)),
 * postfix % (calculator-style for +/-), factorial (!), π, e, scientific notation and
 * the functions sin, cos, tan, asin, acos, atan, ln, log, sqrt, abs.
 */
object CalculatorEngine {

    const val MAX_INPUT_LENGTH = 120

    private const val ERR_FORMAT = "Format error"
    private const val ERR_DIV_ZERO = "Can't divide by zero"
    private const val ERR_MATH = "Math error"

    private val FUNCTIONS = listOf(
        "asin", "acos", "atan", "sqrt", "sin", "cos", "tan", "log", "abs", "ln"
    )

    fun evaluate(rawExpression: String, degrees: Boolean = true): EvalResult {
        val expression = rawExpression.trim()
        if (expression.isEmpty() || expression.length > MAX_INPUT_LENGTH * 2) {
            return EvalResult.Failure(ERR_FORMAT)
        }
        return try {
            val balanced = autoCloseParentheses(expression)
            val tokens = Tokenizer(balanced).tokenize()
            val ast = Parser(tokens).parse()
            var value = Evaluator(degrees).eval(ast)
            if (value.isNaN() || value.isInfinite()) return EvalResult.Failure(ERR_MATH)
            if (value == 0.0) value = 0.0 // normalise -0.0
            EvalResult.Success(value)
        } catch (e: CalcException) {
            EvalResult.Failure(e.message ?: ERR_FORMAT)
        } catch (e: ArithmeticException) {
            EvalResult.Failure(ERR_MATH)
        } catch (e: NumberFormatException) {
            EvalResult.Failure(ERR_FORMAT)
        } catch (e: StackOverflowError) {
            EvalResult.Failure(ERR_MATH)
        }
    }

    /** Formats a double the way a hand-held / Google-style calculator does: up to 12 significant digits. */
    fun format(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ERR_MATH
        val v = if (value == 0.0) 0.0 else value
        val magnitude = abs(v)
        if (magnitude != 0.0 && (magnitude >= 1e12 || magnitude < 1e-9)) {
            val symbols = DecimalFormatSymbols(Locale.US)
            val df = DecimalFormat("0.#########E0", symbols)
            return df.format(v)
        }
        val rounded = BigDecimal(v).round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        val plain = rounded.toPlainString()
        return if (plain == "-0") "0" else plain
    }

    /** Appends any missing closing parentheses. */
    fun autoCloseParentheses(expression: String): String {
        var open = 0
        var close = 0
        for (ch in expression) {
            if (ch == '(') open++
            if (ch == ')') close++
        }
        if (open <= close) return expression
        return expression + ")".repeat(open - close)
    }

    /** True when the text is just a number (no operation to preview). */
    fun isBareNumber(expression: String): Boolean {
        if (expression.isEmpty()) return true
        return expression.all { it.isDigit() || it == '.' }
    }

    /** True when the typed text could be a vault PIN attempt. */
    fun isRawDigits(expression: String): Boolean =
        expression.isNotEmpty() && expression.all { it.isDigit() }

    // ---------------------------------------------------------------------------------------------
    // Tokenizer
    // ---------------------------------------------------------------------------------------------

    private enum class Tok {
        NUMBER, PLUS, MINUS, TIMES, DIVIDE, POWER, LPAREN, RPAREN, PERCENT, FACT, FUNC, PI, E, EOF
    }

    private data class Token(val type: Tok, val value: Double = 0.0, val text: String = "")

    private class CalcException(message: String) : RuntimeException(message)

    private class Tokenizer(private val s: String) {
        private var pos = 0

        fun tokenize(): List<Token> {
            val out = ArrayList<Token>()
            while (pos < s.length) {
                val c = s[pos]
                when {
                    c.isWhitespace() -> pos++
                    c.isDigit() || c == '.' -> out.add(readNumber())
                    c == '+' -> { out.add(Token(Tok.PLUS)); pos++ }
                    c == '-' || c == '\u2212' -> { out.add(Token(Tok.MINUS)); pos++ }
                    c == '*' || c == '\u00D7' || c == '\u00B7' -> { out.add(Token(Tok.TIMES)); pos++ }
                    c == '/' || c == '\u00F7' -> { out.add(Token(Tok.DIVIDE)); pos++ }
                    c == '^' -> { out.add(Token(Tok.POWER)); pos++ }
                    c == '(' -> { out.add(Token(Tok.LPAREN)); pos++ }
                    c == ')' -> { out.add(Token(Tok.RPAREN)); pos++ }
                    c == '%' -> { out.add(Token(Tok.PERCENT)); pos++ }
                    c == '!' -> { out.add(Token(Tok.FACT)); pos++ }
                    c == '\u03C0' -> { out.add(Token(Tok.PI)); pos++ }
                    c == '\u221A' -> { out.add(Token(Tok.FUNC, text = "sqrt")); pos++ }
                    c.isLetter() -> out.add(readWord())
                    else -> throw CalcException(ERR_FORMAT)
                }
            }
            out.add(Token(Tok.EOF))
            return out
        }

        private fun readNumber(): Token {
            val start = pos
            var digits = 0
            while (pos < s.length && s[pos].isDigit()) { pos++; digits++ }
            if (pos < s.length && s[pos] == '.') {
                pos++
                while (pos < s.length && s[pos].isDigit()) { pos++; digits++ }
            }
            if (digits == 0) throw CalcException(ERR_FORMAT)
            // Reject malformed runs like "1..2" or "1.2.3" instead of splitting them into implicit products.
            if (pos < s.length && s[pos] == '.') throw CalcException(ERR_FORMAT)
            // Optional exponent, but only when it really is scientific notation (2e3, 1E-4).
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                var p = pos + 1
                if (p < s.length && (s[p] == '+' || s[p] == '-')) p++
                val expStart = p
                while (p < s.length && s[p].isDigit()) p++
                if (p > expStart) {
                    pos = p
                }
            }
            val text = s.substring(start, pos)
            val value = text.toDoubleOrNull() ?: throw CalcException(ERR_FORMAT)
            return Token(Tok.NUMBER, value, text)
        }

        private fun readWord(): Token {
            // Functions first (so "sin" isn't read as s-i-n), then Euler's e.
            for (fn in FUNCTIONS) {
                if (s.startsWith(fn, pos)) {
                    pos += fn.length
                    return Token(Tok.FUNC, text = fn)
                }
            }
            if (s[pos] == 'e') {
                pos++
                return Token(Tok.E)
            }
            throw CalcException(ERR_FORMAT)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Parser (recursive descent → AST)
    // ---------------------------------------------------------------------------------------------

    private sealed interface Node
    private data class Num(val value: Double) : Node
    private data class Unary(val negative: Boolean, val operand: Node) : Node
    private data class Binary(val op: Char, val left: Node, val right: Node) : Node
    private data class Postfix(val op: Char, val operand: Node) : Node
    private data class Func(val name: String, val arg: Node) : Node

    private class Parser(private val tokens: List<Token>) {
        private var index = 0

        private fun peek(): Token = tokens[index]
        private fun next(): Token = tokens[index++]

        private fun match(type: Tok): Boolean {
            if (peek().type == type) {
                index++
                return true
            }
            return false
        }

        fun parse(): Node {
            if (peek().type == Tok.EOF) throw CalcException(ERR_FORMAT)
            val node = expression()
            if (peek().type != Tok.EOF) throw CalcException(ERR_FORMAT)
            return node
        }

        // expression := term (('+' | '-') term)*
        private fun expression(): Node {
            var left = term()
            while (true) {
                when (peek().type) {
                    Tok.PLUS -> { next(); left = Binary('+', left, term()) }
                    Tok.MINUS -> { next(); left = Binary('-', left, term()) }
                    else -> return left
                }
            }
        }

        // term := unary (('×' | '÷' | implicit) unary)*
        private fun term(): Node {
            var left = unary()
            while (true) {
                when (peek().type) {
                    Tok.TIMES -> { next(); left = Binary('\u00D7', left, unary()) }
                    Tok.DIVIDE -> { next(); left = Binary('\u00F7', left, unary()) }
                    // Implicit multiplication: 2π, 2(3+4), (1+2)(3+4), 2sin(30)
                    Tok.NUMBER, Tok.PI, Tok.E, Tok.FUNC, Tok.LPAREN ->
                        left = Binary('\u00D7', left, unary())
                    else -> return left
                }
            }
        }

        // unary := ('+' | '-') unary | power
        private fun unary(): Node {
            return when (peek().type) {
                Tok.MINUS -> { next(); Unary(true, unary()) }
                Tok.PLUS -> { next(); unary() }
                else -> power()
            }
        }

        // power := postfix ('^' unary)?   (right-associative; -2^2 = -(2^2))
        private fun power(): Node {
            val base = postfix()
            if (peek().type == Tok.POWER) {
                next()
                return Binary('^', base, unary())
            }
            return base
        }

        // postfix := primary ('!' | '%')*
        private fun postfix(): Node {
            var node = primary()
            while (true) {
                when (peek().type) {
                    Tok.PERCENT -> { next(); node = Postfix('%', node) }
                    Tok.FACT -> { next(); node = Postfix('!', node) }
                    else -> return node
                }
            }
        }

        // primary := NUMBER | π | e | '(' expression ')' | FUNC '(' expression ')'
        private fun primary(): Node {
            return when (peek().type) {
                Tok.NUMBER -> { Num(next().value) }
                Tok.PI -> { next(); Num(PI) }
                Tok.E -> { next(); Num(E) }
                Tok.LPAREN -> {
                    next()
                    val node = expression()
                    if (!match(Tok.RPAREN)) throw CalcException(ERR_FORMAT)
                    node
                }
                Tok.FUNC -> {
                    val fn = next().text
                    if (!match(Tok.LPAREN)) throw CalcException(ERR_FORMAT)
                    val arg = expression()
                    if (!match(Tok.RPAREN)) throw CalcException(ERR_FORMAT)
                    Func(fn, arg)
                }
                else -> throw CalcException(ERR_FORMAT)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Evaluator
    // ---------------------------------------------------------------------------------------------

    private class Evaluator(private val degrees: Boolean) {
        fun eval(node: Node): Double = when (node) {
            is Num -> node.value
            is Unary -> if (node.negative) -eval(node.operand) else eval(node.operand)
            is Postfix -> when (node.op) {
                '%' -> eval(node.operand) / 100.0
                '!' -> factorial(eval(node.operand))
                else -> throw CalcException(ERR_FORMAT)
            }
            is Func -> applyFunction(node.name, eval(node.arg))
            is Binary -> when (node.op) {
                '+' -> addOrSubtract(node, true)
                '-' -> addOrSubtract(node, false)
                '\u00D7' -> eval(node.left) * eval(node.right)
                '\u00F7' -> {
                    val l = eval(node.left)
                    val r = eval(node.right)
                    if (r == 0.0) throw CalcException(ERR_DIV_ZERO)
                    l / r
                }
                '^' -> {
                    val l = eval(node.left)
                    val r = eval(node.right)
                    Math.pow(l, r)
                }
                else -> throw CalcException(ERR_FORMAT)
            }
        }

        /** Calculator-style percent: 100 + 10% = 110, 50 - 10% = 45. */
        private fun addOrSubtract(node: Binary, plus: Boolean): Double {
            val left = eval(node.left)
            val rightNode = node.right
            val right = if (rightNode is Postfix && rightNode.op == '%') {
                left * eval(rightNode.operand) / 100.0
            } else {
                eval(rightNode)
            }
            return if (plus) left + right else left - right
        }

        private fun applyFunction(name: String, x: Double): Double = when (name) {
            "sin" -> cleanNearZero(sin(toRad(x)))
            "cos" -> cleanNearZero(cos(toRad(x)))
            "tan" -> cleanNearZero(tan(toRad(x)))
            "asin" -> {
                if (x < -1.0 || x > 1.0) throw CalcException(ERR_MATH)
                fromRad(asin(x))
            }
            "acos" -> {
                if (x < -1.0 || x > 1.0) throw CalcException(ERR_MATH)
                fromRad(acos(x))
            }
            "atan" -> fromRad(atan(x))
            "ln" -> {
                if (x <= 0.0) throw CalcException(ERR_MATH)
                ln(x)
            }
            "log" -> {
                if (x <= 0.0) throw CalcException(ERR_MATH)
                log10(x)
            }
            "sqrt" -> {
                if (x < 0.0) throw CalcException(ERR_MATH)
                sqrt(x)
            }
            "abs" -> abs(x)
            else -> throw CalcException(ERR_FORMAT)
        }

        private fun toRad(x: Double): Double = if (degrees) Math.toRadians(x) else x
        private fun fromRad(x: Double): Double = if (degrees) Math.toDegrees(x) else x

        /** Floating-point dust cleanup so sin(180°) prints 0 instead of 1.2e-16. */
        private fun cleanNearZero(value: Double): Double = if (abs(value) < 1e-12) 0.0 else value

        private fun factorial(x: Double): Double {
            if (x < 0.0 || x > 170.0 || x != floor(x)) throw CalcException(ERR_MATH)
            var result = 1.0
            var i = 2
            val n = x.toInt()
            while (i <= n) {
                result *= i
                i++
            }
            return result
        }
    }
}
