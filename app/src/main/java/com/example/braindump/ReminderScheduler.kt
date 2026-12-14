package com.example.braindump

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single place that talks to AlarmManager. All scheduling in the app goes through here.
 *
 * Alarms are explicit broadcasts to [ReminderReceiver]. The PendingIntent request code is the
 * Room reminder id, so a reminder always maps to exactly one alarm: scheduling again replaces it
 * and [cancel] removes it.
 */
object ReminderScheduler {

    // A PendingIntent can survive a rejected alarm. Track only successful submissions
    // in this process, keyed by both identity and occurrence. Reconcile on resume/boot.
    private val accepted = MutableStateFlow<Map<Int, Long>>(emptyMap())
    val scheduledTimes = accepted.asStateFlow()

    fun forget(id: Int) {
        accepted.update { it - id }
    }

    const val EXTRA_TIME = "reminder_time"
    const val ACTION_REMINDER = "com.example.braindump.ACTION_REMINDER"
    const val EXTRA_REMINDER_ID = "reminder_id"
    const val CHANNEL_ID = "brain_dump_reminders"
    private const val CHANNEL_NAME = "Brain Dump Reminders"
    private const val TAG = "ReminderScheduler"

    private const val PREFS = "brain_dump_settings"
    private const val KEY_DELIVERY_PROBLEM = "reminder_delivery_problem"

    sealed class Result {
        object Scheduled : Result()
        object TimeInPast : Result()
        object ExactAlarmDenied : Result()
        data class Failed(val message: String) : Result()
    }

    // ------------------------------------------------------------------ permissions / status

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    /** True when the app may post notifications and the reminder channel is not muted. */
    fun notificationsAllowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = manager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminders created from your thoughts"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    // ------------------------------------------------------------------ settings screens

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSafely(context, intent)
    }

    /** Opens the system battery-optimisation list. No special permission is required. */
    fun openBatterySettings(context: Context) {
        val primary = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!startSafely(context, primary)) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startSafely(context, fallback)
        }
    }

    private fun startSafely(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No activity for ${intent.action}", e)
        false
    }

    // ------------------------------------------------------------------ scheduling

    private fun alarmIntent(context: Context): Intent =
        Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REMINDER }

    /**
     * Schedules an exact, Doze-friendly alarm. Returns [Result.Scheduled] only when
     * AlarmManager accepted the alarm; never claims success otherwise.
     */
    fun scheduleChecked(
        context: Context,
        reminder: Reminder,
        now: Long = System.currentTimeMillis()
    ): Result {
        val result = try {
            submit(context, reminder, now)
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm rejected for reminder ${reminder.id}", e)
            Result.ExactAlarmDenied
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule reminder ${reminder.id}", e)
            Result.Failed(e.message ?: e.javaClass.simpleName)
        }
        accepted.update { it.afterSubmission(reminder, result) }
        return result
    }

    private fun submit(context: Context, reminder: Reminder, now: Long): Result {
        if (reminder.completed || reminder.reminderTime <= now) return Result.TimeInPast
        val alarmManager = context.getSystemService(AlarmManager::class.java)
            ?: return Result.Failed("AlarmManager is not available on this device.")
        if (!canScheduleExactAlarms(context)) return Result.ExactAlarmDenied

        val intent = alarmIntent(context).apply {
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_TIME, reminder.reminderTime)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminder.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, reminder.reminderTime, pendingIntent
        )
        return Result.Scheduled
    }

    fun cancel(context: Context, reminderId: Int) {
        forget(reminderId)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val existing = PendingIntent.getBroadcast(
            context,
            reminderId,
            alarmIntent(context),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(existing)
        existing.cancel()
    }

    fun recordDeliveryProblem(context: Context, message: String?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (message == null) prefs.edit().remove(KEY_DELIVERY_PROBLEM).apply()
        else prefs.edit().putString(KEY_DELIVERY_PROBLEM, message).apply()
    }

    fun lastDeliveryProblem(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DELIVERY_PROBLEM, null)
}

internal fun Map<Int, Long>.afterSubmission(
    reminder: Reminder, result: ReminderScheduler.Result
): Map<Int, Long> = if (result is ReminderScheduler.Result.Scheduled) {
    this + (reminder.id to reminder.reminderTime)
} else this - reminder.id
