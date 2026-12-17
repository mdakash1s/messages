package com.messages.app.core.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

enum class MessageLinkType {
    URL,
    EMAIL,
    PHONE,
    OTP
}

data class MessageLinkToken(
    val start: Int,
    val end: Int,
    val type: MessageLinkType,
    val value: String,
    val resolvedTarget: String
)

object MessageLinkParser {

    private val URL_REGEX = Regex(
        pattern = """(?i)(?:https?://|www\.)[^\s<>{}|\\^`"\[\]]+"""
    )

    private val EMAIL_REGEX = Regex(
        pattern = """[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""
    )

    private val PHONE_REGEX = Regex(
        pattern = """(?<!\w)(?:\+?\d[\d\s\-().]{6,16}\d)(?!\w)"""
    )

    private val DATE_LIKE_REGEX = Regex("""^\d{4}[-/]\d{1,2}[-/]\d{1,2}$|^\d{1,2}[-/]\d{1,2}[-/]\d{2,4}$""")

    fun extractLinks(text: String, detectedOtp: String? = null): List<MessageLinkToken> {
        if (text.isBlank()) return emptyList()
        val candidates = mutableListOf<MessageLinkToken>()

        URL_REGEX.findAll(text).forEach { match ->
            val raw = match.value.trimEnd('.', ',', '!', '?', ';', ':')
            if (raw.isNotEmpty()) {
                val end = match.range.first + raw.length
                val target = if (raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true)
                ) {
                    raw
                } else {
                    "https://$raw"
                }
                candidates.add(
                    MessageLinkToken(
                        start = match.range.first,
                        end = end,
                        type = MessageLinkType.URL,
                        value = raw,
                        resolvedTarget = target
                    )
                )
            }
        }

        EMAIL_REGEX.findAll(text).forEach { match ->
            candidates.add(
                MessageLinkToken(
                    start = match.range.first,
                    end = match.range.last + 1,
                    type = MessageLinkType.EMAIL,
                    value = match.value,
                    resolvedTarget = "mailto:${match.value}"
                )
            )
        }

        if (!detectedOtp.isNullOrBlank()) {
            val otpRegex = Regex("""(?<!\d)${Regex.escape(detectedOtp)}(?!\d)""")
            otpRegex.findAll(text).forEach { match ->
                candidates.add(
                    MessageLinkToken(
                        start = match.range.first,
                        end = match.range.last + 1,
                        type = MessageLinkType.OTP,
                        value = detectedOtp,
                        resolvedTarget = detectedOtp
                    )
                )
            }
        }

        PHONE_REGEX.findAll(text).forEach { match ->
            val raw = match.value.trim()
            if (DATE_LIKE_REGEX.matches(raw)) return@forEach
            val digits = raw.filter { it.isDigit() }
            if (digits.length in 7..15) {
                val dialDigits = if (raw.startsWith("+")) "+$digits" else digits
                candidates.add(
                    MessageLinkToken(
                        start = match.range.first,
                        end = match.range.first + raw.length,
                        type = MessageLinkType.PHONE,
                        value = raw,
                        resolvedTarget = "tel:$dialDigits"
                    )
                )
            }
        }

        val accepted = mutableListOf<MessageLinkToken>()
        val priorityOrder = candidates.sortedWith(
            compareBy<MessageLinkToken> {
                when (it.type) {
                    MessageLinkType.URL -> 0
                    MessageLinkType.EMAIL -> 1
                    MessageLinkType.OTP -> 2
                    MessageLinkType.PHONE -> 3
                }
            }.thenBy { it.start }
        )

        for (token in priorityOrder) {
            if (token.start >= token.end) continue
            val overlaps = accepted.any { existing ->
                token.start < existing.end && token.end > existing.start
            }
            if (!overlaps) {
                accepted.add(token)
            }
        }

        return accepted.sortedBy { it.start }
    }
}

@Composable
fun MessageBodyText(
    body: String,
    detectedOtp: String?,
    textColor: Color,
    linkColor: Color,
    fontScale: Float,
    style: TextStyle,
    onCopyOtp: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clampedScale = fontScale.coerceIn(0.85f, 1.35f)
    val scaledStyle = remember(style, clampedScale, textColor) {
        style.copy(
            color = textColor,
            fontSize = style.fontSize * clampedScale,
            lineHeight = style.lineHeight * clampedScale
        )
    }

    val tokens = remember(body, detectedOtp) {
        MessageLinkParser.extractLinks(body, detectedOtp)
    }

    val linkStyles = remember(linkColor) {
        TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium
            )
        )
    }

    val otpStyles = remember(linkColor) {
        TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline
            )
        )
    }

    val annotated: AnnotatedString = remember(body, tokens, linkStyles, otpStyles) {
        if (tokens.isEmpty()) {
            AnnotatedString(body)
        } else {
            buildAnnotatedString {
                append(body)
                tokens.forEachIndexed { idx, token ->
                    val styles = if (token.type == MessageLinkType.OTP) otpStyles else linkStyles
                    addLink(
                        clickable = LinkAnnotation.Clickable(
                            tag = "${token.type.name}_$idx",
                            styles = styles,
                            linkInteractionListener = {
                                when (token.type) {
                                    MessageLinkType.OTP -> onCopyOtp(token.resolvedTarget)
                                    MessageLinkType.URL -> {
                                        val opened = runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(token.resolvedTarget))
                                            )
                                        }.isSuccess
                                        if (!opened) {
                                            copyToClipboard(context, "Link", token.resolvedTarget)
                                            onShowMessage("Link copied to clipboard")
                                        }
                                    }
                                    MessageLinkType.EMAIL -> {
                                        val opened = runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_SENDTO, Uri.parse(token.resolvedTarget))
                                            )
                                        }.isSuccess
                                        if (!opened) {
                                            copyToClipboard(context, "Email", token.value)
                                            onShowMessage("Email copied to clipboard")
                                        }
                                    }
                                    MessageLinkType.PHONE -> {
                                        val opened = runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse(token.resolvedTarget))
                                            )
                                        }.isSuccess
                                        if (!opened) {
                                            copyToClipboard(context, "Phone", token.value)
                                            onShowMessage("Number copied to clipboard")
                                        }
                                    }
                                }
                            }
                        ),
                        start = token.start,
                        end = token.end
                    )
                }
            }
        }
    }

    Text(
        text = annotated,
        style = scaledStyle,
        modifier = modifier
    )
}
