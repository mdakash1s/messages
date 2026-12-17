package com.messages.app.core.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.content.ContextCompat

data class AppPermissionState(
    val hasReadSms: Boolean = false,
    val hasSendSms: Boolean = false,
    val hasReceiveSms: Boolean = false,
    val hasReadContacts: Boolean = false,
    val hasReadPhoneState: Boolean = false,
    val hasPostNotifications: Boolean = false,
    val isDefaultSmsApp: Boolean = false,
    val canScheduleExactAlarms: Boolean = true
) {
    val hasCoreSmsPermissions: Boolean
        get() = hasReadSms && hasSendSms && hasReceiveSms

    val canReadSms: Boolean
        get() = hasReadSms || isDefaultSmsApp
}

object PermissionAndRoleHelper {

    fun getCoreSmsPermissions(): Array<String> = arrayOf(
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.RECEIVE_SMS
    )

    fun getAllRecommendedPermissions(): Array<String> = buildList {
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    fun isPermissionGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun canReadSms(context: Context): Boolean =
        isPermissionGranted(context, Manifest.permission.READ_SMS) || isDefaultSmsApp(context)

    fun hasCoreSmsPermissions(context: Context): Boolean =
        getCoreSmsPermissions().all { isPermissionGranted(context, it) }

    fun hasContactsPermission(context: Context): Boolean =
        isPermissionGranted(context, Manifest.permission.READ_CONTACTS)

    fun hasPhoneStatePermission(context: Context): Boolean =
        isPermissionGranted(context, Manifest.permission.READ_PHONE_STATE)

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isPermissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

    fun canScheduleExactAlarms(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        alarmManager.canScheduleExactAlarms()
    }.getOrDefault(true)

    fun isDefaultSmsApp(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }.getOrDefault(false)

    fun createRequestDefaultSmsIntent(context: Context): Intent? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
            }
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            }
        }
    }.getOrNull()

    fun createAppDetailsSettingsIntent(context: Context): Intent =
        Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", context.packageName, null)
        )

    fun snapshot(context: Context): AppPermissionState = AppPermissionState(
        hasReadSms = isPermissionGranted(context, Manifest.permission.READ_SMS),
        hasSendSms = isPermissionGranted(context, Manifest.permission.SEND_SMS),
        hasReceiveSms = isPermissionGranted(context, Manifest.permission.RECEIVE_SMS),
        hasReadContacts = hasContactsPermission(context),
        hasReadPhoneState = hasPhoneStatePermission(context),
        hasPostNotifications = hasNotificationPermission(context),
        isDefaultSmsApp = isDefaultSmsApp(context),
        canScheduleExactAlarms = canScheduleExactAlarms(context)
    )
}
