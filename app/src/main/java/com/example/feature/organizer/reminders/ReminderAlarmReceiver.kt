package com.example.feature.organizer.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.OmniKitApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val app = context.applicationContext as? OmniKitApplication
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = app?.container?.database?.reminderDao()
                if (intent.action == ReminderNotificationHelper.ACTION_DISMISS_REMINDER) {
                    dao?.markDismissed(reminderId)
                    ReminderNotificationHelper.cancelNotification(context, reminderId)
                } else {
                    val entity = dao?.getById(reminderId)
                    if (entity != null && entity.isEnabled && !entity.isDismissed) {
                        ReminderNotificationHelper.showReminderNotification(
                            context = context,
                            reminderId = entity.id,
                            title = entity.title,
                            description = entity.description,
                        )
                        // Mark fired reminder disabled once triggered so reboot doesn't replay stale alarms
                        dao.update(entity.copy(isEnabled = false, updatedAt = System.currentTimeMillis()))
                    } else if (entity == null) {
                        val title = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_TITLE).orEmpty()
                        val desc = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_DESC).orEmpty()
                        ReminderNotificationHelper.showReminderNotification(context, reminderId, title, desc)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
