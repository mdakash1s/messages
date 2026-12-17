package com.messages.app.presentation.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.messages.app.core.common.AppLockHelper
import com.messages.app.core.ui.MessagesIcons
import com.messages.app.core.ui.accentSeedColor
import com.messages.app.domain.model.AccentPalette
import com.messages.app.domain.model.NotificationPrivacy
import com.messages.app.domain.model.SimInfo
import com.messages.app.domain.model.ThemeMode
import com.messages.app.domain.model.UserPreferences
import com.messages.app.presentation.lock.PinSetupDialog
import com.messages.app.presentation.main.MainUiState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Screen 14: Settings Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onOpenArchived: () -> Unit,
    onOpenScheduled: () -> Unit,
    onOpenSpamBlocked: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSimSettings: () -> Unit,
    onOpenDefaultSmsRole: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onToggleSpamFilter: (Boolean) -> Unit,
    onToggleOtpHighlight: (Boolean) -> Unit,
    onBack: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit = {},
    onAppLockTimeoutChange: (Int) -> Unit = {},
    onSetAppPin: (String) -> Unit = {},
    onClearAppPin: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val fragmentActivity = remember(context) { context.findFragmentActivity() }
    val prefs = uiState.preferences
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var enableLockAfterPinSetup by remember { mutableStateOf(false) }
    val canBiometric = remember(context) { AppLockHelper.canUseDeviceBiometricOrCredential(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsRowItem(
                icon = MessagesIcons.Archive,
                title = "Archived",
                subtitle = "${uiState.archivedConversations.size} archived conversation(s)",
                onClick = onOpenArchived,
                testTag = "settings_archived"
            )
            SettingsRowItem(
                icon = MessagesIcons.Schedule,
                title = "Scheduled SMS",
                subtitle = "${uiState.scheduledMessages.size} scheduled message(s)",
                onClick = onOpenScheduled,
                testTag = "settings_scheduled"
            )
            SettingsRowItem(
                icon = Icons.Rounded.Lock,
                title = "Spam & Blocked",
                subtitle = "${uiState.spamConversations.size} spam · ${uiState.blockedNumbers.size} blocked · ${uiState.spamRules.size} rules",
                onClick = onOpenSpamBlocked,
                testTag = "settings_spam_blocked"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            SettingsRowItem(
                icon = MessagesIcons.Sms,
                title = "Default SMS App",
                subtitle = if (uiState.permissionState.isDefaultSmsApp) "Active default app" else "Tap to set as default",
                onClick = onOpenDefaultSmsRole,
                testTag = "settings_default_sms"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            SettingsRowItem(
                icon = MessagesIcons.Palette,
                title = "Theme & Appearance",
                subtitle = buildString {
                    append(prefs.themeMode.name.lowercase().replaceFirstChar { it.uppercase() })
                    if (prefs.amoledBlackEnabled) append(" (AMOLED)")
                    append(" · ${prefs.accentPalette.label}")
                },
                onClick = onOpenTheme,
                testTag = "settings_theme"
            )
            SettingsRowItem(
                icon = Icons.Rounded.Notifications,
                title = "Notifications & Privacy",
                subtitle = if (prefs.notificationsEnabled) prefs.notificationPrivacy.label else "Muted",
                onClick = onOpenNotifications,
                testTag = "settings_notifications"
            )
            SettingsRowItem(
                icon = MessagesIcons.SimCard,
                title = "SIM Cards & Sending",
                subtitle = if (uiState.activeSims.isEmpty()) "System default SIM" else "${uiState.activeSims.size} active SIM(s)",
                onClick = onOpenSimSettings,
                testTag = "settings_sim"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            SettingsSwitchItem(
                icon = MessagesIcons.Pin,
                title = "OTP Detection",
                subtitle = "Highlight verification codes for one-tap copy",
                checked = prefs.otpAutoHighlightEnabled,
                onCheckedChange = onToggleOtpHighlight
            )
            SettingsSwitchItem(
                icon = MessagesIcons.Shield,
                title = "Spam Filter",
                subtitle = "Filter suspicious messages and blocked senders",
                checked = prefs.spamFilterEnabled,
                onCheckedChange = onToggleSpamFilter
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            SettingsSwitchItem(
                icon = MessagesIcons.Fingerprint,
                title = "App Lock",
                subtitle = when {
                    prefs.appLockEnabled && prefs.hasAppPin -> "Locked with Fingerprint & PIN"
                    prefs.appLockEnabled -> "Locked with Fingerprint / device lock"
                    else -> "Require Fingerprint or PIN to open"
                },
                checked = prefs.appLockEnabled,
                onCheckedChange = { enable ->
                    if (!enable) {
                        onToggleAppLock(false)
                    } else if (prefs.hasAppPin) {
                        onToggleAppLock(true)
                    } else if (canBiometric && fragmentActivity != null) {
                        AppLockHelper.authenticate(
                            activity = fragmentActivity,
                            title = "Enable App Lock",
                            subtitle = "Verify your identity to lock Messages",
                            allowDeviceCredential = true,
                            onSuccess = { onToggleAppLock(true) },
                            onError = { msg -> onShowMessage(msg) }
                        )
                    } else {
                        enableLockAfterPinSetup = true
                        showPinSetupDialog = true
                    }
                },
                testTag = "settings_app_lock_switch"
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("4-Digit App PIN", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (prefs.hasAppPin) "Custom PIN configured" else "Optional fallback PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (prefs.hasAppPin && (canBiometric || !prefs.appLockEnabled)) {
                                TextButton(
                                    onClick = onClearAppPin,
                                    modifier = Modifier.testTag("settings_remove_pin")
                                ) {
                                    Text("Remove")
                                }
                            }
                            TextButton(
                                onClick = {
                                    enableLockAfterPinSetup = false
                                    showPinSetupDialog = true
                                },
                                modifier = Modifier.testTag("settings_set_pin")
                            ) {
                                Text(if (prefs.hasAppPin) "Change" else "Set PIN")
                            }
                        }
                    }

                    if (prefs.appLockEnabled) {
                        Text(
                            "Lock timeout when leaving app",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                0 to "Immediate",
                                60 to "1 min",
                                300 to "5 min"
                            ).forEach { (seconds, label) ->
                                FilterChip(
                                    selected = prefs.appLockTimeoutSeconds == seconds,
                                    onClick = { onAppLockTimeoutChange(seconds) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("lock_timeout_$seconds")
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            SettingsRowItem(
                icon = MessagesIcons.Backup,
                title = "Backup & Restore",
                subtitle = "Export or restore your messages",
                onClick = onOpenBackupRestore,
                testTag = "settings_backup"
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            onDismiss = {
                showPinSetupDialog = false
                enableLockAfterPinSetup = false
            },
            onPinConfirmed = { pin ->
                showPinSetupDialog = false
                onSetAppPin(pin)
                if (enableLockAfterPinSetup) {
                    onToggleAppLock(true)
                }
                enableLockAfterPinSetup = false
            }
        )
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                MessagesIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
            )
        }
    }
}

/**
 * Screen 15: Theme Settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSettingsScreen(
    preferences: UserPreferences,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentChange: (AccentPalette) -> Unit,
    onBack: () -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit = {},
    onChatFontScaleChange: (Float) -> Unit = {}
) {
    val clampedScale = preferences.chatFontScale.coerceIn(0.85f, 1.35f)
    val basePreviewStyle = MaterialTheme.typography.bodyMedium
    val previewStyle = remember(basePreviewStyle, clampedScale) {
        basePreviewStyle.copy(
            fontSize = basePreviewStyle.fontSize * clampedScale,
            lineHeight = basePreviewStyle.lineHeight * clampedScale
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Theme Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Preview Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Live preview", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            "Hey! Are we still on for coffee at 4?",
                            style = previewStyle,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            "Yes! See you there in 10 mins.",
                            style = previewStyle,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Text("Appearance Mode", style = MaterialTheme.typography.titleSmall)
            ThemeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onThemeModeChange(mode) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = preferences.themeMode == mode,
                        onClick = { onThemeModeChange(mode) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when (mode) {
                            ThemeMode.SYSTEM -> "Follow system default"
                            ThemeMode.LIGHT -> "Light mode"
                            ThemeMode.DARK -> "Dark mode"
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AMOLED Pure Black", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Use true #000000 black surfaces in dark mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.amoledBlackEnabled,
                    onCheckedChange = onAmoledBlackChange,
                    modifier = Modifier.testTag("amoled_black_switch")
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Material You Dynamic Color", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Adapt colors from your wallpaper (Android 12+)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.dynamicColorEnabled,
                        onCheckedChange = onDynamicColorChange
                    )
                }
            }

            Text("Accent Palette", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AccentPalette.entries.forEach { palette ->
                    val selected = preferences.accentPalette == palette && !preferences.dynamicColorEnabled
                    val color = accentSeedColor(palette)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(color)
                            .then(
                                if (selected) {
                                    Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else Modifier
                            )
                            .clickable {
                                onDynamicColorChange(false)
                                onAccentChange(palette)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = palette.label, tint = Color.White)
                        }
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Chat Font Size (${(clampedScale * 100).roundToInt()}%)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (abs(clampedScale - 1.0f) > 0.01f) {
                        TextButton(onClick = { onChatFontScaleChange(1.0f) }) {
                            Text("Reset")
                        }
                    }
                }
                Slider(
                    value = clampedScale,
                    onValueChange = onChatFontScaleChange,
                    valueRange = 0.85f..1.35f,
                    steps = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_font_size_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Small", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Default", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Large", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Screen 16: Notification Settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    preferences: UserPreferences,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onPrivacyChange: (NotificationPrivacy) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Incoming SMS alerts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Show grouped notifications when new messages arrive",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.notificationsEnabled,
                    onCheckedChange = onNotificationsEnabledChange
                )
            }

            HorizontalDivider()

            Text("Notification Privacy", style = MaterialTheme.typography.titleSmall)
            NotificationPrivacy.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onPrivacyChange(option) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = preferences.notificationPrivacy == option,
                        onClick = { onPrivacyChange(option) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("System notification channels")
                }
            }
        }
    }
}

/**
 * Screen 17: SIM Settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimSettingsScreen(
    preferences: UserPreferences,
    activeSims: List<SimInfo>,
    onDefaultSimChange: (Int) -> Unit,
    onDeliveryReportsChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SIM Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Detected SIM Cards", style = MaterialTheme.typography.titleSmall)
            if (activeSims.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No multi-SIM subscription details detected. Insert a SIM card to manage SIM 1 / SIM 2.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                activeSims.forEach { sim ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(MessagesIcons.SimCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(sim.fullLabel, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    sim.number ?: "Number unavailable",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Text("Default Sending SIM", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDefaultSimChange(-1) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = preferences.defaultSimSubscriptionId == -1,
                    onClick = { onDefaultSimChange(-1) }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("System default / choose in chat")
            }
            activeSims.forEach { sim ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDefaultSimChange(sim.subscriptionId) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = preferences.defaultSimSubscriptionId == sim.subscriptionId,
                        onClick = { onDefaultSimChange(sim.subscriptionId) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(sim.fullLabel)
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("SMS Delivery Reports", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Request delivery confirmation from your carrier",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.deliveryReportsEnabled,
                    onCheckedChange = onDeliveryReportsChange
                )
            }
        }
    }
}

/**
 * Screen 18: Backup and Restore
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    uiState: BackupUiState,
    isDefaultSmsApp: Boolean,
    onExport: (Uri, String?) -> Unit,
    onImport: (Uri, String?) -> Unit,
    onBack: () -> Unit
) {
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingImportPassphrase by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExport(uri, pendingExportPassphrase)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImport(uri, pendingImportPassphrase)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!isDefaultSmsApp) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Set Messages as your default SMS app to restore messages.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Button(
                onClick = { showExportDialog = true },
                enabled = !uiState.isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("export_backup_button")
            ) {
                Icon(MessagesIcons.Upload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Export Backup")
            }

            OutlinedButton(
                onClick = { showImportDialog = true },
                enabled = !uiState.isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("import_backup_button")
            ) {
                Icon(MessagesIcons.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Restore From Backup")
            }

            uiState.lastSummary?.let { summary ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (uiState.lastActionWasExport) "Backup exported" else "Restore complete",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text("Messages: ${summary.messagesCount} across ${summary.conversationsCount} threads")
                        Text("Blocked: ${summary.blockedCount} · Rules: ${summary.rulesCount} · Scheduled: ${summary.scheduledCount}")
                        Text("Protection: ${if (summary.encrypted) "Password protected" else "Standard backup"}")
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Protect backup (optional)") },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    pendingExportPassphrase = pass.takeIf { it.isNotBlank() }
                    exportLauncher.launch("messages-backup.json")
                }) {
                    Text("Choose file")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showImportDialog) {
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Restore backup") },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Password (if protected)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showImportDialog = false
                    pendingImportPassphrase = pass.takeIf { it.isNotBlank() }
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }) {
                    Text("Select file")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Screen 19: About Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Messages") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Messages", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Version 1.0.0",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
