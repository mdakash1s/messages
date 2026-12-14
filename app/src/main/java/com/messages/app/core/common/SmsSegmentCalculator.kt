package com.messages.app.core.common

data class SmsSegmentInfo(
    val charCount: Int,
    val segmentCount: Int,
    val remainingInCurrentSegment: Int,
    val isUnicode: Boolean
)

/**
 * Computes SMS segment counts using GSM-7 vs UCS-2 encoding rules.
 */
object SmsSegmentCalculator {

    private const val GSM_7_BASIC =
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ ÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
    private const val GSM_7_EXTENDED = "^{}\\[~]|€"

    fun calculate(text: String): SmsSegmentInfo {
        if (text.isEmpty()) {
            return SmsSegmentInfo(
                charCount = 0,
                segmentCount = 1,
                remainingInCurrentSegment = 160,
                isUnicode = false
            )
        }

        var gsmSeptets = 0
        var isUnicode = false
        for (ch in text) {
            when {
                GSM_7_BASIC.indexOf(ch) >= 0 -> gsmSeptets += 1
                GSM_7_EXTENDED.indexOf(ch) >= 0 -> gsmSeptets += 2
                else -> {
                    isUnicode = true
                    break
                }
            }
        }

        return if (!isUnicode) {
            val segments = if (gsmSeptets <= 160) 1 else (gsmSeptets + 152) / 153
            val capacity = if (segments == 1) 160 else segments * 153
            SmsSegmentInfo(
                charCount = gsmSeptets,
                segmentCount = segments,
                remainingInCurrentSegment = capacity - gsmSeptets,
                isUnicode = false
            )
        } else {
            val length = text.length
            val segments = if (length <= 70) 1 else (length + 66) / 67
            val capacity = if (segments == 1) 70 else segments * 67
            SmsSegmentInfo(
                charCount = length,
                segmentCount = segments,
                remainingInCurrentSegment = capacity - length,
                isUnicode = true
            )
        }
    }
}
