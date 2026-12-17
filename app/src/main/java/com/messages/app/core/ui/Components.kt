package com.messages.app.core.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.messages.app.di.MessagesServiceLocator
import java.text.DateFormat as JavaDateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val AVATAR_PALETTE = listOf(
    Color(0xFF0F4C81),
    Color(0xFF0E7C66),
    Color(0xFF0284C7),
    Color(0xFF7C3AED),
    Color(0xFFB45309),
    Color(0xFFBE123C),
    Color(0xFF334155)
)

@Composable
fun ContactAvatar(
    nameOrAddress: String,
    photoUri: String? = null,
    size: Dp = 46.dp,
    isSelected: Boolean = false
) {
    val context = LocalContext.current
    val contactsDataSource = remember(context) {
        MessagesServiceLocator.getContainer(context).contactsDataSource
    }
    var bitmap by remember(photoUri) {
        mutableStateOf(contactsDataSource.getCachedAvatarBitmap(photoUri))
    }

    LaunchedEffect(photoUri) {
        if (!photoUri.isNullOrBlank() && bitmap == null) {
            bitmap = contactsDataSource.loadAvatarBitmap(photoUri)
        }
    }

    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val initial = remember(nameOrAddress) {
        nameOrAddress.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    }
    val bgColor = remember(nameOrAddress) {
        AVATAR_PALETTE[abs(nameOrAddress.hashCode()) % AVATAR_PALETTE.size]
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(size * 0.6f)
            )
        } else if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "Contact avatar for $nameOrAddress",
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = initial,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SimPillBadge(
    slotLabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = MessagesIcons.SimCard,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = slotLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DefaultSmsBanner(
    onSetDefaultClick: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = MessagesIcons.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Set Messages as default",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Required to receive incoming texts, mark read, and manage messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSetDefaultClick,
                        modifier = Modifier.testTag("banner_set_default_sms_button")
                    ) {
                        Text("Set default")
                    }
                    if (onDismiss != null) {
                        TextButton(onClick = onDismiss) {
                            Text("Later")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmsAccessRequiredBanner(
    onSetDefaultSmsClick: () -> Unit,
    onGrantOrSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = MessagesIcons.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Allow SMS access to load messages",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Set Messages as Default SMS or grant SMS access in Settings to show your phone's previous texts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSetDefaultSmsClick,
                        modifier = Modifier.testTag("banner_sms_access_set_default_button")
                    ) {
                        Text("Set Default")
                    }
                    OutlinedButton(
                        onClick = onGrantOrSettingsClick,
                        modifier = Modifier.testTag("banner_sms_access_grant_button")
                    ) {
                        Text("Allow SMS")
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    showIllustration: Boolean = true,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showIllustration) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = MessagesIcons.Forum,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun OtpQuickCopyPill(
    otpCode: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("copy_otp_chip"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Copy OTP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = otpCode,
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

object DateTimeFormatter {
    private data class DayBounds(
        val todayStart: Long,
        val yesterdayStart: Long,
        val tomorrowStart: Long,
        val yearStart: Long
    )

    private class FormatterHolder(
        val localeTag: String,
        val is24Hour: Boolean,
        val timeFormat: JavaDateFormat,
        val monthDayFormat: SimpleDateFormat,
        val monthDayYearShortFormat: SimpleDateFormat,
        val weekdayMonthDayFormat: SimpleDateFormat,
        val monthDayYearLongFormat: SimpleDateFormat,
        val fullDateFormat: SimpleDateFormat
    )

    @Volatile
    private var cachedBounds: DayBounds? = null

    private val threadLocalHolder = ThreadLocal<FormatterHolder>()

    private fun getDayBounds(): DayBounds {
        val now = System.currentTimeMillis()
        val existing = cachedBounds
        if (existing != null && now >= existing.todayStart && now < existing.tomorrowStart) {
            return existing
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStart = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 2)
        val tomorrowStart = cal.timeInMillis
        cal.timeInMillis = now
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val yearStart = cal.timeInMillis

        return DayBounds(
            todayStart = todayStart,
            yesterdayStart = yesterdayStart,
            tomorrowStart = tomorrowStart,
            yearStart = yearStart
        ).also { cachedBounds = it }
    }

    private fun getHolder(context: Context?): FormatterHolder {
        val locale = Locale.getDefault()
        val localeTag = locale.toLanguageTag()
        val is24Hour = context?.let { DateFormat.is24HourFormat(it) } ?: false
        val existing = threadLocalHolder.get()
        if (existing != null &&
            existing.localeTag == localeTag &&
            (context == null || existing.is24Hour == is24Hour)
        ) {
            return existing
        }
        val timeFmt = if (context != null) {
            DateFormat.getTimeFormat(context)
        } else {
            SimpleDateFormat("h:mm a", locale)
        }
        return FormatterHolder(
            localeTag = localeTag,
            is24Hour = is24Hour,
            timeFormat = timeFmt,
            monthDayFormat = SimpleDateFormat("MMM d", locale),
            monthDayYearShortFormat = SimpleDateFormat("MMM d, yy", locale),
            weekdayMonthDayFormat = SimpleDateFormat("EEEE, MMM d", locale),
            monthDayYearLongFormat = SimpleDateFormat("MMM d, yyyy", locale),
            fullDateFormat = SimpleDateFormat("EEE, MMM d, yyyy", locale)
        ).also { threadLocalHolder.set(it) }
    }

    fun formatConversationTime(context: Context, timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val bounds = getDayBounds()
        val holder = getHolder(context)
        return when {
            timestamp >= bounds.todayStart && timestamp < bounds.tomorrowStart ->
                holder.timeFormat.format(Date(timestamp))
            timestamp >= bounds.yesterdayStart && timestamp < bounds.todayStart ->
                "Yesterday"
            timestamp >= bounds.yearStart && timestamp < bounds.tomorrowStart ->
                holder.monthDayFormat.format(Date(timestamp))
            else ->
                holder.monthDayYearShortFormat.format(Date(timestamp))
        }
    }

    fun formatMessageTime(context: Context, timestamp: Long): String =
        getHolder(context).timeFormat.format(Date(timestamp))

    fun formatDateSeparator(timestamp: Long): String {
        val bounds = getDayBounds()
        val holder = getHolder(null)
        return when {
            timestamp >= bounds.todayStart && timestamp < bounds.tomorrowStart -> "Today"
            timestamp >= bounds.yesterdayStart && timestamp < bounds.todayStart -> "Yesterday"
            timestamp >= bounds.yearStart && timestamp < bounds.tomorrowStart ->
                holder.weekdayMonthDayFormat.format(Date(timestamp))
            else ->
                holder.monthDayYearLongFormat.format(Date(timestamp))
        }
    }

    fun formatFullDateTime(context: Context, timestamp: Long): String {
        val holder = getHolder(context)
        val date = Date(timestamp)
        val dateStr = holder.fullDateFormat.format(date)
        val timeStr = holder.timeFormat.format(date)
        return "$dateStr · $timeStr"
    }
}

fun copyToClipboard(context: Context, label: String, text: String, isSensitive: Boolean = false) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text).apply {
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
    }
    clipboard.setPrimaryClip(clip)
}
