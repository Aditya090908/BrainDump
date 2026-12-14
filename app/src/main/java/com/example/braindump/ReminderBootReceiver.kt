package com.example.braindump

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Alarms are cleared by a reboot (and by some time changes), so every pending reminder is
 * re-armed from Room. Also runs after an app update and when the user grants the exact-alarm
 * permission, so reminders saved while it was missing get scheduled.
 */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val action = intent.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> Unit
            else -> return
        }
        Log.i(TAG, "Received $action; re-arming reminders")
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.ensureChannel(appContext)
                val count = ReminderRepository.ensureScheduled(appContext, DatabaseProvider.getDatabase(appContext), force = true)
                Log.i(TAG, "Re-armed $count reminder(s) after $action")
            } catch (e: Exception) {
                Log.e(TAG, "Could not re-arm reminders after $action", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ReminderBootReceiver"
    }
}
