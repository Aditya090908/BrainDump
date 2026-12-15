package com.example.braindump.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.braindump.BrainDumpDatabase
import com.example.braindump.Reminder
import com.example.braindump.ReminderOutcome
import com.example.braindump.ReminderParser
import com.example.braindump.ReminderRepository
import com.example.braindump.ReminderScheduler
import com.example.braindump.RepeatKind
import com.example.braindump.formatTimestamp
import com.example.braindump.ui.common.AppSignals
import com.example.braindump.ui.components.BdDialog
import com.example.braindump.ui.components.BdDialogActions
import com.example.braindump.ui.components.BdDialogBody
import com.example.braindump.ui.components.BdDialogButton
import com.example.braindump.ui.components.BdDialogButtonStyle
import com.example.braindump.ui.components.BdDialogTitle
import com.example.braindump.ui.components.BdIcons
import com.example.braindump.ui.components.BdIconButton
import com.example.braindump.ui.components.BdTextButton
import com.example.braindump.ui.components.SwipeToDelete
import com.example.braindump.ui.components.EmberButton
import com.example.braindump.ui.components.GlassChip
import com.example.braindump.ui.components.GlassIconButton
import com.example.braindump.ui.components.GlassSurface
import com.example.braindump.ui.components.GlassTint
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.bdEnterExpand
import com.example.braindump.ui.motion.bdExitShrink
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.theme.BrainDumpTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Reminder management: health of notifications/alarms, test reminder, upcoming and past lists. */
@Composable
fun RemindersScreen(
    database: BrainDumpDatabase,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val scope = rememberCoroutineScope()
    val reduce = LocalBdReduceMotion.current
    val resumeTick by AppSignals.resumed.collectAsState()

    val reminders by remember(database) { database.reminderDao().observeReminders() }.collectAsState(emptyList())
    val scheduled by ReminderScheduler.scheduledTimes.collectAsState()
    val delivery by ReminderRepository.deliveryTick.collectAsState()
    var showPast by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var notificationsOk by remember { mutableStateOf(ReminderScheduler.notificationsAllowed(context)) }
    var exactOk by remember { mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context)) }
    var deliveryProblem by remember { mutableStateOf(ReminderScheduler.lastDeliveryProblem(context)) }
    var askedNotifications by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // text, isError
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var deleting by remember { mutableStateOf<Reminder?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var lastFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(feedback) {
        val f = feedback
        if (f != null) {
            lastFeedback = f
            // Success messages clear themselves; problems stay until dismissed.
            if (!f.second) {
                delay(4000)
                if (feedback == f) feedback = null
            }
        }
    }

    LaunchedEffect(resumeTick, refresh, delivery) {
        notificationsOk = ReminderScheduler.notificationsAllowed(context)
        exactOk = ReminderScheduler.canScheduleExactAlarms(context)
        deliveryProblem = ReminderScheduler.lastDeliveryProblem(context)
    }

    fun report(outcome: ReminderOutcome, success: String) {
        feedback = when (outcome) {
            is ReminderOutcome.Scheduled -> success to false
            is ReminderOutcome.NotScheduled -> outcome.message to true
        }
        refresh++
    }

    fun runTest() {
        scope.launch {
            report(
                ReminderRepository.scheduleTest(context, database),
                "Test reminder scheduled. Leave the app or lock the phone: a real notification should appear in about a minute."
            )
        }
    }

    val requestNotifications = rememberNotificationPermissionRequester { allowed ->
        notificationsOk = allowed
        askedNotifications = true
    }
    val requestThenTest = rememberNotificationPermissionRequester { allowed ->
        notificationsOk = allowed
        askedNotifications = true
        if (allowed) runTest()
        else feedback = "Test skipped. Enable notifications and try again." to true
    }

    val now = rememberReminderTime(reminders)
    val upcoming = reminders.filter { !it.completed && it.reminderTime > now }.sortedBy { it.reminderTime }
    val past = reminders.filter { it.completed || it.reminderTime <= now }.sortedByDescending { it.reminderTime }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassIconButton(BdIcons.Back, "Back", onBack)
                Text("Reminders", style = t.headline, color = c.textPrimary)
            }
        }

        item(key = "feedback") {
            AnimatedVisibility(visible = feedback != null, enter = bdEnterExpand(), exit = bdExitShrink()) {
                val (text, isError) = feedback ?: lastFeedback ?: ("" to false)
                GlassSurface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    tint = if (isError) GlassTint.Warm else GlassTint.Ai,
                    elevation = 0.dp
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Text(
                            text,
                            modifier = Modifier.weight(1f),
                            style = t.bodyMedium,
                            color = if (isError) c.stateDanger else c.textPrimary
                        )
                        BdTextButton(onClick = { feedback = null }) { Text("OK") }
                    }
                }
            }
        }

        // Health: everything a reminder needs in order to actually appear
        item {
            GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Delivery check", style = t.titleSmall, color = c.textPrimary)
                    HealthRow(
                        ok = notificationsOk,
                        label = if (notificationsOk) "Notifications allowed" else "Notifications blocked: reminders can't appear",
                        action = if (notificationsOk) null else if (askedNotifications) "Open settings" else "Allow",
                        onAction = {
                            if (askedNotifications) ReminderScheduler.openNotificationSettings(context)
                            else requestNotifications()
                        }
                    )
                    HealthRow(
                        ok = exactOk,
                        label = if (exactOk) "Exact alarms allowed" else "Exact alarms needed so reminders fire on time",
                        action = if (exactOk) null else "Allow",
                        onAction = { ReminderScheduler.openExactAlarmSettings(context) }
                    )
                    deliveryProblem?.let {
                        Text("Last problem: $it", style = t.bodySmall, color = c.stateDanger)
                    }
                    Text(
                        "On iQOO / Vivo phones, also allow BrainDump to auto-start and run in the background and remove battery restrictions. Menu names vary by software version.",
                        style = t.bodySmall,
                        color = c.textTertiary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BdTextButton(onClick = { ReminderScheduler.openBatterySettings(context) }) { Text("Battery settings") }
                        EmberButton(
                            text = "Test in 60 s",
                            leadingIcon = BdIcons.Bell,
                            onClick = { if (notificationsOk) runTest() else requestThenTest() }
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("Upcoming (${upcoming.size})", selected = !showPast, onClick = { showPast = false })
                GlassChip("Past (${past.size})", selected = showPast, onClick = { showPast = true })
            }
        }

        val list = if (showPast) past else upcoming
        if (list.isEmpty()) {
            item {
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Text(
                        if (showPast) "Nothing here yet. Fired and completed reminders appear here."
                        else "No upcoming reminders. On the Dump screen, write something like \u201cRemind me to call Rahul tomorrow at 10 AM\u201d.",
                        modifier = Modifier.padding(20.dp),
                        style = t.bodyMedium,
                        color = c.textSecondary
                    )
                }
            }
        } else {
            items(list, key = { it.id }) { reminder ->
                SwipeToDelete(
                    modifier = if (reduce) Modifier else Modifier.animateItem(),
                    onTrigger = { deleting = reminder }
                ) {
                    ReminderCard(
                        reminder = reminder,
                        scheduled = !reminder.completed && reminder.reminderTime > now &&
                            exactOk && scheduled[reminder.id] == reminder.reminderTime,
                        onComplete = {
                            scope.launch {
                                try {
                                    ReminderRepository.complete(context, database, reminder)
                                    feedback = "Marked as completed." to false
                                } catch (e: Exception) {
                                    feedback = "Couldn't update the reminder: ${e.message ?: e.javaClass.simpleName}" to true
                                }
                                refresh++
                            }
                        },
                        onEdit = { editing = reminder },
                        onDelete = { deleting = reminder },
                        onFix = {
                            if (!exactOk) ReminderScheduler.openExactAlarmSettings(context)
                            else scope.launch {
                                try {
                                    report(ReminderRepository.retry(context, database, reminder.id), "Reminder scheduled.")
                                } catch (e: Exception) {
                                    feedback = "Couldn’t retry. Please check the reminder and try again." to true
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    editing?.let { r ->
        ReminderEditDialog(
            heading = "Edit reminder",
            initialTitle = r.title,
            initialTime = if (r.reminderTime > System.currentTimeMillis()) r.reminderTime else System.currentTimeMillis() + 3_600_000L,
            confirmLabel = "Save",
            onConfirm = { title, time ->
                scope.launch { report(ReminderRepository.edit(context, database, r, title, time), "Reminder updated and rescheduled.") }
            },
            onDismiss = { editing = null }
        )
    }

    deleting?.let { r ->
        BdDialog(onDismiss = { deleting = null }) { close ->
            BdDialogTitle("Delete reminder?")
            BdDialogBody("\u201c${r.title}\u201d will be removed and its alarm cancelled. The thought itself stays in your library.")
            BdDialogActions {
                BdDialogButton(text = "Cancel", onClick = close)
                BdDialogButton(
                    text = "Delete",
                    style = BdDialogButtonStyle.Destructive,
                    haptic = BdHaptic.Confirm,
                    onClick = {
                        // The delete and the alarm cancellation start immediately; only the dialog's exit animates.
                        scope.launch {
                            try {
                                ReminderRepository.delete(context, database, r)
                                feedback = "Reminder deleted and its alarm cancelled." to false
                            } catch (e: Exception) {
                                feedback = "Couldn't delete the reminder: ${e.message ?: e.javaClass.simpleName}" to true
                            }
                            refresh++
                        }
                        close()
                    }
                )
            }
        }
    }
}

@Composable
private fun HealthRow(ok: Boolean, label: String, action: String?, onAction: () -> Unit) {
    val c = BrainDumpTheme.colors
    val tint by animateColorAsState(
        targetValue = if (ok) c.stateSuccess else c.stateWarning,
        animationSpec = motionSpec(BdMotion.base()),
        label = "healthTint"
    )
    Row(Modifier.fillMaxWidth().animateContentSize(motionSpec(BdMotion.settleSpring())), verticalAlignment = Alignment.CenterVertically) {
        Crossfade(targetState = ok, animationSpec = motionSpec(BdMotion.base()), label = "healthIcon") { good ->
            Icon(
                if (good) BdIcons.Check else BdIcons.Clock,
                contentDescription = if (good) "OK" else "Needs attention",
                modifier = Modifier.size(18.dp),
                tint = tint
            )
        }
        Crossfade(
            targetState = label,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            animationSpec = motionSpec(BdMotion.base()),
            label = "healthLabel"
        ) { text -> Text(text, style = BrainDumpTheme.type.bodyMedium, color = c.textPrimary) }
        AnimatedVisibility(visible = action != null, enter = bdEnterExpand(), exit = bdExitShrink()) {
            BdTextButton(onClick = onAction) { Text(action ?: "") }
        }
    }
}

@Composable
private fun ReminderCard(
    modifier: Modifier = Modifier,
    reminder: Reminder,
    scheduled: Boolean,
    onComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onFix: () -> Unit
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val upcoming = !reminder.completed && reminder.reminderTime > System.currentTimeMillis()
    val repeat = ReminderParser.detectRepeat(reminder.originalText)
    GlassSurface(modifier.fillMaxWidth().animateContentSize(motionSpec(BdMotion.settleSpring())), shape = RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(start = 6.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CompleteButton(completed = reminder.completed, onClick = onComplete)
            Column(Modifier.weight(1f)) {
                val titleColor by animateColorAsState(
                    targetValue = if (reminder.completed) c.textTertiary else c.textPrimary,
                    animationSpec = motionSpec(BdMotion.base()),
                    label = "reminderTitle"
                )
                Text(
                    reminder.title,
                    style = t.titleSmall,
                    color = titleColor,
                    textDecoration = if (reminder.completed) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    formatTimestamp(reminder.reminderTime) +
                        when (repeat) {
                            RepeatKind.DAILY -> " · repeats daily"
                            RepeatKind.WEEKLY -> " · repeats weekly"
                            RepeatKind.NONE -> ""
                        },
                    style = t.labelMedium,
                    color = c.textSecondary
                )
                when {
                    reminder.completed -> Text("Completed", style = t.labelSmall, color = c.stateSuccess)
                    !upcoming -> Text("Past", style = t.labelSmall, color = c.textTertiary)
                    scheduled -> Text("Scheduled", style = t.labelSmall, color = c.stateSuccess)
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Not scheduled", style = t.labelSmall, color = c.stateDanger)
                        BdTextButton(onClick = onFix) { Text("Fix") }
                    }
                }
            }
            BdIconButton(onClick = onEdit) { Icon(BdIcons.Pen, contentDescription = "Edit reminder", tint = c.textSecondary) }
            BdIconButton(onClick = onDelete) { Icon(BdIcons.Trash, contentDescription = "Delete reminder", tint = c.textSecondary) }
        }
    }
}

/** Completion check: the tick pops and turns green when a reminder is completed. */
@Composable
private fun CompleteButton(completed: Boolean, onClick: () -> Unit) {
    val c = BrainDumpTheme.colors
    val reduce = LocalBdReduceMotion.current
    val pop = remember { Animatable(1f) }
    var firstRun by remember { mutableStateOf(true) }
    LaunchedEffect(completed) {
        if (firstRun) firstRun = false
        else if (completed && !reduce) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, BdMotion.popSpring())
        }
    }
    val tint by animateColorAsState(
        targetValue = if (completed) c.stateSuccess else c.textTertiary,
        animationSpec = motionSpec(BdMotion.base()),
        label = "completeTint"
    )
    BdIconButton(onClick = onClick, enabled = !completed, haptic = BdHaptic.Confirm) {
        Icon(
            BdIcons.Check,
            contentDescription = if (completed) "Completed" else "Mark completed",
            tint = tint,
            modifier = Modifier.graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
        )
    }
}
