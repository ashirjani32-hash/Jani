package com.example.intelligence

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object MathEvaluator {

    fun normalizeSpokenMath(raw: String): String {
        var s = raw.lowercase()
        val replacements = listOf(
            "what is " to "",
            "calculate " to "",
            "solve " to "",
            "kitna hota hai" to "",
            "kitna hai" to "",
            "batao" to "",
            "equals" to "",
            "multiplied by" to "*",
            "divided by" to "/",
            "plus" to "+",
            "jama" to "+",
            "add" to "+",
            "minus" to "-",
            "ghata" to "-",
            "into" to "*",
            "times" to "*",
            "zarb" to "*",
            "guna" to "*",
            "x" to "*",
            "taqseem" to "/",
            "bhaag" to "/",
            "over" to "/",
            "power" to "^",
            "raised to" to "^",
            "square root of" to "sqrt(",
            "under root" to "sqrt("
        )
        for ((k, v) in replacements) {
            s = s.replace(k, " $v ")
        }
        return s.trim()
    }

    fun tryEvaluate(raw: String): Double? {
        val cleaned = normalizeSpokenMath(raw)
            .replace("=", "")
            .replace("?", "")
            .trim()
        if (cleaned.none { it.isDigit() }) return null
        // Extract mathematical expression candidate
        val exprChars = cleaned.filter {
            it.isDigit() || it in setOf('+', '-', '*', '/', '^', '.', '(', ')', '%') || it.isLetter() || it == ' '
        }.trim()
        if (exprChars.isBlank()) return null

        return try {
            val tokens = tokenize(exprChars)
            if (tokens.isEmpty()) return null
            val parser = Parser(tokens)
            val result = parser.parseExpression()
            if (parser.hasMore() || result.isNaN() || result.isInfinite()) null else result
        } catch (_: Exception) {
            null
        }
    }

    fun formatResult(value: Double): String {
        return if (value == value.toLong().toDouble() && abs(value) < 1e12) {
            value.toLong().toString()
        } else {
            String.format("%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    private sealed class Token {
        data class Num(val value: Double) : Token()
        data class Op(val op: Char) : Token()
        data class Func(val name: String) : Token()
        data object LParen : Token()
        data object RParen : Token()
    }

    private fun tokenize(input: String): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < input.length && (input[i].isDigit() || input[i] == '.')) i++
                    out.add(Token.Num(input.substring(start, i).toDouble()))
                }
                c.isLetter() -> {
                    val start = i
                    while (i < input.length && input[i].isLetter()) i++
                    when (val word = input.substring(start, i)) {
                        "pi" -> out.add(Token.Num(PI))
                        "e" -> out.add(Token.Num(kotlin.math.E))
                        "sqrt", "sin", "cos", "tan", "log", "ln", "abs" -> out.add(Token.Func(word))
                        else -> return emptyList()
                    }
                }
                c == '(' -> {
                    out.add(Token.LParen)
                    i++
                }
                c == ')' -> {
                    out.add(Token.RParen)
                    i++
                }
                c in setOf('+', '-', '*', '/', '^', '%') -> {
                    out.add(Token.Op(c))
                    i++
                }
                else -> return emptyList()
            }
        }
        return out
    }

    private class Parser(private val tokens: List<Token>) {
        private var pos = 0

        fun hasMore(): Boolean = pos < tokens.size

        fun parseExpression(): Double {
            var left = parseTerm()
            while (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && (t.op == '+' || t.op == '-')) {
                    pos++
                    val right = parseTerm()
                    left = if (t.op == '+') left + right else left - right
                } else break
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && (t.op == '*' || t.op == '/' || t.op == '%')) {
                    pos++
                    val right = parsePower()
                    left = when (t.op) {
                        '*' -> left * right
                        '/' -> if (right == 0.0) Double.NaN else left / right
                        '%' -> left % right
                        else -> left
                    }
                } else break
            }
            return left
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            if (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && t.op == '^') {
                    pos++
                    return base.pow(parsePower())
                }
            }
            return base
        }

        private fun parseUnary(): Double {
            if (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && t.op == '-') {
                    pos++
                    return -parseUnary()
                }
                if (t is Token.Op && t.op == '+') {
                    pos++
                    return parseUnary()
                }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (pos >= tokens.size) throw IllegalStateException("Unexpected end")
            return when (val t = tokens[pos]) {
                is Token.Num -> {
                    pos++
                    t.value
                }
                is Token.LParen -> {
                    pos++
                    val v = parseExpression()
                    if (pos < tokens.size && tokens[pos] is Token.RParen) pos++
                    v
                }
                is Token.Func -> {
                    pos++
                    val arg = if (pos < tokens.size && tokens[pos] is Token.LParen) {
                        pos++
                        val v = parseExpression()
                        if (pos < tokens.size && tokens[pos] is Token.RParen) pos++
                        v
                    } else {
                        parseUnary()
                    }
                    when (t.name) {
                        "sqrt" -> sqrt(arg)
                        "sin" -> sin(Math.toRadians(arg))
                        "cos" -> cos(Math.toRadians(arg))
                        "tan" -> tan(Math.toRadians(arg))
                        "log" -> log10(arg)
                        "ln" -> ln(arg)
                        "abs" -> abs(arg)
                        else -> Double.NaN
                    }
                }
                else -> throw IllegalStateException("Invalid token")
            }
        }
    }
}
