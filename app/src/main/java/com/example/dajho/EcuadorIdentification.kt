package com.example.dajho

object EcuadorIdentification {
    fun isValid(value: String): Boolean {
        val digits = value.trim()
        return when (digits.length) {
            10 -> isValidCedula(digits)
            13 -> isValidRuc(digits)
            else -> false
        }
    }

    fun isValidCedula(value: String): Boolean {
        if (!value.matches(Regex("\\d{10}"))) return false
        val province = value.substring(0, 2).toInt()
        val third = value[2] - '0'
        if (province !in 1..24 && province != 30 || third > 5) return false

        val sum = value.take(9).mapIndexed { index, char ->
            val product = (char - '0') * if (index % 2 == 0) 2 else 1
            if (product > 9) product - 9 else product
        }.sum()
        val checkDigit = (10 - (sum % 10)) % 10
        return checkDigit == value[9] - '0'
    }

    private fun isValidRuc(value: String): Boolean {
        if (!value.matches(Regex("\\d{13}")) || value.takeLast(3) != "001") return false
        return when (value[2]) {
            in '0'..'5' -> isValidCedula(value.take(10))
            '9' -> isValidWithWeights(value, intArrayOf(4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2), 10)
            '6' -> isValidWithWeights(value, intArrayOf(3, 2, 7, 6, 5, 4, 3, 2), 9)
            else -> false
        }
    }

    private fun isValidWithWeights(value: String, weights: IntArray, checkIndex: Int): Boolean {
        val sum = weights.indices.sumOf { index -> (value[index] - '0') * weights[index] }
        val remainder = sum % 11
        val checkDigit = if (remainder == 0) 0 else 11 - remainder
        return checkDigit == value[checkIndex] - '0'
    }
}
