package com.messages.app.core.common

/**
 * Local, privacy-preserving OTP extractor.
 * Never logs, persists, or transmits detected codes.
 */
object OtpDetector {

    private val OTP_CONTEXT_KEYWORDS = Regex(
        pattern = "\\b(otp|code|pin|verification|verify|passcode|pass\\s*code|auth|authentication|security|one[-\\s]?time|login|log[-\\s]?in|sign[-\\s]?in|confirm|confirmation|2fa|mfa|token|secret)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val NEGATIVE_CONTEXT_NEARBY = Regex(
        pattern = "(?:\\$|€|£|₹|USD|EUR|INR|Rs\\.?)\\s*\\d|\\d\\s*(?:USD|EUR|INR|GB|MB|KB|km|mi|kg|lbs|%|pm|am)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val GOOGLE_PREFIX_OTP = Regex("\\bG-(\\d{4,8})\\b")
    private val HYPHENATED_OTP = Regex("\\b(\\d{3}-\\d{3})\\b")
    private val EXPLICIT_KEYWORD_BEFORE_CODE = Regex(
        pattern = "(?:otp|code|pin|passcode|token|verification\\s+code)\\s*(?:is|:|-|=|\\s)\\s*([0-9]{4,8})\\b",
        option = RegexOption.IGNORE_CASE
    )
    private val CODE_BEFORE_KEYWORD = Regex(
        pattern = "\\b([0-9]{4,8})\\s+(?:is\\s+your|is\\s+the)\\s+(?:otp|verification|security|login|one[-\\s]?time|passcode|code)\\b",
        option = RegexOption.IGNORE_CASE
    )
    private val GENERAL_NUMERIC_CANDIDATE = Regex("\\b(\\d{4,8})\\b")
    private val DATE_LIKE = Regex("\\b\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}\\b")
    private val PHONE_LIKE = Regex("(?:\\+?\\d{1,3}[\\s-]?)?\\(?\\d{3}\\)?[\\s.-]\\d{3}[\\s.-]\\d{4}")

    fun extractOtp(messageBody: String?): String? {
        if (messageBody.isNullOrBlank()) return null
        val text = messageBody.trim()
        if (text.length > 600) return null

        // 1. High-confidence Google-style prefix e.g. G-123456
        GOOGLE_PREFIX_OTP.find(text)?.let { return it.groupValues[1] }

        // Must have OTP context for other patterns
        if (!OTP_CONTEXT_KEYWORDS.containsMatchIn(text)) return null

        // 2. Explicit "OTP is 123456" / "code: 4829"
        EXPLICIT_KEYWORD_BEFORE_CODE.find(text)?.let { match ->
            val candidate = match.groupValues[1]
            if (!isLikelyYearOrFalsePositive(candidate, text, match.range)) {
                return candidate
            }
        }

        // 3. Explicit "482910 is your verification code"
        CODE_BEFORE_KEYWORD.find(text)?.let { match ->
            val candidate = match.groupValues[1]
            if (!isLikelyYearOrFalsePositive(candidate, text, match.range)) {
                return candidate
            }
        }

        // 4. Hyphenated 6-digit code e.g. 482-910
        HYPHENATED_OTP.find(text)?.let { match ->
            return match.groupValues[1].replace("-", "")
        }

        // 5. Fallback numeric candidate within OTP-context message
        val maskedText = text
            .replace(DATE_LIKE, " ")
            .replace(PHONE_LIKE, " ")

        val candidates = GENERAL_NUMERIC_CANDIDATE.findAll(maskedText)
            .filter { match -> !isLikelyYearOrFalsePositive(match.groupValues[1], maskedText, match.range) }
            .map { it.groupValues[1] }
            .toList()

        // Prefer 6-digit, then 4/5/7/8-digit
        return candidates.firstOrNull { it.length == 6 }
            ?: candidates.firstOrNull { it.length in 4..8 }
    }

    private fun isLikelyYearOrFalsePositive(code: String, fullText: String, range: IntRange): Boolean {
        val asInt = code.toIntOrNull()
        if (code.length == 4 && asInt != null && asInt in 1990..2035) {
            // Only reject year-like 4-digit numbers if not explicitly preceded by "OTP/PIN/code"
            val prefixStart = (range.first - 14).coerceAtLeast(0)
            val prefix = fullText.substring(prefixStart, range.first)
            if (!OTP_CONTEXT_KEYWORDS.containsMatchIn(prefix)) {
                return true
            }
        }
        val windowStart = (range.first - 6).coerceAtLeast(0)
        val windowEnd = (range.last + 6).coerceAtMost(fullText.length)
        val window = fullText.substring(windowStart, windowEnd)
        return NEGATIVE_CONTEXT_NEARBY.containsMatchIn(window)
    }
}
