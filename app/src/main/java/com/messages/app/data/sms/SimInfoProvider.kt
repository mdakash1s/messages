package com.messages.app.data.sms

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.domain.model.SimInfo

class SimInfoProvider(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimInfo> {
        if (!PermissionAndRoleHelper.hasPhoneStatePermission(context)) {
            return emptyList()
        }
        return runCatching {
            val subscriptionManager =
                context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                    ?: return emptyList()
            val list = subscriptionManager.activeSubscriptionInfoList.orEmpty()
            list.sortedBy { it.simSlotIndex }.map { info ->
                val number = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching { subscriptionManager.getPhoneNumber(info.subscriptionId) }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                } else {
                    @Suppress("DEPRECATION")
                    info.number?.takeIf { it.isNotBlank() }
                }
                SimInfo(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex.coerceAtLeast(0),
                    displayName = info.displayName?.toString().orEmpty(),
                    carrierName = info.carrierName?.toString().orEmpty(),
                    number = number,
                    iccId = info.iccId
                )
            }
        }.getOrDefault(emptyList())
    }

    fun getSmsManager(subscriptionId: Int): SmsManager? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java) ?: return null
                if (subscriptionId > 0) {
                    base.createForSubscriptionId(subscriptionId)
                } else {
                    base
                }
            } else {
                @Suppress("DEPRECATION")
                if (subscriptionId > 0) {
                    SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
                } else {
                    SmsManager.getDefault()
                }
            }
        }.getOrNull()
    }

    fun isAirplaneModeOn(): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

    fun hasReadySim(): Boolean {
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return true
        val sims = getActiveSims()
        if (sims.isNotEmpty()) return true
        return telephony.simState == TelephonyManager.SIM_STATE_READY ||
            telephony.phoneType != TelephonyManager.PHONE_TYPE_NONE
    }
}
