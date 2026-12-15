package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.messages.app.core.ui.MessagesTheme
import com.messages.app.di.MessagesServiceLocator
import com.messages.app.presentation.DeepLinkLaunchTarget
import com.messages.app.presentation.MessagesApp
import com.messages.app.presentation.main.MainViewModel
import com.messages.app.service.SmsNotificationHelper
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private var deepLinkState by mutableStateOf<DeepLinkLaunchTarget?>(null)
    private lateinit var mainViewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configurePreferredRefreshRate()
        SmsNotificationHelper.ensureChannels(this)

        val container = MessagesServiceLocator.getContainer(applicationContext)
        mainViewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(application, container)
        )[MainViewModel::class.java]

        parseIncomingIntent(intent)

        setContent {
            val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
            MessagesTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColorEnabled,
                accentPalette = prefs.accentPalette
            ) {
                MessagesApp(
                    mainViewModel = mainViewModel,
                    deepLinkTarget = deepLinkState,
                    onConsumeDeepLink = { deepLinkState = null }
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configurePreferredRefreshRate()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingIntent(intent)
    }

    private fun configurePreferredRefreshRate() {
        runCatching {
            val currentDisplay: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val activeMode = currentDisplay?.mode ?: return
            val supportedModes = currentDisplay.supportedModes ?: return
            if (supportedModes.isEmpty()) return

            val sameResolutionModes = supportedModes.filter {
                it.physicalWidth == activeMode.physicalWidth &&
                    it.physicalHeight == activeMode.physicalHeight
            }.ifEmpty { supportedModes.toList() }

            val targetMode = sameResolutionModes
                .filter { it.refreshRate >= 89.5f }
                .minByOrNull { abs(it.refreshRate - 90f) }
                ?: return

            val attrs = window.attributes
            if (attrs.preferredDisplayModeId != targetMode.modeId ||
                attrs.preferredRefreshRate != targetMode.refreshRate
            ) {
                attrs.preferredDisplayModeId = targetMode.modeId
                attrs.preferredRefreshRate = targetMode.refreshRate
                window.attributes = attrs
            }
        }
    }

    private fun parseIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val threadId = intent.getLongExtra(SmsNotificationHelper.EXTRA_OPEN_THREAD_ID, -1L)
        val openAddr = intent.getStringExtra(SmsNotificationHelper.EXTRA_OPEN_ADDRESS)
        if (!openAddr.isNullOrBlank()) {
            deepLinkState = DeepLinkLaunchTarget(threadId = threadId, address = openAddr)
            return
        }

        val action = intent.action
        if (action == Intent.ACTION_SENDTO || action == Intent.ACTION_SEND || action == Intent.ACTION_VIEW) {
            val schemePart = intent.data?.schemeSpecificPart?.substringBefore("?")?.trim()
            val body = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.getStringExtra("sms_body")
            if (!schemePart.isNullOrBlank()) {
                deepLinkState = DeepLinkLaunchTarget(
                    threadId = -1L,
                    address = schemePart,
                    draftBody = body
                )
            }
        }
    }
}
