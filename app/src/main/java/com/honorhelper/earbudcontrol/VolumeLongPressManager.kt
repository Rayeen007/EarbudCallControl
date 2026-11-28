package com.honorhelper.earbudcontrol

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.lang.reflect.Proxy

/**
 * Uses Android's hidden @SystemApi MediaSessionManager.setOnVolumeKeyLongPressListener
 * (unlocked via one-time ADB `pm grant ... SET_VOLUME_KEY_LONG_PRESS_LISTENER`).
 *
 * Works even when the display is completely OFF in deep sleep (no AOD needed),
 * and automatically unregisters whenever earbuds are disconnected so volume buttons
 * behave 100% normally without earbuds.
 */
class VolumeLongPressManager(
    private val context: Context,
    private val prefs: PrefsManager
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

    private var isRegistered = false
    private var triggeredForCurrentHold = false
    private var lastTriggerTimeMs = 0L

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            PERMISSION_SET_VOLUME_LONG_PRESS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Dynamically registers the system listener only when:
     * - ADB permission is granted
     * - Volume skip is enabled in app settings
     * - Earbuds / headset are currently connected
     */
    fun syncRegistrationState() {
        val shouldBeActive = hasPermission()
            && prefs.volumeSkipEnabled
            && EarbudConnectionMonitor.isEarbudConnected(context)

        if (shouldBeActive && !isRegistered) {
            registerInternal()
        } else if (!shouldBeActive && isRegistered) {
            unregisterInternal()
        }
    }

    fun unregister() {
        if (isRegistered) {
            unregisterInternal()
        }
    }

    private fun registerInternal() {
        try {
            val listenerInterface = Class.forName(
                "android.media.session.MediaSessionManager\$OnVolumeKeyLongPressListener"
            )
            val proxy = Proxy.newProxyInstance(
                listenerInterface.classLoader,
                arrayOf(listenerInterface)
            ) { _, method, args ->
                if (method.name == "onVolumeKeyLongPress" && args != null && args.isNotEmpty()) {
                    val event = args[0] as? KeyEvent
                    if (event != null) {
                        handleLongPressEvent(event)
                    }
                }
                null
            }

            val setMethod = MediaSessionManager::class.java.getMethod(
                "setOnVolumeKeyLongPressListener",
                listenerInterface,
                Handler::class.java
            )
            setMethod.invoke(mediaSessionManager, proxy, mainHandler)
            isRegistered = true
            DebugLog.log("ADB VolumeLongPressListener REGISTERED (screen-off active)")
        } catch (e: Throwable) {
            val cause = e.cause ?: e
            DebugLog.log("ADB listener register failed: ${cause.javaClass.simpleName}: ${cause.message}")
        }
    }

    private fun unregisterInternal() {
        try {
            val listenerInterface = Class.forName(
                "android.media.session.MediaSessionManager\$OnVolumeKeyLongPressListener"
            )
            val setMethod = MediaSessionManager::class.java.getMethod(
                "setOnVolumeKeyLongPressListener",
                listenerInterface,
                Handler::class.java
            )
            setMethod.invoke(mediaSessionManager, null, null)
            isRegistered = false
            triggeredForCurrentHold = false
            DebugLog.log("ADB VolumeLongPressListener unregistered (earbuds disconnected / disabled)")
        } catch (e: Throwable) {
            isRegistered = false
            DebugLog.log("ADB listener unregister warning: ${e.message}")
        }
    }

    private fun handleLongPressEvent(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_UP) {
            triggeredForCurrentHold = false
            return
        }
        if (event.action != KeyEvent.ACTION_DOWN) return

        // Avoid repeating while user keeps holding past the first skip
        val now = System.currentTimeMillis()
        if (triggeredForCurrentHold || (now - lastTriggerTimeMs) < 400L) return

        // Do not skip music if phone is ringing
        if (CallStateHolder.isCurrentlyRinging(context)) return
        if (!prefs.volumeSkipEnabled) return
        if (!EarbudConnectionMonitor.isEarbudConnected(context)) return
        if (prefs.onlySkipWhenPlaying && !audioManager.isMusicActive) return

        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                triggeredForCurrentHold = true
                lastTriggerTimeMs = now
                MediaControlHelper.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                MediaControlHelper.vibrateFeedback(context, 45L)
                DebugLog.log("ADB LongPress Vol+ -> NEXT track")
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                triggeredForCurrentHold = true
                lastTriggerTimeMs = now
                MediaControlHelper.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                MediaControlHelper.vibrateFeedback(context, 45L)
                DebugLog.log("ADB LongPress Vol- -> PREV track")
            }
        }
    }

    companion object {
        const val PERMISSION_SET_VOLUME_LONG_PRESS =
            "android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER"
    }
}
