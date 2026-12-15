package dev.jarvis.screencast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object OwnerAlertNotifications {
    private const val CHANNEL = "friday_alerts"

    fun show(context: Context, message: String, title: String = "FRIDAY") {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "FRIDAY alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }

        val openApp = PendingIntent.getActivity(
            context,
            21346,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, CHANNEL)
        } else {
            Notification.Builder(context)
                .setPriority(Notification.PRIORITY_HIGH)
        }

        manager.notify(
            (System.currentTimeMillis() and 0x7fffffff).toInt(),
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message.take(500))
                .setStyle(Notification.BigTextStyle().bigText(message.take(500)))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build()
        )
    }
}
