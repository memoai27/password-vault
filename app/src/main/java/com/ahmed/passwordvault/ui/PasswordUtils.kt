package com.ahmed.passwordvault.ui

import java.security.SecureRandom

object PasswordGenerator {
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?/"

    fun generate(length: Int, uppercase: Boolean, digits: Boolean, symbols: Boolean): String {
        val poolBuilder = StringBuilder(LOWER)
        if (uppercase) poolBuilder.append(UPPER)
        if (digits) poolBuilder.append(DIGITS)
        if (symbols) poolBuilder.append(SYMBOLS)
        val pool = poolBuilder.toString()
        val random = SecureRandom()
        val result = StringBuilder(length)
        repeat(length) {
            result.append(pool[random.nextInt(pool.length)])
        }
        return result.toString()
    }
}

object PasswordStrength {
    /** 0..4 rough score used for the setup hint. */
    fun score(password: String): Int {
        if (password.isEmpty()) return 0
        var score = 0
        if (password.length >= 8) score++
        if (password.length >= 12) score++
        if (password.any { it.isLowerCase() } && password.any { it.isUpperCase() }) score++
        if (password.any { it.isDigit() } || password.any { !it.isLetterOrDigit() }) score++
        return score.coerceIn(0, 4)
    }
}
