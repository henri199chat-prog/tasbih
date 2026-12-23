package com.ayman.galart

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

/** What happens to the phone while a screen of ours is seen: battery, cable, minutes, saving power. */
class Phone(private val c: Context, private val on: Events) {
    interface Events {
        fun battery(v: Float, low: Boolean)
        /** [now] = it was plugged in this moment; else it only is so */
        fun cable(on: Boolean, now: Boolean)
        fun minute()
        fun saving()
    }

    private var running = false
    private val ear = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> battery(i)
                Intent.ACTION_POWER_CONNECTED -> on.cable(true, true)
                Intent.ACTION_POWER_DISCONNECTED -> on.cable(false, true)
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> on.saving()
                else -> on.minute()
            }
        }
    }

    fun start() {
        if (running) return
        running = true
        val sticky = c.registerReceiver(ear, IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED)
        }, Context.RECEIVER_NOT_EXPORTED)
        on.cable((sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0, false)
        sticky?.let { battery(it) }
    }

    fun stop() { if (running) { running = false; c.unregisterReceiver(ear) } }

    private fun battery(i: Intent) {
        val n = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val of = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (n < 0 || of <= 0) return
        val v = n / of.toFloat()
        on.battery(v, v < 0.15f && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0)
    }
}
