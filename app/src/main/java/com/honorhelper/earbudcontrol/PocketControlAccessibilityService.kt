package com.honorhelper.earbudcontrol

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class PocketControlAccessibilityService : AccessibilityService() {

    private lateinit var prefs: PrefsManager
    private lateinit var audioManager: AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private var activeHoldKeyCode: Int? = null
    private var longPressTriggered = false

    private val longPressRunnable = Runnable {
        val keyCode = activeHoldKeyCode ?: return@Runnable
        longPressTriggered = true
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                MediaControlHelper.dispatchMediaKey(this, KeyEvent.KEYCODE_MEDIA_NEXT)
                DebugLog.log("Screen-ON Vol+ hold -> NEXT track")
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                MediaControlHelper.dispatchMediaKey(this, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                DebugLog.log("Screen-ON Vol- hold -> PREV track")
            }
        }
        MediaControlHelper.vibrateFeedback(this, 45L)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PrefsManager(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        DebugLog.log("AccessibilityService connected")
        BackgroundMonitorService.start(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        cancelPendingHold()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.onKeyEvent(event)
        }

        if (prefs.volUpAnswerEnabled && keyCode == KeyEvent.KEYCODE_VOLUME_UP && CallStateHolder.isCurrentlyRinging(this)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                cancelPendingHold()
                BackgroundMonitorService.stopAnnouncement(this)
                CallActionHelper.acceptIncomingCall(this, this)
                MediaControlHelper.vibrateFeedback(this, 60L)
            }
            return true
        }

        if (!prefs.volumeSkipEnabled) return super.onKeyEvent(event)
        if (!EarbudConnectionMonitor.isEarbudConnected(this)) return super.onKeyEvent(event)
        if (prefs.onlySkipWhenPlaying && !audioManager.isMusicActive) return super.onKeyEvent(event)

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    cancelPendingHold()
                    activeHoldKeyCode = keyCode
                    longPressTriggered = false
                    handler.postDelayed(longPressRunnable, prefs.holdDurationMs)
                }
                return true
            }

            KeyEvent.ACTION_UP -> {
                val wasLongPress = longPressTriggered
                cancelPendingHold()
                if (!wasLongPress) {
                    val direction = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        AudioManager.ADJUST_RAISE
                    } else {
                        AudioManager.ADJUST_LOWER
                    }
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        direction,
                        AudioManager.FLAG_SHOW_UI
                    )
                }
                return true
            }
        }

        return super.onKeyEvent(event)
    }

    private fun cancelPendingHold() {
        handler.removeCallbacks(longPressRunnable)
        activeHoldKeyCode = null
        longPressTriggered = false
    }

    override fun onDestroy() {
        cancelPendingHold()
        super.onDestroy()
    }
}
