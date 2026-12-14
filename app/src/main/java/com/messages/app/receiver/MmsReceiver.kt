package com.messages.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.messages.app.di.MessagesServiceLocator

/**
 * Required by Android's Default SMS App contract to handle WAP_PUSH_DELIVER (MMS push).
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "android.provider.Telephony.WAP_PUSH_DELIVER") {
            MessagesServiceLocator.getContainer(context).systemSmsDataSource.notifyLocalSmsChange()
        }
    }
}
