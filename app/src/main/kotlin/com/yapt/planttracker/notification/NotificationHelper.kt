package com.yapt.planttracker.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.yapt.planttracker.R

object NotificationHelper {

    const val CHANNEL_ID = "plant_care_reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_description)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }
}
