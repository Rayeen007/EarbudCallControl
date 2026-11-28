package com.honorhelper.earbudcontrol

import android.content.Context
import android.content.SharedPreferences

class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("earbud_call_control_prefs", Context.MODE_PRIVATE)

    var volumeSkipEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOLUME_SKIP, true)
        set(value) = prefs.edit().putBoolean(KEY_VOLUME_SKIP, value).apply()

    var onlySkipWhenPlaying: Boolean
        get() = prefs.getBoolean(KEY_ONLY_WHEN_PLAYING, true)
        set(value) = prefs.edit().putBoolean(KEY_ONLY_WHEN_PLAYING, value).apply()

    var holdDurationMs: Long
        get() = prefs.getLong(KEY_HOLD_DURATION_MS, 500L)
        set(value) = prefs.edit().putLong(KEY_HOLD_DURATION_MS, value.coerceIn(300L, 1000L)).apply()

    var announceCallerEnabled: Boolean
        get() = prefs.getBoolean(KEY_ANNOUNCE_CALLER, true)
        set(value) = prefs.edit().putBoolean(KEY_ANNOUNCE_CALLER, value).apply()

    var announceOnlyWithEarbuds: Boolean
        get() = prefs.getBoolean(KEY_ANNOUNCE_ONLY_EARBUDS, false)
        set(value) = prefs.edit().putBoolean(KEY_ANNOUNCE_ONLY_EARBUDS, value).apply()

    var volUpAnswerEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOL_UP_ANSWER, true)
        set(value) = prefs.edit().putBoolean(KEY_VOL_UP_ANSWER, value).apply()

    var powerRejectEnabled: Boolean
        get() = prefs.getBoolean(KEY_POWER_REJECT, true)
        set(value) = prefs.edit().putBoolean(KEY_POWER_REJECT, value).apply()

    companion object {
        private const val KEY_VOLUME_SKIP = "volume_skip_enabled"
        private const val KEY_ONLY_WHEN_PLAYING = "only_when_playing"
        private const val KEY_HOLD_DURATION_MS = "hold_duration_ms"
        private const val KEY_ANNOUNCE_CALLER = "announce_caller_enabled"
        private const val KEY_ANNOUNCE_ONLY_EARBUDS = "announce_only_earbuds"
        private const val KEY_VOL_UP_ANSWER = "vol_up_answer_enabled"
        private const val KEY_POWER_REJECT = "power_reject_enabled"
    }
}
