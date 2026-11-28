package com.honorhelper.earbudcontrol

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class CallerAnnouncer(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var isReady = false
    private var pendingText: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var focusRequest: AudioFocusRequest? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            tts?.setSpeechRate(0.95f)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            tts?.setAudioAttributes(attrs)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { abandonAudioFocus() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { abandonAudioFocus() }
            })
            isReady = true
            pendingText?.let {
                speakNow(it)
                pendingText = null
            }
        } else {
            Log.e(TAG, "TTS init failed: $status")
        }
    }

    fun announceCaller(callerName: String, repeatWhileRinging: Boolean = true) {
        stop()
        val message = "Incoming call from $callerName"
        DebugLog.log("TTS announcing: $callerName")

        if (isReady) {
            speakNow(message)
        } else {
            pendingText = message
        }

        if (repeatWhileRinging) {
            val runnable = object : Runnable {
                override fun run() {
                    if (CallStateHolder.isCurrentlyRinging(appContext) && isReady) {
                        speakNow(message)
                        mainHandler.postDelayed(this, REPEAT_INTERVAL_MS)
                    }
                }
            }
            repeatRunnable = runnable
            mainHandler.postDelayed(runnable, REPEAT_INTERVAL_MS)
        }
    }

    private fun speakNow(text: String) {
        requestAudioFocus()
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_RING)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "caller_${System.currentTimeMillis()}")
    }

    private fun requestAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs)
            .build()
        focusRequest = req
        audioManager.requestAudioFocus(req)
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    fun stop() {
        repeatRunnable?.let { mainHandler.removeCallbacks(it) }
        repeatRunnable = null
        pendingText = null
        tts?.stop()
        abandonAudioFocus()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }

    companion object {
        private const val TAG = "CallerAnnouncer"
        private const val REPEAT_INTERVAL_MS = 4500L
    }
}
