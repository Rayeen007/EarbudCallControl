package com.honorhelper.earbudcontrol

import android.telecom.Call
import android.telecom.CallScreeningService

class IncomingCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart
        CallStateHolder.isRinging = true
        if (!number.isNullOrBlank()) {
            CallStateHolder.lastIncomingNumber = number
        }
        BackgroundMonitorService.notifyRinging(this, number)

        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)
    }
}
