package com.messages.app.core.common

import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.SpamRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreEnginesUnitTest {

    @Test
    fun `phone normalizer matches formatted international and local numbers`() {
        assertEquals("+15551234567", PhoneNumberNormalizer.normalize("+1 (555) 123-4567"))
        assertEquals("5551234567", PhoneNumberNormalizer.matchingKey("+1 (555) 123-4567"))
        assertTrue(PhoneNumberNormalizer.areSameAddress("+1 555-123-4567", "(555) 123.4567"))
        assertEquals("AMZOTP", PhoneNumberNormalizer.normalize(" amzotp "))
        assertTrue(PhoneNumberNormalizer.isShortCodeOrAlphanumeric("AMZOTP"))
        assertTrue(PhoneNumberNormalizer.isShortCodeOrAlphanumeric("56161"))
        assertFalse(PhoneNumberNormalizer.isShortCodeOrAlphanumeric("+15551234567"))
    }

    @Test
    fun `otp detector extracts verification codes and ignores prices and years`() {
        assertEquals("482910", OtpDetector.extractOtp("Your Bank OTP is 482910. Valid for 5 minutes."))
        assertEquals("123456", OtpDetector.extractOtp("G-123456 is your Google verification code."))
        assertEquals("749201", OtpDetector.extractOtp("Use 749-201 as your one-time login passcode."))
        assertEquals("5920", OtpDetector.extractOtp("Verification PIN: 5920"))

        assertNull(OtpDetector.extractOtp("Thanks! Your payment of $1250 was received."))
        assertNull(OtpDetector.extractOtp("Let's meet on 12/13/2026 near 555-123-4567."))
        assertNull(OtpDetector.extractOtp("Happy New Year 2026!"))
    }

    @Test
    fun `spam detector catches blocked numbers custom rules and phishing lures`() {
        val blocked = listOf(BlockedNumber("+15550001111", "+1 555-000-1111", "Spam"))
        val rules = listOf(SpamRule(id = 1, pattern = "casino", isRegex = false, matchSender = true, matchBody = true))

        val blockedResult = SpamDetector.evaluate("5550001111", "Hi", blocked, rules)
        assertTrue(blockedResult.isSpam)

        val ruleResult = SpamDetector.evaluate("PROMO", "Best online casino bonus!", emptyList(), rules)
        assertTrue(ruleResult.isSpam)

        val phishingResult = SpamDetector.evaluate(
            "+19998887777",
            "Urgent action required: account suspended! Claim your prize at https://bit.ly/3xyz",
            emptyList(),
            emptyList(),
            heuristicsEnabled = true
        )
        assertTrue(phishingResult.isSpam)

        val safeOtp = SpamDetector.evaluate(
            "BANK",
            "Your verification code is 829104. Do not share it.",
            emptyList(),
            emptyList(),
            heuristicsEnabled = true
        )
        assertFalse(safeOtp.isSpam)
    }

    @Test
    fun `sms segment calculator computes gsm7 and unicode parts accurately`() {
        val singleGsm = SmsSegmentCalculator.calculate("Hello Messages!")
        assertEquals(1, singleGsm.segmentCount)
        assertFalse(singleGsm.isUnicode)

        val longGsm = SmsSegmentCalculator.calculate("A".repeat(161))
        assertEquals(2, longGsm.segmentCount)
        assertFalse(longGsm.isUnicode)

        val unicodeMsg = SmsSegmentCalculator.calculate("Hello 👋 " + "B".repeat(65))
        assertTrue(unicodeMsg.isUnicode)
        assertEquals(2, unicodeMsg.segmentCount)
    }
}
