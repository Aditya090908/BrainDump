package com.example.braindump.ui.assistant

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.braindump.BrainDumpDatabase
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.braindump.ai.ThoughtItem
import com.example.braindump.ui.components.BdDialog
import com.example.braindump.ui.components.BdDialogTitle
import com.example.braindump.ui.reminders.rememberNotificationPermissionRequester
import com.example.braindump.ai.AiRuntime
import com.example.braindump.ai.AiPrompts
import com.example.braindump.ui.common.AppSignals
import androidx.compose.foundation.verticalScroll
import com.example.braindump.ui.components.AiPromptChip
import com.example.braindump.ui.components.BdIcons
import com.example.braindump.ui.components.BdDialogActions
import com.example.braindump.ui.components.BdDialogButton
import com.example.braindump.ui.components.BdDialogButtonStyle
import com.example.braindump.ui.components.BdSheet
import com.example.braindump.ui.components.BdTextButton
import com.example.braindump.ui.components.EmberButton
import com.example.braindump.ui.components.GlassIconButton
import com.example.braindump.ui.components.GlassSurface
import com.example.braindump.ui.components.GlassTint
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.LocalBdOverlay
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.bdEnterExpand
import com.example.braindump.ui.motion.bdExitShrink
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.motion.rememberBdHaptics
import com.example.braindump.ui.theme.BrainDumpTheme

/**
 * The real assistant: chat with the on-device Gemma model, grounded in saved thoughts only when
 * those thoughts are put into the prompt (the note under each answer says how many).
 *
 * Answers arrive from the model as one finished piece of text (the inference API used here
 * returns the whole reply), so the answer card animates in as a whole; this is not token streaming.
 */
@Composable
fun AssistantScreen(
    database: BrainDumpDatabase,
    initialTask: AiRuntime.QuickTask?,
    onTaskConsumed: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val reduce = LocalBdReduceMotion.current
    val haptics = rememberBdHaptics()

    val state by AiRuntime.state.collectAsState()
    val messages by AiRuntime.messages.collectAsState()
    val phase by AiRuntime.phase.collectAsState()
    val busy = phase != null
    val focus = LocalFocusManager.current
    var source by remember { mutableStateOf<ThoughtItem?>(null) }
    var confirmationId by rememberSaveable { mutableStateOf<Long?>(null) }
    val requestPermission = rememberNotificationPermissionRequester {
        confirmationId?.let { AiRuntime.resolveProposal(it, true, database) }
        confirmationId = null
    }
    val scopeIds by AiRuntime.scopeIds.collectAsState()

    var input by rememberSaveable { mutableStateOf("") }
    var showScope by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    // The field can stay focused after Back dismisses the keyboard.
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val listState = rememberLazyListState()
    val ready = state is AiRuntime.ModelState.Ready
    val canSend = remember(input, state) {
        input.isNotBlank() && input.trim().length <= AiPrompts.MAX_QUESTION_CHARS && state.accepts(input)
    }

    // Messages that already existed when the screen opened appear instantly; new ones animate in.
    val knownIds = remember { AiRuntime.messages.value.map { it.id }.toSet() }

    // Load once when the screen opens; the runtime never reloads an already-loaded model.
    val foreground by AppSignals.foreground.collectAsState()
    LaunchedEffect(foreground, state) {
        if (foreground && state == AiRuntime.ModelState.NotLoaded) AiRuntime.ensureLoaded()
    }

    // Quick action launched from the Dump screen: run it once the model is ready.
    LaunchedEffect(initialTask, state, busy) {
        if (initialTask != null && ready && !busy) {
            if (AiRuntime.runQuickTask(initialTask, database)) onTaskConsumed()
        }
    }

    LaunchedEffect(messages.size, busy) {
        val count = messages.size + if (busy) 1 else 0
        if (count > 0) {
            if (reduce) listState.scrollToItem(count - 1) else listState.animateScrollToItem(count - 1)
        }
    }

    fun send() {
        val text = input.trim()
        if (!canSend || busy) return
        if (AiRuntime.sendUserMessage(text, database)) {
            if (initialTask != null) onTaskConsumed()
            input = ""
            focus.clearFocus()
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Header
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(BdIcons.Back, "Back", onBack)
                Text("BrainDump AI", modifier = Modifier.weight(1f).padding(start = 12.dp), style = t.headline, color = c.textPrimary)
                AnimatedVisibility(
                    visible = messages.isNotEmpty(),
                    enter = if (reduce) fadeIn(snap()) else fadeIn(BdMotion.base()) + scaleIn(BdMotion.popSpring(), initialScale = 0.6f),
                    exit = if (reduce) fadeOut(snap()) else fadeOut(BdMotion.fast()) + scaleOut(BdMotion.fast(), targetScale = 0.6f)
                ) {
                    GlassIconButton(BdIcons.Plus, "New conversation", { AiRuntime.newConversation() }, enabled = !busy)
                }
            }

            // Keep fixed controls out of the keyboard's way on compact displays.
            val unavailable = state is AiRuntime.ModelState.Failed
            if (!keyboardOpen && !unavailable) {
                ModelStatus(state, busy, onRetry = { AiRuntime.retryLoad() })
            } else if (!keyboardOpen && messages.isNotEmpty()) {
                BdTextButton(onClick = { AiRuntime.retryLoad() }, enabled = !busy) {
                    Text("Reminders only · Retry model")
                }
            }

            // Which thoughts the assistant may read
            if (!keyboardOpen && !unavailable) GlassSurface(
                Modifier.fillMaxWidth().padding(top = 10.dp).animateContentSize(motionSpec(BdMotion.settleSpring())),
                shape = RoundedCornerShape(16.dp),
                elevation = 0.dp,
                onClick = { if (!busy) showScope = true },
                role = Role.Button,
                onClickLabel = "Choose which thoughts the assistant can read"
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(BdIcons.Library, contentDescription = null, modifier = Modifier.size(18.dp), tint = c.textSecondary)
                    Crossfade(
                        targetState = scopeIds.size,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        animationSpec = motionSpec(BdMotion.base()),
                        label = "scopeLabel"
                    ) { n ->
                        Text(
                            if (n == 0) "Reading: all saved thoughts, as needed" else "Reading: $n selected thought${if (n == 1) "" else "s"}",
                            style = t.labelLarge,
                            color = c.textPrimary
                        )
                    }
                    Text("Change", style = t.labelMedium, color = c.accentDefault)
                }
            }

            // Conversation
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
                AnimatedContent(
                    targetState = messages.isEmpty() && !busy,
                    transitionSpec = {
                        if (reduce) fadeIn(snap()) togetherWith fadeOut(snap())
                        else (fadeIn(BdMotion.enter()) + scaleIn(BdMotion.enter(), initialScale = 0.96f)) togetherWith
                            fadeOut(BdMotion.leave())
                    },
                    label = "conversationSwitch"
                ) { empty ->
                    if (empty && unavailable) {
                        // The full model path may span many lines. Bound it to the scrollable pane.
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            ModelStatus(state, busy, onRetry = { AiRuntime.retryLoad() })
                        }
                    } else if (empty) {
                        EmptyAssistant(enabled = ready) { task -> AiRuntime.runQuickTask(task, database) }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(messages, key = { it.id }) { message ->
                                EnterAnimated(animate = message.id !in knownIds, fromEnd = message.role == AiRuntime.Role.User) {
                                    MessageBubble(
                                        message, last = messages.lastOrNull()?.id == message.id && !busy,
                                        onSource = { source = it },
                                        onConfirm = {
                                            if (confirmationId == null) {
                                                confirmationId = message.id
                                                requestPermission()
                                            }
                                        },
                                        onCancel = { AiRuntime.resolveProposal(message.id, false, database) }
                                    )
                                }
                            }
                            if (busy) item(key = "thinking") {
                                EnterAnimated(animate = true, fromEnd = false) { phase?.let { ThinkingBubble(it.label) } }
                            }
                        }
                    }
                }
            }

            // Quick actions while chatting
            AnimatedVisibility(visible = ready && !keyboardOpen && messages.isNotEmpty(), enter = bdEnterExpand(), exit = bdExitShrink()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiRuntime.QuickTask.values().forEach { task ->
                        AiPromptChip(
                            text = when (task) {
                                AiRuntime.QuickTask.SUMMARISE -> "Summarise"
                                AiRuntime.QuickTask.EXTRACT_TASKS -> "Extract tasks"
                                AiRuntime.QuickTask.DEADLINES -> "Deadlines"
                                AiRuntime.QuickTask.CATEGORISE -> "Organise"
                            },
                            enabled = ready && !busy,
                            onClick = { if (ready && !busy) AiRuntime.runQuickTask(task, database) }
                        )
                    }
                }
            }

            // Input dock
            if (input.trim().length > AiPrompts.MAX_QUESTION_CHARS) {
                Text("Shorten your question to ${AiPrompts.MAX_QUESTION_CHARS} characters.",
                    style = t.bodySmall, color = c.stateDanger, modifier = Modifier.padding(bottom = 6.dp))
            }
            val dockEdge by animateColorAsState(
                targetValue = if (inputFocused) c.aiBorder else c.glassBorder,
                animationSpec = motionSpec(BdMotion.base()),
                label = "dockEdge"
            )
            GlassSurface(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                shape = RoundedCornerShape(50),
                elevation = 8.dp,
                edgeColor = dockEdge
            ) {
                Row(Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            enabled = (ready || state is AiRuntime.ModelState.Failed) && !busy,
                            textStyle = t.bodyLarge.copy(color = c.textPrimary),
                            cursorBrush = SolidColor(c.aiDefault),
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).onFocusChanged { inputFocused = it.isFocused }
                        )
                        if (input.isEmpty()) {
                            Crossfade(
                                targetState = when {
                                    state is AiRuntime.ModelState.Failed -> "Set or list reminders"
                                    !ready -> "Waiting for the model\u2026"
                                    busy -> ""
                                    else -> "Ask anything\u2026"
                                },
                                animationSpec = motionSpec(BdMotion.base()),
                                label = "placeholder"
                            ) { hint -> Text(hint, style = t.bodyLarge, color = c.textTertiary) }
                        }
                    }
                    EmberButton(
                        text = if (busy) "Stop" else "Send",
                        leadingIcon = if (busy) null else BdIcons.Send,
                        onClick = { if (busy) AiRuntime.cancel() else send() },
                        enabled = if (busy) phase != AiRuntime.Phase.Scheduling && phase != AiRuntime.Phase.Stopping
                            else canSend
                    )
                }
            }
        }

        // (the thought-selection sheet is shown below as a frosted overlay window)
    }

    source?.let { item ->
        BdDialog(onDismiss = { source = null }) { close ->
            BdDialogTitle("Saved thought · #${item.id}")
            SelectionContainer {
                Text(item.text, Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    style = t.bodyLarge, color = c.textPrimary)
            }
            BdDialogActions { BdDialogButton(text = "Close", onClick = close) }
        }
    }

    if (showScope) {
        val thoughts by remember(database) { database.dumpDao().observeDumps() }.collectAsState(initial = emptyList())
        BdSheet(onDismiss = { showScope = false }) { close ->
            Text("Thoughts the assistant can read", style = t.titleLarge, color = c.textPrimary)
            Text(
                "Nothing selected means it may read your saved thoughts as each request needs. Select some to limit it to only those.",
                style = t.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
            )
            if (thoughts.isEmpty()) {
                Text("You haven\u2019t saved any thoughts yet.", style = t.bodyMedium, color = c.textSecondary, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 320.dp)) {
                    items(thoughts, key = { it.id }) { dump ->
                        val toggle = {
                            haptics.perform(BdHaptic.Select)
                            AiRuntime.setScope(if (dump.id in scopeIds) scopeIds - dump.id else scopeIds + dump.id)
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { toggle() },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = dump.id in scopeIds, onCheckedChange = { toggle() })
                            Text(dump.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = t.bodyMedium, color = c.textPrimary)
                        }
                    }
                }
            }
            BdDialogActions {
                BdDialogButton(text = "Use all", onClick = { AiRuntime.setScope(emptySet()) })
                BdDialogButton(text = "Done", style = BdDialogButtonStyle.Primary, onClick = close)
            }
        }
    }
}

/** Fade, slide and slight scale-in for a new item. Items marked animate = false appear instantly. */
@Composable
private fun EnterAnimated(animate: Boolean, fromEnd: Boolean, content: @Composable () -> Unit) {
    val reduce = LocalBdReduceMotion.current
    val progress = remember { Animatable(if (animate && !reduce) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate && !reduce) progress.animateTo(1f, BdMotion.enter())
    }
    Box(
        Modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 24.dp.toPx()
            translationX = (1f - p) * (if (fromEnd) 16.dp.toPx() else -16.dp.toPx())
            val s = 0.96f + 0.04f * p
            scaleX = s
            scaleY = s
        }
    ) { content() }
}

@Composable
private fun ModelStatus(state: AiRuntime.ModelState, busy: Boolean, onRetry: () -> Unit) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val kind = when (state) {
        is AiRuntime.ModelState.Ready -> 1
        is AiRuntime.ModelState.Failed -> 2
        else -> 0 // NotLoaded and Loading
    }
    // Specs are resolved here because AnimatedContent's transitionSpec is not a composable scope.
    val fadeInSpec = motionSpec(BdMotion.base<Float>())
    val fadeOutSpec = motionSpec(BdMotion.fast<Float>())
    GlassSurface(
        Modifier.fillMaxWidth().animateContentSize(motionSpec(BdMotion.settleSpring())),
        shape = RoundedCornerShape(16.dp),
        tint = if (kind == 2) GlassTint.Warm else GlassTint.Ai,
        elevation = 0.dp
    ) {
        AnimatedContent(
            targetState = kind,
            transitionSpec = { fadeIn(fadeInSpec) togetherWith fadeOut(fadeOutSpec) },
            label = "modelStatus"
        ) { k ->
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dot = if (k == 1) c.stateSuccess else if (k == 2) c.stateWarning else c.aiDefault
                    Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                    Text(
                        when (k) {
                            1 -> if (busy) "Working offline" else "BrainDump AI is ready."
                            2 -> if ((state as? AiRuntime.ModelState.Failed)?.modelMissing == true) "Model file not found" else "Model couldn\u2019t start"
                            else -> "Starting BrainDump AI..."
                        },
                        Modifier.padding(start = 10.dp),
                        style = t.labelLarge,
                        color = c.textPrimary
                    )
                }
                if (k == 0 && !LocalBdReduceMotion.current && !LocalBdOverlay.current.isActive) {
                    // Indeterminate: the model loader reports no percentage, so none is shown.
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = c.aiDefault,
                        trackColor = c.aiSubtle
                    )
                }
                if (k == 2 && state is AiRuntime.ModelState.Failed) {
                    Text(state.message, style = t.bodySmall, color = c.textSecondary)
                    if (state.modelMissing) {
                        Text(
                            "Copy the complete model file to the path above, then check again. Thoughts and reminders still work.",
                            style = t.bodySmall, color = c.textTertiary
                        )
                    }
                    BdTextButton(onClick = onRetry) { Text("Check again") }
                }
            }
        }
    }
}

@Composable
private fun EmptyAssistant(enabled: Boolean, onTask: (AiRuntime.QuickTask) -> Unit) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val reduce = LocalBdReduceMotion.current
    val frozen = LocalBdOverlay.current.isActive // no looping animation behind a blurred screen
    val pulse = if (reduce || frozen) null else rememberInfiniteTransition(label = "orb").animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2200, easing = BdMotion.Standard), RepeatMode.Reverse),
        label = "orbScale"
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier
                .size(88.dp)
                .graphicsLayer { scaleX = pulse?.value ?: 1f; scaleY = scaleX }
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFFC9D0FF), Color(0xFF6A5BF0), Color(0xFF2E1F8A)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(BdIcons.Sparkle, contentDescription = null, modifier = Modifier.size(36.dp), tint = Color.White)
        }
        Text("Ask BrainDump AI", style = t.displayMedium.copy(fontSize = 30.sp), color = c.textPrimary)
        Text(
            "Ask about your saved ideas, paste text to rewrite, or try “Remind me tomorrow at 7 PM to study.” Everything runs on this phone.",
            style = t.bodyMedium,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        AiRuntime.QuickTask.values().forEach { task ->
            GlassSurface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                tint = GlassTint.Ai,
                elevation = 0.dp,
                onClick = { onTask(task) },
                enabled = enabled,
                role = Role.Button
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(BdIcons.Sparkle, contentDescription = null, modifier = Modifier.size(18.dp), tint = c.aiDefault)
                    Text(task.label, Modifier.padding(start = 12.dp), style = t.bodyMedium, color = c.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: AiRuntime.ChatMessage,
    last: Boolean,
    onSource: (ThoughtItem) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    if (message.role == AiRuntime.Role.User) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            GlassSurface(
                Modifier.widthIn(max = 300.dp),
                shape = RoundedCornerShape(24.dp, 24.dp, 8.dp, 24.dp),
                tint = GlassTint.Warm,
                elevation = 0.dp
            ) {
                Text(message.text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = t.bodyLarge, color = c.textPrimary)
            }
        }
    } else {
        GlassSurface(
            Modifier.fillMaxWidth(0.95f),
            shape = RoundedCornerShape(8.dp, 24.dp, 24.dp, 24.dp),
            tint = if (message.isError) GlassTint.Warm else GlassTint.Ai,
            elevation = 0.dp
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BdIcons.Sparkle, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (message.isError) c.stateDanger else c.aiDefault)
                    Text(
                        if (message.isError) "Something went wrong" else "BrainDump AI \u00b7 on this phone",
                        Modifier.padding(start = 6.dp),
                        style = t.labelMedium,
                        color = if (message.isError) c.stateDanger else c.aiDefault
                    )
                }
                SelectionContainer {
                    Text(message.text, style = t.bodyLarge, color = c.textPrimary)
                }
                message.note?.let { Text(it, style = t.labelMedium, color = c.textTertiary) }
                message.sources.forEachIndexed { index, item ->
                    BdTextButton(onClick = { onSource(item) }) {
                        Text("${index + 1}. ${item.text}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (last && message.proposal != null) {
                    BdDialogActions {
                        BdDialogButton(text = "Cancel", onClick = onCancel)
                        BdDialogButton(text = "Confirm", style = BdDialogButtonStyle.Primary, onClick = onConfirm)
                    }
                }
                if (last && message.isError) {
                    BdTextButton(onClick = { AiRuntime.retryLast() }) { Text("Try again") }
                }
            }
        }
    }
}

/** Three softly pulsing dots. They only exist while the model is generating. */
@Composable
private fun ThinkingBubble(status: String) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val reduce = LocalBdReduceMotion.current
    val frozen = LocalBdOverlay.current.isActive
    val transition = if (reduce || frozen) null else rememberInfiniteTransition(label = "thinking")
    GlassSurface(
        Modifier.widthIn(min = 160.dp),
        shape = RoundedCornerShape(8.dp, 24.dp, 24.dp, 24.dp),
        tint = GlassTint.Ai,
        elevation = 0.dp
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val phase = transition?.animateFloat(
                    initialValue = 0.3f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600, easing = BdMotion.Standard),
                        repeatMode = RepeatMode.Reverse,
                        initialStartOffset = StartOffset(i * 160)
                    ),
                    label = "dot$i"
                )
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .size(8.dp)
                        .graphicsLayer {
                            val p = phase?.value ?: 0.8f
                            alpha = p
                            val s = 0.7f + 0.3f * p
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(c.aiDefault)
                )
            }
            Text(status, Modifier.padding(start = 6.dp), style = t.bodySmall, color = c.textSecondary)
        }
    }
}
