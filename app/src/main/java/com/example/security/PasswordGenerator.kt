package com.example.security

import java.security.SecureRandom

enum class PasswordStrength(val label: String, val score: Float) {
    WEAK("Weak", 0.25f),
    FAIR("Fair", 0.5f),
    STRONG("Strong", 0.78f),
    EXCELLENT("Excellent", 1.0f)
}

data class PasswordGenOptions(
    val length: Int = 16,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true
)

object PasswordGenerator {
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#$%^&*-_+=?"
    private val secureRandom = SecureRandom()

    fun generate(options: PasswordGenOptions = PasswordGenOptions()): String {
        val pools = buildList {
            if (options.includeUppercase) add(UPPER)
            if (options.includeLowercase) add(LOWER)
            if (options.includeDigits) add(DIGITS)
            if (options.includeSymbols) add(SYMBOLS)
        }.ifEmpty { listOf(LOWER, DIGITS) }

        val targetLength = options.length.coerceIn(8, 32)
        val resultChars = MutableList(targetLength) { ' ' }
        val combinedPool = pools.joinToString("")

        // Guarantee at least one character from every selected pool
        var index = 0
        for (pool in pools) {
            if (index < targetLength) {
                resultChars[index++] = pool[secureRandom.nextInt(pool.length)]
            }
        }
        while (index < targetLength) {
            resultChars[index++] = combinedPool[secureRandom.nextInt(combinedPool.length)]
        }

        // Fisher-Yates shuffle using SecureRandom
        for (i in resultChars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = resultChars[i]
            resultChars[i] = resultChars[j]
            resultChars[j] = tmp
        }
        return resultChars.joinToString("")
    }

    fun evaluateStrength(password: String): PasswordStrength {
        if (password.length < 8) return PasswordStrength.WEAK
        var variety = 0
        if (password.any { it.isUpperCase() }) variety++
        if (password.any { it.isLowerCase() }) variety++
        if (password.any { it.isDigit() }) variety++
        if (password.any { !it.isLetterOrDigit() }) variety++

        val points = when {
            password.length >= 16 -> 3
            password.length >= 12 -> 2
            password.length >= 8 -> 1
            else -> 0
        } + variety

        return when {
            points >= 6 -> PasswordStrength.EXCELLENT
            points >= 5 -> PasswordStrength.STRONG
            points >= 3 -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }
}
