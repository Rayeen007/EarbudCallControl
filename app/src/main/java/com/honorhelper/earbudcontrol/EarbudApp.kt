package com.honorhelper.earbudcontrol

import android.app.Application
import android.os.Build
import org.lsposed.hiddenapibypass.HiddenApiBypass

class EarbudApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                HiddenApiBypass.addHiddenApiExemptions(
                    "Landroid/media/session/MediaSessionManager;"
                )
            } catch (e: Throwable) {
                DebugLog.log("HiddenApiBypass init warning: ${e.message}")
            }
        }
    }
}
