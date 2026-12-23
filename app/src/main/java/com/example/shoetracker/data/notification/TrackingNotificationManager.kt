package com.example.shoetracker.data.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.shoetracker.MainActivity
import com.example.shoetracker.R
import com.example.shoetracker.data.model.ShoeRecord
import java.text.NumberFormat

class TrackingNotificationManager(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val CHANNEL_ID = "active_shoe_channel"
        private const val CHANNEL_NAME = "Active Shoe Tracking"
        private const val NOTIFICATION_ID = 1001
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows persistent status when a shoe is currently tracking"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun updateNotification(
        activeShoe: ShoeRecord?,
        showNotificationEnabled: Boolean,
        liveSteps: Long? = null
    ) {
        if (activeShoe == null || !activeShoe.isActive || !showNotificationEnabled) {
            cancelNotification()
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (liveSteps != null && liveSteps > 0L) {
            val formatted = NumberFormat.getIntegerInstance().format(liveSteps)
            "Tracking: ${activeShoe.name} • +$formatted steps"
        } else {
            "Currently tracking: ${activeShoe.name}"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_shoe)
            .setContentTitle("Shoe Tracking Active")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    fun cancelNotification() {
        notificationManager.cancel(NOTIFICATION_ID)
    }
}
