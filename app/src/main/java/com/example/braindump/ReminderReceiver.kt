package com.example.braindump

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives the alarm, shows the notification and re-arms repeating reminders.
 *
 * The reminder is re-read from Room so edits are respected and deleted or completed reminders
 * never notify (stale alarms are ignored). Every early exit is logged, and a blocked
 * notification is recorded so the Reminders screen can tell the user why nothing appeared.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1)
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(appContext, reminderId, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle reminder $reminderId", e)
                ReminderScheduler.recordDeliveryProblem(appContext, "Reminder failed: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, reminderId: Int, intent: Intent) {
        if (reminderId < 0) {
            Log.w(TAG, "Alarm received without a reminder id; ignored")
            return
        }
        val database = DatabaseProvider.getDatabase(context)
        val occurrence = intent.getLongExtra(ReminderScheduler.EXTRA_TIME, -1L).takeIf { it > 0 }
        ReminderRepository.deliver(context, database, reminderId, occurrence)
    }

    private companion object {
        const val TAG = "ReminderReceiver"
    }
}

/** Builds and posts the reminder notification. */
object ReminderNotifier {
    private const val TAG = "ReminderNotifier"

    /** Returns true if the notification was handed to the system. */
    fun show(context: Context, reminder: Reminder): Boolean {
        ReminderScheduler.ensureChannel(context)
        if (!ReminderScheduler.notificationsAllowed(context)) {
            val msg = "A reminder (\"${reminder.title}\") fired but notifications are blocked for BrainDump."
            Log.w(TAG, msg)
            ReminderScheduler.recordDeliveryProblem(context, msg)
            return false
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context, reminder.id, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title)
            .setContentText(reminder.originalText)
            .setStyle(Notification.BigTextStyle().bigText(reminder.originalText))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setWhen(reminder.reminderTime)
            .setShowWhen(true)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(reminder.id, notification)
        ReminderScheduler.recordDeliveryProblem(context, null)
        Log.i(TAG, "Notification posted for reminder ${reminder.id}")
        return true
    }
}
