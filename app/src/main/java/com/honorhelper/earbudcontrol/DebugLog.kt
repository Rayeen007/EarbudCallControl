package com.honorhelper.earbudcontrol

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

object DebugLog {
    private val entries = CopyOnWriteArrayList<String>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun log(msg: String) {
        val line = "[${timeFmt.format(Date())}] $msg"
        entries.add(0, line)
        while (entries.size > 35) {
            entries.removeAt(entries.lastIndex)
        }
        listeners.forEach { it.invoke() }
    }

    fun getText(): String {
        return if (entries.isEmpty()) "Waiting for events..." else entries.joinToString("\n")
    }

    fun clear() {
        entries.clear()
        listeners.forEach { it.invoke() }
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }
}
