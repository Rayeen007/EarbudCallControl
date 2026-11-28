package com.honorhelper.earbudcontrol

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class BackgroundMonitorService : Service() {

    private lateinit var prefs: PrefsManager
    private lateinit var announcer: CallerAnnouncer
    private lateinit var audioManager: AudioManager
    private lateinit var volumeLongPressManager: VolumeLongPressManager
    private lateinit var dynamicCallReceiver: CallStateReceiver

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingFallbackRunnable: Runnable? = null
    private var announcedForCurrentCall = false
    private var telephonyCallback: Any? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            volumeLongPressManager.syncRegistrationState()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            volumeLongPressManager.syncRegistrationState()
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_OFF) return
            if (!prefs.powerRejectEnabled) return
            if (!CallStateHolder.isCurrentlyRinging(context)) return

            val elapsed = System.currentTimeMillis() - CallStateHolder.ringingStartedAtMs
            if (CallStateHolder.ringingStartedAtMs > 0 && elapsed < 350L) return

            announcer.stop()
            CallActionHelper.rejectIncomingCall(context)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        announcer = CallerAnnouncer(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        volumeLongPressManager = VolumeLongPressManager(this, prefs)
        dynamicCallReceiver = CallStateReceiver()

        createNotificationChannel()
        startForegroundCompat()

        // Dynamically hook/unhook ADB volume long-press listener as earbuds connect/disconnect
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        volumeLongPressManager.syncRegistrationState()

        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_EXPORTED
        )

        ContextCompat.registerReceiver(
            this,
            dynamicCallReceiver,
            IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            registerTelephonyCallbackApi31()
        }

        DebugLog.log("BackgroundMonitorService v3 started")
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerTelephonyCallbackApi31() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> {
                        CallStateHolder.isRinging = true
                        handleIncomingAnnouncement(CallStateHolder.lastIncomingNumber)
                    }
                    TelephonyManager.CALL_STATE_OFFHOOK,
                    TelephonyManager.CALL_STATE_IDLE -> {
                        CallStateHolder.isRinging = false
                        announcedForCurrentCall = false
                        cancelFallbackAndStop()
                    }
                }
            }
        }
        try {
            tm.registerTelephonyCallback(mainExecutor, cb)
            telephonyCallback = cb
        } catch (_: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SYNC_ADB -> {
                volumeLongPressManager.syncRegistrationState()
            }
            ACTION_RINGING -> {
                val number = intent.getStringExtra(EXTRA_NUMBER) ?: CallStateHolder.lastIncomingNumber
                handleIncomingAnnouncement(number)
            }
            ACTION_STOP_ANNOUNCE -> {
                announcedForCurrentCall = false
                cancelFallbackAndStop()
            }
            ACTION_TEST_ANNOUNCE -> {
                announcer.announceCaller("Alex Rivera", repeatWhileRinging = false)
            }
        }
        return START_STICKY
    }

    private fun handleIncomingAnnouncement(number: String?) {
        if (!prefs.announceCallerEnabled) return
        if (prefs.announceOnlyWithEarbuds && !EarbudConnectionMonitor.isEarbudConnected(this)) return

        if (!number.isNullOrBlank()) {
            pendingFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingFallbackRunnable = null
            if (!announcedForCurrentCall) {
                announcedForCurrentCall = true
                val callerName = CallActionHelper.resolveCallerName(this, number)
                announcer.announceCaller(callerName, repeatWhileRinging = true)
            }
            return
        }

        if (!announcedForCurrentCall && pendingFallbackRunnable == null) {
            val fallback = Runnable {
                pendingFallbackRunnable = null
                if (CallStateHolder.isCurrentlyRinging(this) && !announcedForCurrentCall) {
                    announcedForCurrentCall = true
                    val resolved = CallActionHelper.resolveCallerName(this, CallStateHolder.lastIncomingNumber)
                    announcer.announceCaller(resolved, repeatWhileRinging = true)
                }
            }
            pendingFallbackRunnable = fallback
            mainHandler.postDelayed(fallback, 500L)
        }
    }

    private fun cancelFallbackAndStop() {
        pendingFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingFallbackRunnable = null
        announcer.stop()
    }

    private fun startForegroundCompat() {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE)

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Earbud & Call Control Active")
            .setContentText("Screen-off volume skip & call monitor running")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        volumeLongPressManager.unregister()
        safeUnregister(screenOffReceiver)
        safeUnregister(dynamicCallReceiver)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = telephonyCallback as? TelephonyCallback
            if (cb != null) {
                val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                tm?.unregisterTelephonyCallback(cb)
            }
        }
        announcer.shutdown()
        super.onDestroy()
    }

    private fun safeUnregister(receiver: BroadcastReceiver) {
        try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "earbud_call_monitor_channel"
        private const val NOTIFICATION_ID = 1001

        private const val ACTION_SYNC_ADB = "com.honorhelper.earbudcontrol.ACTION_SYNC_ADB"
        private const val ACTION_RINGING = "com.honorhelper.earbudcontrol.ACTION_RINGING"
        private const val ACTION_STOP_ANNOUNCE = "com.honorhelper.earbudcontrol.ACTION_STOP_ANNOUNCE"
        private const val ACTION_TEST_ANNOUNCE = "com.honorhelper.earbudcontrol.ACTION_TEST_ANNOUNCE"
        private const val EXTRA_NUMBER = "extra_number"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, BackgroundMonitorService::class.java))
            } catch (_: Exception) {}
        }

        fun syncAdbListener(context: Context) {
            val intent = Intent(context, BackgroundMonitorService::class.java).apply {
                action = ACTION_SYNC_ADB
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {}
        }

        fun notifyRinging(context: Context, number: String?) {
            val intent = Intent(context, BackgroundMonitorService::class.java).apply {
                action = ACTION_RINGING
                putExtra(EXTRA_NUMBER, number)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {}
        }

        fun stopAnnouncement(context: Context) {
            val intent = Intent(context, BackgroundMonitorService::class.java).apply {
                action = ACTION_STOP_ANNOUNCE
            }
            try { context.startService(intent) } catch (_: Exception) {}
        }

        fun testAnnouncement(context: Context) {
            val intent = Intent(context, BackgroundMonitorService::class.java).apply {
                action = ACTION_TEST_ANNOUNCE
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
