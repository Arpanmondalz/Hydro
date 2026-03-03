package com.arpanz.hydro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)

            // Load user settings
            val balance = prefs.getFloat("balance", 0f).toDouble()
            val lastUpdate = prefs.getLong("last_time", System.currentTimeMillis())
            val weight = prefs.getFloat("weight", 75f).toDouble()
            val sensitivity = prefs.getFloat("sensitivity", 1.0f).toDouble()
            val wakeHour = prefs.getInt("wakeHour", 8)
            val sleepHour = prefs.getInt("sleepHour", 23)

            // Calculate current balance after drain
            val now = System.currentTimeMillis()
            val currentBalance = HydroEngine.calculateCurrentBalance(
                balance, lastUpdate, now, weight, sensitivity, wakeHour, sleepHour
            )

            // Calculate when balance will hit zero and schedule notification
            val criticalTime = HydroEngine.calculateCriticalTime(
                currentBalance, now, weight, sensitivity, wakeHour, sleepHour
            )

            scheduleNotification(context, criticalTime)
        }
    }
}