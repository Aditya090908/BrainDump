package com.example.braindump.ui.reminders

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.components.BdDialog
import com.example.braindump.ui.components.BdDialogActions
import com.example.braindump.ui.components.BdDialogButton
import com.example.braindump.ui.components.BdDialogButtonStyle
import com.example.braindump.ui.components.BdDialogTitle
import com.example.braindump.ui.motion.bdEnterExpand
import com.example.braindump.ui.motion.bdExitShrink
import com.example.braindump.ui.theme.BrainDumpTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Edit a reminder's title, date and time in the frosted glass dialog. The date and time pickers
 * are the system dialogs (the platform draws those, so they cannot be blurred or restyled).
 * Save stays disabled until the chosen time is in the future. [onConfirm] runs immediately; the
 * dialog then plays its exit and calls [onDismiss], so callers should clear their "open" state in
 * [onDismiss] only.
 */
@Composable
fun ReminderEditDialog(
    heading: String,
    initialTitle: String,
    initialTime: Long,
    confirmLabel: String,
    onConfirm: (title: String, time: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = BrainDumpTheme.colors
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var time by rememberSaveable { mutableStateOf(initialTime) }
    var inFuture by androidx.compose.runtime.remember(time) { mutableStateOf(time > System.currentTimeMillis()) }
    LaunchedEffect(time) {
        delay((time - System.currentTimeMillis()).coerceAtLeast(0))
        inFuture = false
    }
    val dateText = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(time))
    val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(time))

    BdDialog(onDismiss = onDismiss) { close ->
        BdDialogTitle(heading)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BdDialogButton(
                text = "Date: $dateText",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val c = Calendar.getInstance().apply { timeInMillis = time }
                    val dialog = DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            val next = Calendar.getInstance().apply {
                                timeInMillis = time
                                set(y, m, d)
                            }
                            time = next.timeInMillis
                        },
                        c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
                    )
                    dialog.datePicker.minDate = System.currentTimeMillis() - 1000
                    dialog.show()
                }
            )
            BdDialogButton(
                text = "Time: $timeText",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val c = Calendar.getInstance().apply { timeInMillis = time }
                    TimePickerDialog(
                        context,
                        { _, h, min ->
                            val next = Calendar.getInstance().apply {
                                timeInMillis = time
                                set(Calendar.HOUR_OF_DAY, h)
                                set(Calendar.MINUTE, min)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            time = next.timeInMillis
                        },
                        c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE),
                        DateFormat.is24HourFormat(context)
                    ).show()
                }
            )
        }
        AnimatedVisibility(visible = !inFuture, enter = bdEnterExpand(), exit = bdExitShrink()) {
            Text("Pick a time in the future.", style = BrainDumpTheme.type.bodySmall, color = colors.stateDanger)
        }
        BdDialogActions {
            BdDialogButton(text = "Cancel", onClick = close)
            BdDialogButton(
                text = confirmLabel,
                style = BdDialogButtonStyle.Primary,
                enabled = inFuture && title.isNotBlank(),
                onClick = {
                    if (time > System.currentTimeMillis()) {
                        onConfirm(title.trim(), time)
                        close()
                    } else inFuture = false
                }
            )
        }
    }
}
