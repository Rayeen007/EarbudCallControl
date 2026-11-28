package com.honorhelper.earbudcontrol

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

object EarbudConnectionMonitor {

    private val EARBUD_TYPES = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET
    )

    fun isEarbudConnected(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { it.type in EARBUD_TYPES }
    }

    fun getConnectedDeviceName(context: Context): String? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return null
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val match = outputs.firstOrNull { it.type in EARBUD_TYPES }
        return match?.productName?.toString()?.takeIf { it.isNotBlank() }
    }
}
