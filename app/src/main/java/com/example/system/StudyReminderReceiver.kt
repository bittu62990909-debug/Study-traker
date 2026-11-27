package com.example.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class StudyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val subject = intent.getStringExtra(EXTRA_SUBJECT) ?: "Study Session"
        val topic = intent.getStringExtra(EXTRA_TOPIC) ?: "Time to grow your next focus tree!"
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 1001)

        ReminderScheduler.ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_STUDY_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Study Reminder: $subject")
            .setContentText(topic)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet on Android 13+
        }
    }

    companion object {
        const val EXTRA_SUBJECT = "extra_subject"
        const val EXTRA_TOPIC = "extra_topic"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}

object ReminderScheduler {
    const val CHANNEL_STUDY_REMINDERS = "focusgrove_study_reminders"
    const val CHANNEL_FOCUS_SHIELD = "focusgrove_focus_shield"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val reminderChannel = NotificationChannel(
                CHANNEL_STUDY_REMINDERS,
                "Study Schedule Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts before your scheduled study sessions begin."
            }
            val shieldChannel = NotificationChannel(
                CHANNEL_FOCUS_SHIELD,
                "Deep Focus Shield Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent warnings when leaving FocusGrove while a virtual tree is growing."
            }
            manager.createNotificationChannel(reminderChannel)
            manager.createNotificationChannel(shieldChannel)
        }
    }

    fun scheduleStudyReminder(
        context: Context,
        scheduleId: String,
        subject: String,
        topic: String,
        dayOfWeek: Int,
        startMinutesOfDay: Int,
        offsetMinutes: Int
    ) {
        ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val triggerMillis = computeNextTriggerMillis(dayOfWeek, startMinutesOfDay, offsetMinutes)
        val requestCode = scheduleId.hashCode()
        val intent = Intent(context, StudyReminderReceiver::class.java).apply {
            putExtra(StudyReminderReceiver.EXTRA_SUBJECT, subject)
            putExtra(
                StudyReminderReceiver.EXTRA_TOPIC,
                if (topic.isNotBlank()) "$topic — starts in $offsetMinutes min" else "Your study block starts soon. Plant a tree!"
            )
            putExtra(StudyReminderReceiver.EXTRA_NOTIFICATION_ID, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // Use Play-Policy-compliant setAndAllowWhileIdle (no restricted SCHEDULE_EXACT_ALARM needed)
        alarmManager.setAndAllowWhileIdle(
            android.app.AlarmManager.RTC_WAKEUP,
            triggerMillis,
            pendingIntent
        )
    }

    fun cancelStudyReminder(context: Context, scheduleId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val intent = Intent(context, StudyReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            scheduleId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    fun sendImmediateReminderPreview(context: Context, subject: String, topic: String) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            777,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_STUDY_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("FocusGrove Study Reminder: $subject")
            .setContentText(topic.ifBlank { "Time to enter Focus Mode and grow your tree!" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(777, notification)
        } catch (_: SecurityException) {
            // Permission not granted
        }
    }

    fun sendTreeWiltingWarning(context: Context, subject: String, secondsGrace: Int) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            888,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_FOCUS_SHIELD)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Your virtual tree is wilting!")
            .setContentText("Return to FocusGrove within ${secondsGrace}s to save your $subject tree.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(888, notification)
        } catch (_: SecurityException) {
            // Permission not granted
        }
    }

    fun sendTreeGrownNotification(context: Context, speciesName: String, minutes: Int, coins: Int) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            889,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_FOCUS_SHIELD)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$speciesName bloomed!")
            .setContentText("You focused for $minutes min and earned +$coins Focus Coins.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(889, notification)
        } catch (_: SecurityException) {
            // Permission not granted
        }
    }

    private fun computeNextTriggerMillis(
        isoDayOfWeek: Int,
        startMinutesOfDay: Int,
        offsetMinutes: Int
    ): Long {
        val cal = java.util.Calendar.getInstance()
        val calendarDay = if (isoDayOfWeek == 7) java.util.Calendar.SUNDAY else isoDayOfWeek + 1
        val targetMin = (startMinutesOfDay - offsetMinutes).coerceAtLeast(0)
        cal.set(java.util.Calendar.HOUR_OF_DAY, targetMin / 60)
        cal.set(java.util.Calendar.MINUTE, targetMin % 60)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)

        var daysUntil = (calendarDay - cal.get(java.util.Calendar.DAY_OF_WEEK) + 7) % 7
        if (daysUntil == 0 && cal.timeInMillis <= System.currentTimeMillis()) {
            daysUntil = 7
        }
        cal.add(java.util.Calendar.DAY_OF_YEAR, daysUntil)
        return cal.timeInMillis
    }
}
