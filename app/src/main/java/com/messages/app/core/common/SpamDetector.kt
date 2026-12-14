package com.messages.app.core.common

import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.SpamAssessment
import com.messages.app.domain.model.SpamRule

/**
 * Local on-device spam & blocked-sender evaluator.
 * Uses user rules + local pattern heuristics (no cloud/carrier claim).
 */
object SpamDetector {

    private val SHORTENED_URL_REGEX = Regex(
        "https?://(?:bit\\.ly|tinyurl\\.com|t\\.co|goo\\.gl|ow\\.ly|is\\.gd|cutt\\.ly|rb\\.gy|shorturl\\.at)/\\S+",
        RegexOption.IGNORE_CASE
    )
    private val ANY_URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

    private val HIGH_RISK_PHRASES = listOf(
        Regex("\\b(?:won|winner|claim\\s+your\\s+prize|lottery|jackpot|free\\s+gift\\s+card)\\b", RegexOption.IGNORE_CASE) to "Promotional prize/lottery lure",
        Regex("\\b(?:account\\s+(?:suspended|locked|compromised)|verify\\s+immediately|urgent\\s+action\\s+required)\\b", RegexOption.IGNORE_CASE) to "Urgency/phishing wording",
        Regex("\\b(?:crypto\\s+giveaway|double\\s+your\\s+bitcoin|guaranteed\\s+returns|wire\\s+transfer)\\b", RegexOption.IGNORE_CASE) to "Financial/crypto scam pattern",
        Regex("\\b(?:unclaimed\\s+package|customs\\s+fee|delivery\\s+attempt\\s+failed)\\b", RegexOption.IGNORE_CASE) to "Package delivery phishing pattern",
        Regex("\\b(?:click\\s+here\\s+now|act\\s+fast|limited\\s+time\\s+offer\\s+reply\\s+stop)\\b", RegexOption.IGNORE_CASE) to "Suspicious call-to-action"
    )

    fun evaluate(
        sender: String,
        body: String,
        blockedNumbers: List<BlockedNumber>,
        customRules: List<SpamRule>,
        heuristicsEnabled: Boolean = true
    ): SpamAssessment {
        val reasons = mutableListOf<String>()
        var score = 0f

        val senderKey = PhoneNumberNormalizer.matchingKey(sender)
        val isBlocked = blockedNumbers.any {
            PhoneNumberNormalizer.matchingKey(it.normalizedNumber) == senderKey && senderKey.isNotEmpty()
        }
        if (isBlocked) {
            reasons.add("Sender is in your blocked list")
            score += 1.0f
        }

        // Custom user-defined rules
        customRules.filter { it.isEnabled && it.pattern.isNotBlank() }.forEach { rule ->
            val matchedSender = rule.matchSender && matchesRule(sender, rule)
            val matchedBody = rule.matchBody && matchesRule(body, rule)
            if (matchedSender || matchedBody) {
                reasons.add("Matched custom filter: \"${rule.pattern}\"")
                score += 0.9f
            }
        }

        if (heuristicsEnabled && body.isNotBlank()) {
            // Skip heuristic flagging if it looks like a legitimate OTP message without suspicious URLs
            val hasOtp = OtpDetector.extractOtp(body) != null
            val hasShortUrl = SHORTENED_URL_REGEX.containsMatchIn(body)
            val hasAnyUrl = ANY_URL_REGEX.containsMatchIn(body)

            if (hasShortUrl) {
                score += 0.45f
                reasons.add("Contains shortened tracking/redirect URL")
            }

            for ((regex, description) in HIGH_RISK_PHRASES) {
                if (regex.containsMatchIn(body)) {
                    score += if (hasAnyUrl) 0.5f else 0.35f
                    reasons.add(description)
                }
            }

            if (hasOtp && !hasShortUrl && score < 0.7f) {
                score = (score - 0.25f).coerceAtLeast(0f)
            }
        }

        val clamped = score.coerceIn(0f, 1f)
        return SpamAssessment(
            isSpam = clamped >= 0.7f,
            confidence = clamped,
            reasons = reasons.distinct()
        )
    }

    private fun matchesRule(input: String, rule: SpamRule): Boolean {
        if (input.isBlank()) return false
        return if (rule.isRegex) {
            runCatching { Regex(rule.pattern, RegexOption.IGNORE_CASE).containsMatchIn(input) }
                .getOrDefault(false)
        } else {
            input.contains(rule.pattern, ignoreCase = true)
        }
    }
}
