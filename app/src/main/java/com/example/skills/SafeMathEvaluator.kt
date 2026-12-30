package com.example.skills

import java.util.Locale
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Safe recursive-descent arithmetic evaluator (no script engines or eval).
 * Handles +, -, *, /, ^, %, sqrt(...), parentheses, and common spoken phrasing.
 */
object SafeMathEvaluator {

    fun tryEvaluateSpokenMath(raw: String): String? {
        val cleaned = normalizeSpokenExpression(raw) ?: return null
        return try {
            val value = Parser(cleaned).parse()
            if (!value.isFinite()) return null
            val formatted = if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e12) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
            }
            "$cleaned = $formatted"
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeSpokenExpression(input: String): String? {
        var s = input.lowercase().trim()
            .replace(Regex("^(?:what is|what's|calculate|compute|solve|evaluate)\\s+"), "")
            .replace(Regex("[?=!]+$"), "")
            .trim()

        // Handle "X% of Y"
        Regex("^(\\d+(?:\\.\\d+)?)\\s*%\\s+of\\s+(\\d+(?:\\.\\d+)?)$").find(s)?.let { m ->
            return "(${m.groupValues[1]}/100)*${m.groupValues[2]}"
        }
        Regex("^(\\d+(?:\\.\\d+)?)\\s+percent\\s+of\\s+(\\d+(?:\\.\\d+)?)$").find(s)?.let { m ->
            return "(${m.groupValues[1]}/100)*${m.groupValues[2]}"
        }

        s = s
            .replace(Regex("\\bsquare root of\\b"), "sqrt")
            .replace(Regex("\\bmultiplied by\\b"), "*")
            .replace(Regex("\\btimes\\b"), "*")
            .replace(Regex("\\bdivided by\\b"), "/")
            .replace(Regex("\\bover\\b"), "/")
            .replace(Regex("\\bplus\\b"), "+")
            .replace(Regex("\\bminus\\b"), "-")
            .replace(Regex("\\bto the power of\\b"), "^")
            .replace(Regex("(?<=[\\d)])\\s*x\\s*(?=[\\d(])"), "*")
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", "")
            .replace(" ", "")

        // Require at least one operator or sqrt and only safe math characters.
        if (!s.contains(Regex("[+\\-*/^]|sqrt"))) return null
        if (!s.matches(Regex("^[0-9.+\\-*/^()%sqrt]+$"))) return null
        return s
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parse(): Double {
            val result = parseExpression()
            if (pos < src.length) throw IllegalArgumentException("Unexpected character")
            return result
        }

        private fun parseExpression(): Double {
            var left = parseTerm()
            while (pos < src.length) {
                left = when (src[pos]) {
                    '+' -> { pos++; left + parseTerm() }
                    '-' -> { pos++; left - parseTerm() }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (pos < src.length) {
                left = when (src[pos]) {
                    '*' -> { pos++; left * parsePower() }
                    '/' -> { pos++; val r = parsePower(); if (r == 0.0) Double.NaN else left / r }
                    '%' -> { pos++; left % parsePower() }
                    else -> break
                }
            }
            return left
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (pos < src.length && src[pos] == '^') {
                pos++
                base.pow(parsePower())
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            if (pos < src.length) {
                if (src[pos] == '+') { pos++; return parseUnary() }
                if (src[pos] == '-') { pos++; return -parseUnary() }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (src.startsWith("sqrt", pos)) {
                pos += 4
                return sqrt(parseUnary())
            }
            if (pos < src.length && src[pos] == '(') {
                pos++
                val v = parseExpression()
                if (pos >= src.length || src[pos] != ')') throw IllegalArgumentException("Unclosed paren")
                pos++
                return v
            }
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Expected number")
            return src.substring(start, pos).toDouble()
        }
    }
}
