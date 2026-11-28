package com.honorhelper.earbudcontrol

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

class CallStateReceiver : BroadcastReceiver() {

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                CallStateHolder.isRinging = true
                if (!incomingNumber.isNullOrBlank()) {
                    CallStateHolder.lastIncomingNumber = incomingNumber
                }
                BackgroundMonitorService.notifyRinging(context, incomingNumber)
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK,
            TelephonyManager.EXTRA_STATE_IDLE -> {
                CallStateHolder.isRinging = false
                BackgroundMonitorService.stopAnnouncement(context)
            }
        }
    }
}
