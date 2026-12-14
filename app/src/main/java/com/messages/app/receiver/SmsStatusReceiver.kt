package com.messages.app.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsManager
import com.messages.app.di.MessagesServiceLocator
import com.messages.app.domain.model.DeliveryStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SMS_SENT = "com.messages.app.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.messages.app.ACTION_SMS_DELIVERED"
        const val EXTRA_SMS_ID = "extra_sms_id"
        const val EXTRA_SUB_ID = "extra_sub_id"
        const val EXTRA_PART_INDEX = "extra_part_index"
        const val EXTRA_TOTAL_PARTS = "extra_total_parts"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)
        val subId = intent.getIntExtra(EXTRA_SUB_ID, -1)
        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 0)
        val totalParts = intent.getIntExtra(EXTRA_TOTAL_PARTS, 1)
        val errorCode = intent.getIntExtra("errorCode", 0)
        val resultCode = resultCode

        val container = MessagesServiceLocator.getContainer(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_SMS_SENT -> {
                        if (resultCode == Activity.RESULT_OK) {
                            if (partIndex >= totalParts - 1) {
                                container.smsRepository.handleIncomingSmsStatusUpdate(
                                    smsId = smsId,
                                    newBoxType = Telephony.Sms.MESSAGE_TYPE_SENT,
                                    deliveryStatus = DeliveryStatus.SENT,
                                    subscriptionId = subId,
                                    errorCode = 0
                                )
                            }
                        } else {
                            val resolvedErr = if (errorCode != 0) errorCode else when (resultCode) {
                                SmsManager.RESULT_ERROR_NO_SERVICE -> 1
                                SmsManager.RESULT_ERROR_RADIO_OFF -> 2
                                SmsManager.RESULT_ERROR_NULL_PDU -> 3
                                else -> resultCode
                            }
                            container.smsRepository.handleIncomingSmsStatusUpdate(
                                smsId = smsId,
                                newBoxType = Telephony.Sms.MESSAGE_TYPE_FAILED,
                                deliveryStatus = DeliveryStatus.FAILED,
                                subscriptionId = subId,
                                errorCode = resolvedErr
                            )
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (resultCode == Activity.RESULT_OK && partIndex >= totalParts - 1) {
                            container.smsRepository.handleIncomingSmsStatusUpdate(
                                smsId = smsId,
                                newBoxType = Telephony.Sms.MESSAGE_TYPE_SENT,
                                deliveryStatus = DeliveryStatus.DELIVERED,
                                subscriptionId = subId,
                                errorCode = 0
                            )
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
