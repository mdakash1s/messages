package com.messages.app.core.common

object PhoneNumberNormalizer {

    private val NON_PHONE_CHARS = Regex("[\\s\\-().]")
    private const val CACHE_CAPACITY = 2048

    private val normalizeCache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > CACHE_CAPACITY
    }

    private val matchingKeyCache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > CACHE_CAPACITY
    }

    /**
     * Normalizes an address for storage and comparison.
     * - Alphanumeric sender IDs (e.g., "AMZOTP", "HDFC-BK") are trimmed and uppercased.
     * - Numeric phone numbers preserve leading '+' and digits only.
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        synchronized(normalizeCache) {
            normalizeCache[raw]?.let { return it }
        }
        val trimmed = raw.trim()
        val hasLetters = trimmed.any { it.isLetter() }
        val result = if (hasLetters) {
            trimmed.uppercase()
        } else {
            val hasPlus = trimmed.startsWith("+")
            val digits = trimmed.filter { it.isDigit() }
            when {
                digits.isEmpty() -> trimmed
                hasPlus -> "+$digits"
                else -> digits
            }
        }
        synchronized(normalizeCache) {
            normalizeCache[raw] = result
        }
        return result
    }

    /**
     * Returns a canonical comparison key so "+1 (555) 123-4567" matches "5551234567"
     * and "0015551234567", while keeping shortcodes and alphanumeric senders distinct.
     */
    fun matchingKey(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        synchronized(matchingKeyCache) {
            matchingKeyCache[raw]?.let { return it }
        }
        val normalized = normalize(raw)
        val result = when {
            normalized.isEmpty() -> ""
            normalized.any { it.isLetter() } -> normalized
            else -> {
                val digitsOnly = normalized.filter { it.isDigit() }
                if (digitsOnly.length >= 10) digitsOnly.takeLast(10) else digitsOnly
            }
        }
        synchronized(matchingKeyCache) {
            matchingKeyCache[raw] = result
        }
        return result
    }

    fun areSameAddress(a: String?, b: String?): Boolean {
        val keyA = matchingKey(a)
        val keyB = matchingKey(b)
        return keyA.isNotEmpty() && keyA == keyB
    }

    fun isShortCodeOrAlphanumeric(raw: String?): Boolean {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return false
        if (normalized.any { it.isLetter() }) return true
        val digits = normalized.filter { it.isDigit() }
        return digits.length in 3..6
    }

    fun isValidDialableRecipient(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val stripped = trimmed.replace(NON_PHONE_CHARS, "")
        val digits = stripped.filter { it.isDigit() }
        return digits.length >= 3 && stripped.all { it.isDigit() || it == '+' || it == '*' || it == '#' }
    }
}
