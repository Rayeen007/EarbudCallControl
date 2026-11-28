package com.honorhelper.earbudcontrol

import android.content.Context
import android.media.AudioManager
import android.telephony.TelephonyManager
import java.util.concurrent.atomic.AtomicBoolean

object CallStateHolder {
    private val ringing = AtomicBoolean(false)

    @Volatile
    var ringingStartedAtMs: Long = 0L
        private set

    @Volatile
    var lastIncomingNumber: String? = null

    var isRinging: Boolean
        get() = ringing.get()
        set(value) {
            val prev = ringing.getAndSet(value)
            if (value && !prev) {
                ringingStartedAtMs = System.currentTimeMillis()
            } else if (!value) {
                ringingStartedAtMs = 0L
                lastIncomingNumber = null
            }
        }

    @Suppress("DEPRECATION")
    fun isCurrentlyRinging(context: Context): Boolean {
        if (ringing.get()) return true
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am?.mode == AudioManager.MODE_RINGTONE) return true
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        return try {
            tm?.callState == TelephonyManager.CALL_STATE_RINGING
        } catch (_: SecurityException) {
            false
        }
    }
}
