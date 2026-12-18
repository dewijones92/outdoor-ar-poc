package com.dewijones.outdoorar.ar.text

import kotlin.math.abs

object FixedDecimal {
    fun format(
        value: Float,
        decimals: Int,
    ): String = format(value.toDouble(), decimals, abs(value).toString())

    fun format(
        value: Double,
        decimals: Int,
    ): String = format(value, decimals, abs(value).toString())

    private fun format(
        value: Double,
        decimals: Int,
        shortestMagnitude: String,
    ): String {
        require(decimals >= 0) { "decimals must be >= 0, got $decimals" }
        if (value.isNaN()) return "NaN"
        val sign = if (value < 0.0 || (value == 0.0 && 1.0 / value < 0.0)) "-" else ""
        if (value.isInfinite()) return "${sign}Infinity"
        val units =
            roundedUnits(ShortestDigits.of(shortestMagnitude), decimals).trimStart('0').padStart(decimals + 1, '0')
        val whole = units.dropLast(decimals)
        return if (decimals == 0) sign + whole else "$sign$whole.${units.takeLast(decimals)}"
    }

    private fun roundedUnits(
        shortest: ShortestDigits,
        decimals: Int,
    ): String {
        val digits = shortest.digits
        val cut = shortest.pointPosition + decimals
        return when {
            cut < 0 -> "0"
            cut >= digits.length -> digits + "0".repeat(cut - digits.length)
            digits[cut] >= '5' -> incremented(digits.substring(0, cut).ifEmpty { "0" })
            else -> digits.substring(0, cut).ifEmpty { "0" }
        }
    }

    private fun incremented(decimalDigits: String): String {
        val chars = decimalDigits.toCharArray()
        var index = chars.lastIndex
        while (index >= 0 && chars[index] == '9') {
            chars[index] = '0'
            index--
        }
        if (index < 0) return "1" + chars.concatToString()
        chars[index] = chars[index] + 1
        return chars.concatToString()
    }

    private class ShortestDigits(
        val digits: String,
        val pointPosition: Int,
    ) {
        companion object {
            fun of(text: String): ShortestDigits {
                val exponentIndex = text.indexOfFirst { it == 'e' || it == 'E' }
                val mantissa = if (exponentIndex < 0) text else text.substring(0, exponentIndex)
                val exponent = if (exponentIndex < 0) 0 else text.substring(exponentIndex + 1).removePrefix("+").toInt()
                val pointIndex = mantissa.indexOf('.')
                val wholePart = if (pointIndex < 0) mantissa else mantissa.substring(0, pointIndex)
                val fractionPart = if (pointIndex < 0) "" else mantissa.substring(pointIndex + 1)
                val allDigits = wholePart + fractionPart
                val firstSignificant = allDigits.indexOfFirst { it != '0' }
                if (firstSignificant < 0) return ShortestDigits(digits = "", pointPosition = 0)
                return ShortestDigits(
                    digits = allDigits.substring(firstSignificant).trimEnd('0'),
                    pointPosition = wholePart.length + exponent - firstSignificant,
                )
            }
        }
    }
}
