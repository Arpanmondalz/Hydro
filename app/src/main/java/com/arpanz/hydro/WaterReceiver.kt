package com.arpanz.hydro

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat

class WaterReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "hydro_notifications"
        const val NOTIFICATION_ID = 1001

        /**
         * Create the notification channel. Call this once during app startup.
         */
        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                // Check if channel already exists
                if (notificationManager.getNotificationChannel(CHANNEL_ID) != null) {
                    return
                }

                val soundUri = try {
                    Uri.parse("android.resource://${context.packageName}/${R.raw.sound_alert}")
                } catch (e: Exception) {
                    null
                }

                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Hydration Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Reminds you when your hydration balance hits zero"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 250, 250, 250)
                    if (soundUri != null) {
                        setSound(soundUri, attributes)
                    }
                }

                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        // Ensure channel exists
        createNotificationChannel(context)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create intent to open the app when notification is tapped
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("from_notification", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Build the notification
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("💧 Hydro needs water!")
            .setContentText("Your hydration balance has hit zero. Take a drink!")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Your hydration balance has hit zero. Tap to open Hydro and log your water intake!"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)

        // Schedule the next notification based on current state
        rescheduleNextNotification(context)
    }

    private fun rescheduleNextNotification(context: Context) {
        val prefs = context.getSharedPreferences("hydro_prefs", Context.MODE_PRIVATE)

        val balance = prefs.getFloat("balance", 0f).toDouble()
        val lastUpdate = prefs.getLong("last_time", System.currentTimeMillis())
        val weight = prefs.getFloat("weight", 75f).toDouble()
        val sensitivity = prefs.getFloat("sensitivity", 1.0f).toDouble()
        val wakeHour = prefs.getInt("wakeHour", 8)
        val sleepHour = prefs.getInt("sleepHour", 23)

        val now = System.currentTimeMillis()

        // Calculate current balance
        val currentBalance = HydroEngine.calculateCurrentBalance(
            balance, lastUpdate, now, weight, sensitivity, wakeHour, sleepHour
        )

        // If still dehydrated, schedule reminder for 30 minutes later
        // Otherwise calculate next critical time
        val nextAlertTime = if (currentBalance <= 0) {
            now + (30 * 60 * 1000) // 30 minutes
        } else {
            HydroEngine.calculateCriticalTime(
                currentBalance, now, weight, sensitivity, wakeHour, sleepHour
            )
        }

        scheduleNotification(context, nextAlertTime)
    }
}