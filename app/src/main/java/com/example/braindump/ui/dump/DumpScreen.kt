package com.example.braindump.ui.dump

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.example.braindump.Dump
import com.example.braindump.ui.components.SectionLabel
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.braindump.BrainDumpDatabase
import com.example.braindump.ui.reminders.rememberReminderTime
import com.example.braindump.ParsedReminder
import com.example.braindump.Reminder
import com.example.braindump.ReminderOutcome
import com.example.braindump.ReminderParseResult
import com.example.braindump.ReminderParser
import com.example.braindump.ReminderProblem
import com.example.braindump.ReminderRepository
import com.example.braindump.ReminderScheduler
import com.example.braindump.RepeatKind
import com.example.braindump.ai.AiRuntime
import com.example.braindump.formatTimestamp
import com.example.braindump.getTimestamp
import com.example.braindump.loadFavoriteIds
import com.example.braindump.saveFavoriteIds
import com.example.braindump.saveTimestamp
import com.example.braindump.ui.common.AppSignals
import com.example.braindump.ui.components.AiPromptChip
import com.example.braindump.ui.components.BdIcons
import com.example.braindump.ui.components.BdTextButton
import com.example.braindump.ui.components.EmberButton
import com.example.braindump.ui.components.GlassIconButton
import com.example.braindump.ui.components.GlassSurface
import com.example.braindump.ui.components.GlassTint
import com.example.braindump.ui.components.ThoughtGlassCard
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.bdEnter
import com.example.braindump.ui.motion.bdEnterExpand
import com.example.braindump.ui.motion.bdExit
import com.example.braindump.ui.motion.bdExitShrink
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.motion.rememberBdHaptics
import com.example.braindump.ui.reminders.ReminderEditDialog
import com.example.braindump.ui.reminders.rememberNotificationPermissionRequester
import com.example.braindump.ui.theme.BrainDumpTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What happened on the last save. A reminder is only "scheduled" if AlarmManager accepted it. */
private sealed class SaveResult {
    object ThoughtOnly : SaveResult()
    data class Scheduled(val reminder: Reminder) : SaveResult()
    data class NotScheduled(val reminder: Reminder?, val problem: ReminderProblem, val message: String, val thoughtSaved: Boolean = true) : SaveResult()
}

/**
 * Dump screen. Typing a thought runs the reminder parser live: a detected reminder animates in
 * with its title and time before saving, and can be edited or removed. Saving stores the thought
 * and, if a reminder is attached, schedules it through [ReminderRepository]. All animation is
 * presentation only: saving and scheduling never wait for it.
 */
@Composable
fun DumpScreen(
    database: BrainDumpDatabase,
    onOpenSettings: () -> Unit,
    onOpenAssistant: (AiRuntime.QuickTask?) -> Unit,
    onOpenReminders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("brain_dump_settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val haptics = rememberBdHaptics()
    val focusManager = LocalFocusManager.current
    val resumeTick by AppSignals.resumed.collectAsState()

    var text by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<SaveResult?>(null) }
    val recent by remember(database) { database.dumpDao().observeRecent() }.collectAsState(emptyList())
    var saving by remember { mutableStateOf(false) }
    var favoriteIds by remember { mutableStateOf(loadFavoriteIds(preferences)) }
    val reminders by remember(database) { database.reminderDao().observeReminders() }.collectAsState(emptyList())
    val now = rememberReminderTime(reminders)
    val nextReminder = reminders.firstOrNull { !it.completed && it.reminderTime > now }
    val scheduled by ReminderScheduler.scheduledTimes.collectAsState()
    // Key each choice to the draft. Restoring the same text must not re-enable a dismissed alarm.
    var override by rememberSaveable(text, stateSaver = listSaver<ParsedReminder?, Any>(
        save = { value -> value?.let { listOf(it.title, it.reminderTime, it.repeat.name) }.orEmpty() },
        restore = { if (it.isEmpty()) null else ParsedReminder(it[0] as String, it[1] as Long, RepeatKind.valueOf(it[2] as String)) }
    )) { mutableStateOf<ParsedReminder?>(null) }
    var reminderOff by rememberSaveable(text) { mutableStateOf(false) }
    var editorOpen by rememberSaveable(text) { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var newId by remember { mutableStateOf<Int?>(null) }
    var savedTick by remember { mutableIntStateOf(0) }
    var showSaved by remember { mutableStateOf(false) }

    val draftTime = rememberSaveable(text) { System.currentTimeMillis() }
    val analysis = remember(text, draftTime) { ReminderParser.analyze(text.trim(), draftTime) }
    val detected: ParsedReminder? =
        if (reminderOff) null else override ?: (analysis as? ReminderParseResult.Found)?.reminder
    val rejection = (analysis as? ReminderParseResult.Rejected)?.takeIf { !reminderOff && override == null }

    // Keep the last non-null values so cards can animate OUT while their data is already gone.
    var lastDetected by remember { mutableStateOf<ParsedReminder?>(null) }
    var lastRejection by remember { mutableStateOf<ReminderParseResult.Rejected?>(null) }
    var lastResult by remember { mutableStateOf<SaveResult?>(null) }
    LaunchedEffect(detected) { if (detected != null) lastDetected = detected }
    LaunchedEffect(rejection) { if (rejection != null) lastRejection = rejection }
    LaunchedEffect(result) { if (result != null) lastResult = result }

    LaunchedEffect(savedTick) {
        if (savedTick > 0) {
            showSaved = true
            delay(1400)
            showSaved = false
        }
    }

    LaunchedEffect(resumeTick) { favoriteIds = loadFavoriteIds(preferences) }
    LaunchedEffect(scheduled, result) {
        val r = result
        if (r is SaveResult.NotScheduled && r.reminder != null &&
            scheduled[r.reminder.id] == r.reminder.reminderTime) {
            result = SaveResult.Scheduled(r.reminder)
        }
    }

    fun performSave() {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || saving) return
        saving = true
        val attached = detected
        scope.launch {
            try {
                val dumpId = database.dumpDao().insertDump(Dump(text = trimmed))
                saveTimestamp(preferences, dumpId, System.currentTimeMillis())
                newId = dumpId.toInt()
                savedTick++
                haptics.perform(BdHaptic.Confirm) // the thought is safely stored
                result = if (attached == null) {
                    SaveResult.ThoughtOnly
                } else {
                    when (val outcome = ReminderRepository.createAndSchedule(
                        context, database, dumpId.toInt(), attached.title, trimmed, attached.reminderTime
                    )) {
                        is ReminderOutcome.Scheduled -> SaveResult.Scheduled(outcome.reminder)
                        is ReminderOutcome.NotScheduled -> SaveResult.NotScheduled(outcome.reminder, outcome.problem, outcome.message)
                    }
                }
                focusManager.clearFocus(force = true)
                text = ""
            } catch (e: Exception) {
                android.util.Log.e("DumpScreen", "Saving failed", e)
                result = SaveResult.NotScheduled(null, ReminderProblem.DATABASE_ERROR, "Couldn't save your thought: ${e.message ?: e.javaClass.simpleName}", thoughtSaved = false)
            } finally {
                saving = false
            }
        }
    }

    // Ask for notification permission only now, when a reminder actually needs it.
    val requestNotifications = rememberNotificationPermissionRequester { performSave() }
    val onSave: () -> Unit = {
        if (detected != null && !ReminderScheduler.notificationsAllowed(context)) requestNotifications()
        else performSave()
    }

    val composerEdge by animateColorAsState(
        targetValue = if (focused) c.accentBorder else c.glassBorder,
        animationSpec = motionSpec(BdMotion.base()),
        label = "composerEdge"
    )
    val composerElevation by animateDpAsState(
        targetValue = if (focused) 22.dp else 16.dp,
        animationSpec = motionSpec(BdMotion.base()),
        label = "composerElevation"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Dump", style = t.headline, color = c.textPrimary)
            GlassIconButton(BdIcons.Settings, "Settings", onOpenSettings)
        }

        Spacer(Modifier.height(16.dp))
        Text("What\u2019s on your mind?", style = t.displayMedium, color = c.textPrimary)
        Spacer(Modifier.height(16.dp))

        GlassSurface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            elevation = composerElevation,
            edgeColor = composerEdge
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) {
                    BasicTextField(
                        value = text,
                        readOnly = saving,
                        onValueChange = {
                            text = it
                            result = null
                        },
                        textStyle = t.thought.copy(color = c.textPrimary),
                        cursorBrush = SolidColor(c.accentDefault),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                        maxLines = 8
                    )
                    if (text.isEmpty()) Text("Capture a thought\u2026", style = t.thought, color = c.textTertiary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    EmberButton(
                        text = "Save thought",
                        onClick = onSave,
                        enabled = text.isNotBlank() && !saving,
                        success = showSaved
                    )
                }
            }
        }

        // Reminder detected / rejected / removed: each card animates in and out.
        AnimatedVisibility(visible = text.isNotBlank() && detected != null, enter = bdEnterExpand(), exit = bdExitShrink()) {
            Column {
                Spacer(Modifier.height(16.dp))
                (detected ?: lastDetected)?.let {
                    ReminderDetectedCard(reminder = it, onEdit = { editorOpen = true }, onRemove = { reminderOff = true })
                }
            }
        }
        AnimatedVisibility(visible = text.isNotBlank() && rejection != null, enter = bdEnterExpand(), exit = bdExitShrink()) {
            Column {
                Spacer(Modifier.height(16.dp))
                (rejection ?: lastRejection)?.let { rej ->
                    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), tint = GlassTint.Warm, elevation = 0.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Reminder not scheduled", style = t.titleSmall, color = c.stateDanger)
                            Text(rej.reason, style = t.bodyMedium, color = c.textPrimary)
                            Text("The thought will still be saved.", style = t.bodySmall, color = c.textSecondary)
                            BdTextButton(onClick = { editorOpen = true }) { Text("Set a time manually") }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = text.isNotBlank() && reminderOff && analysis is ReminderParseResult.Found,
            enter = bdEnterExpand(), exit = bdExitShrink()
        ) {
            Column {
                Spacer(Modifier.height(8.dp))
                BdTextButton(onClick = { reminderOff = false }) { Text("Reminder removed. Undo") }
            }
        }

        AnimatedVisibility(visible = result != null, enter = bdEnterExpand(), exit = bdExitShrink()) {
            Column {
                Spacer(Modifier.height(16.dp))
                (result ?: lastResult)?.let { SaveResultCard(it, context) }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("Ask BrainDump AI")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiPromptChip("Summarise", onClick = { onOpenAssistant(AiRuntime.QuickTask.SUMMARISE) })
            AiPromptChip("Extract tasks", onClick = { onOpenAssistant(AiRuntime.QuickTask.EXTRACT_TASKS) })
            AiPromptChip("Deadlines", onClick = { onOpenAssistant(AiRuntime.QuickTask.DEADLINES) })
            AiPromptChip("Ask anything", onClick = { onOpenAssistant(null) })
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("Reminders")
        Spacer(Modifier.height(12.dp))
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), onClick = onOpenReminders) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BdIcons.Bell, contentDescription = null, modifier = Modifier.size(20.dp), tint = c.accentDefault)
                Column(Modifier.weight(1f).padding(start = 12.dp).animateContentSize(motionSpec(BdMotion.settleSpring()))) {
                    val next = nextReminder
                    Text(next?.title ?: "No upcoming reminders", style = t.titleSmall, color = c.textPrimary, maxLines = 1)
                    if (next != null) Text(formatTimestamp(next.reminderTime), style = t.labelMedium, color = c.textSecondary)
                }
                Text(if (nextReminder != null) "View all" else "Manage", style = t.labelLarge, color = c.accentDefault)
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("Recent")
        Spacer(Modifier.height(12.dp))
        // Animate inside each surface so the list never clips the card shadows.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (recent.isEmpty()) {
                val appear = remember { MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(visibleState = appear, enter = bdEnter(), exit = bdExit()) {
                    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                        Text("Your thoughts are safe here.", Modifier.fillMaxWidth().padding(24.dp), style = t.bodyLarge, color = c.textSecondary)
                    }
                }
            } else {
                recent.forEach { dump ->
                    androidx.compose.runtime.key(dump.id) {
                        // Only the thought that was just saved slides in; existing cards appear instantly.
                        val enter = remember { MutableTransitionState(dump.id != newId).apply { targetState = true } }
                        AnimatedVisibility(visibleState = enter, enter = bdEnter(), exit = bdExit()) {
                            ThoughtGlassCard(
                                text = dump.text,
                                meta = formatTimestamp(getTimestamp(preferences, dump.id)),
                                isFavorite = dump.id in favoriteIds,
                                onToggleFavorite = {
                                    val updated = favoriteIds.toMutableSet()
                                    if (!updated.add(dump.id)) updated.remove(dump.id)
                                    favoriteIds = updated
                                    saveFavoriteIds(preferences, updated)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        val base = detected
        ReminderEditDialog(
            heading = if (base == null) "Set reminder time" else "Edit reminder",
            initialTitle = base?.title ?: (analysis as? ReminderParseResult.Rejected)?.title ?: "Reminder",
            initialTime = base?.reminderTime ?: (System.currentTimeMillis() + 3_600_000L),
            confirmLabel = "Use this",
            onConfirm = { title, time ->
                override = ParsedReminder(title, time, ReminderParser.detectRepeat(text))
                reminderOff = false
            },
            onDismiss = { editorOpen = false }
        )
    }
}

@Composable
private fun ReminderDetectedCard(reminder: ParsedReminder, onEdit: () -> Unit, onRemove: () -> Unit) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), tint = GlassTint.Warm, elevation = 0.dp) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(BdIcons.Clock, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.accentDefault)
                Text("Reminder detected", Modifier.padding(start = 8.dp), style = t.labelMedium, color = c.accentDefault)
            }
            Text(reminder.title, Modifier.padding(top = 4.dp), style = t.titleSmall, color = c.textPrimary)
            Text(
                formatTimestamp(reminder.reminderTime) + when (reminder.repeat) {
                    RepeatKind.DAILY -> " \u00b7 repeats daily"
                    RepeatKind.WEEKLY -> " \u00b7 repeats weekly"
                    RepeatKind.NONE -> ""
                },
                style = t.bodyMedium, color = c.textSecondary
            )
            Text("It will be scheduled when you save.", style = t.bodySmall, color = c.textTertiary)
            Row {
                BdTextButton(onClick = onEdit) { Text("Edit") }
                BdTextButton(onClick = onRemove) { Text("Don\u2019t remind") }
            }
        }
    }
}

@Composable
private fun SaveResultCard(result: SaveResult, context: Context) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    when (result) {
        is SaveResult.ThoughtOnly -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(BdIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = c.stateSuccess)
            Text("Thought saved", Modifier.padding(start = 6.dp), style = t.labelLarge, color = c.stateSuccess)
        }
        is SaveResult.Scheduled -> GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), elevation = 0.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BdIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = c.stateSuccess)
                    Text("Thought saved and reminder scheduled", Modifier.padding(start = 6.dp), style = t.labelLarge, color = c.stateSuccess)
                }
                Text("${result.reminder.title} \u00b7 ${formatTimestamp(result.reminder.reminderTime)}", style = t.bodyMedium, color = c.textPrimary)
                if (!ReminderScheduler.notificationsAllowed(context)) {
                    Text("Notifications are blocked for BrainDump, so this reminder would not show up.", style = t.bodySmall, color = c.stateDanger)
                    BdTextButton(onClick = { ReminderScheduler.openNotificationSettings(context) }) { Text("Open notification settings") }
                }
            }
        }
        is SaveResult.NotScheduled -> GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), tint = GlassTint.Warm, elevation = 0.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (result.thoughtSaved) "Thought saved, reminder not scheduled" else "Not saved",
                    style = t.labelLarge, color = c.stateDanger
                )
                Text(result.message, style = t.bodyMedium, color = c.textPrimary)
                if (result.problem == ReminderProblem.EXACT_ALARM_PERMISSION) {
                    Text("Allow it, then come back: the reminder is scheduled automatically.", style = t.bodySmall, color = c.textSecondary)
                    BdTextButton(onClick = { ReminderScheduler.openExactAlarmSettings(context) }) { Text("Allow exact alarms") }
                }
            }
        }
    }
}
