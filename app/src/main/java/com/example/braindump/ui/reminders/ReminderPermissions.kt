package com.example.braindump.ui.reminders

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.braindump.ReminderScheduler

/**
 * Returns a function that asks for the notification permission only when it is actually
 * missing (Android 13+) and then reports whether notifications are usable. It is called when the
 * user does something that needs notifications, never on app launch.
 */
@Composable
fun rememberNotificationPermissionRequester(onResult: (allowed: Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onResult(ReminderScheduler.notificationsAllowed(context))
    }
    return {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else onResult(ReminderScheduler.notificationsAllowed(context))
    }
}
