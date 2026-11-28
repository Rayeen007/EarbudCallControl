package com.honorhelper.earbudcontrol

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat

object CallActionHelper {

    private const val TAG = "CallActionHelper"

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun acceptIncomingCall(context: Context, accessibilityService: AccessibilityService? = null): Boolean {
        var accepted = false

        if (hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)) {
            try {
                val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                telecomManager?.acceptRingingCall()
                accepted = true
                DebugLog.log("acceptRingingCall() called via TelecomManager")
            } catch (e: Exception) {
                Log.e(TAG, "TelecomManager.acceptRingingCall failed", e)
            }
        }

        if (!accepted && accessibilityService != null) {
            if (clickCallButtonByKeywords(accessibilityService, listOf("answer", "accept", "pick up"))) {
                accepted = true
                DebugLog.log("Answered call via Accessibility UI button")
            }
        }

        if (!accepted) {
            MediaControlHelper.dispatchMediaKey(context, KeyEvent.KEYCODE_HEADSETHOOK)
            accepted = true
        }

        if (accepted) {
            CallStateHolder.isRinging = false
        }
        return accepted
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun rejectIncomingCall(context: Context): Boolean {
        if (!hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)) return false
        return try {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            val ended = telecomManager?.endCall() ?: false
            if (ended) CallStateHolder.isRinging = false
            ended
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reject ringing call", e)
            false
        }
    }

    private fun clickCallButtonByKeywords(service: AccessibilityService, keywords: List<String>): Boolean {
        val root = service.rootInActiveWindow ?: return false
        return findAndClick(root, keywords)
    }

    private fun findAndClick(node: AccessibilityNodeInfo, keywords: List<String>): Boolean {
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        val text = node.text?.toString()?.lowercase() ?: ""
        if (keywords.any { desc.contains(it) || text.contains(it) }) {
            var target: AccessibilityNodeInfo? = node
            while (target != null && !target.isClickable) {
                target = target.parent
            }
            if (target != null && target.isClickable) {
                return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findAndClick(child, keywords)) return true
        }
        return false
    }

    fun resolveCallerName(context: Context, phoneNumber: String?): String {
        if (phoneNumber.isNullOrBlank()) return "Unknown caller"
        if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            return formatNumberForSpeech(phoneNumber)
        }
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
            formatNumberForSpeech(phoneNumber)
        } catch (e: Exception) {
            Log.e(TAG, "Contact lookup failed", e)
            "Unknown caller"
        }
    }

    private fun formatNumberForSpeech(number: String): String {
        val cleaned = number.filter { it.isDigit() }
        return if (cleaned.isEmpty()) "Unknown caller" else cleaned.toCharArray().joinToString(" ")
    }

    private fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
