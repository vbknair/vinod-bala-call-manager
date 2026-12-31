package com.vinodbala.callmanager.data.contacts

object PhoneNumberNormalizer {
    /**
     * Normalizes a phone number to digits (preserving leading '+' if present),
     * and computes a trailing 10-digit key for reliable matching across country codes
     * (e.g., +91 98765 43210 vs 09876543210 vs 9876543210 on Samsung One UI).
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasPlus) "+$digits" else digits
    }

    fun matchKey(raw: String?): String {
        val digits = raw.orEmpty().filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun numbersMatch(a: String?, b: String?): Boolean {
        val normA = normalize(a)
        val normB = normalize(b)
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true
        val keyA = matchKey(a)
        val keyB = matchKey(b)
        return keyA.length >= 7 && keyA == keyB
    }
}
