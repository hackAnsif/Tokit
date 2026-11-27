package com.example.feature.organizer.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.core.data.local.ReminderDao
import com.example.core.data.local.ReminderEntity

class ReminderScheduler(
    private val context: Context,
    private val reminderDao: ReminderDao,
) {
    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedule(reminder: ReminderEntity) {
        if (!reminder.isEnabled || reminder.isDismissed) {
            cancel(reminder)
            return
        }
        val now = System.currentTimeMillis()
        if (reminder.triggerAtMillis <= now) {
            // Do not schedule stale past alarms on boot/edit unless user explicitly sets a future time
            return
        }
        val pi = buildPendingIntent(reminder, create = true) ?: return
        // Standard AlarmManager inexact/idle-friendly scheduling (no SCHEDULE_EXACT_ALARM needed)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            reminder.triggerAtMillis,
            pi,
        )
    }

    fun cancel(reminder: ReminderEntity) {
        val pi = buildPendingIntent(reminder, create = false)
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
        ReminderNotificationHelper.cancelNotification(context, reminder.id)
    }

    suspend fun rescheduleAllActive() {
        val future = reminderDao.getActiveFutureReminders(System.currentTimeMillis())
        future.forEach { schedule(it) }
    }

    private fun buildPendingIntent(reminder: ReminderEntity, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderNotificationHelper.ACTION_TRIGGER_REMINDER
            putExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, reminder.id)
            putExtra(ReminderNotificationHelper.EXTRA_REMINDER_TITLE, reminder.title)
            putExtra(ReminderNotificationHelper.EXTRA_REMINDER_DESC, reminder.description)
        }
        val baseFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val flags = if (create) baseFlags else (PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        return PendingIntent.getBroadcast(context, reminder.requestCode, intent, flags)
    }
}
