package com.example.braindump

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.theme.BRAINDUMPTheme
import com.example.braindump.ui.theme.BrainDumpTheme
import com.example.braindump.ui.theme.ThemePrefs
import com.example.braindump.ui.components.BdAtmosphere
import com.example.braindump.ui.components.BdAtmosphereVariant
import com.example.braindump.ui.components.BdIcons
import com.example.braindump.ui.components.BdNavBar
import com.example.braindump.ui.components.BdNavItem
import com.example.braindump.ui.dump.DumpScreen
import com.example.braindump.ui.dump.CaptureViewModel
import androidx.activity.viewModels
import com.example.braindump.ui.library.LibraryScreen
import com.example.braindump.ui.settings.SettingsScreen
import com.example.braindump.ui.assistant.AssistantScreen
import com.example.braindump.ui.reminders.RemindersScreen
import com.example.braindump.ui.common.AppSignals
import com.example.braindump.ai.AiRuntime
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.example.braindump.ui.components.BdDialog
import com.example.braindump.ui.components.BdDialogActions
import com.example.braindump.ui.components.BdDialogBody
import com.example.braindump.ui.components.BdDialogButton
import com.example.braindump.ui.components.BdDialogButtonStyle
import com.example.braindump.ui.components.BdDialogTitle
import com.example.braindump.ui.motion.LocalBdOverlay
import com.example.braindump.ui.motion.bdOverlayBackdrop
import com.example.braindump.ui.motion.rememberBdOverlayController
import androidx.compose.runtime.CompositionLocalProvider
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.BdHaptic
import androidx.compose.foundation.isSystemInDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


class MainActivity : ComponentActivity() {
    private val capture by viewModels<CaptureViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        // The notification permission is no longer requested on every launch. It is requested
        // when the user saves a reminder or runs the test reminder (see ReminderPermissions.kt).
        ReminderScheduler.ensureChannel(this)
        AiRuntime.attach(applicationContext)

        setContent {

            BrainDumpApp(
                capture = capture,
                database =
                    DatabaseProvider.getDatabase(
                        this@MainActivity
                    )
            )
        }
    }

    override fun onResume() {
        super.onResume()
        AppSignals.foreground.value = true
        // Lets screens re-check permissions and re-arm alarms after the user returns from Settings.
        AppSignals.resumed.value = AppSignals.resumed.value + 1
    }

    override fun onPause() {
        AppSignals.foreground.value = false
        super.onPause()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // The ~557 MiB model is freed when the system is short of memory and reloaded on demand.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            AiRuntime.release()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) AiRuntime.release()
    }
}


// ============================================================
// MAIN APP
// ============================================================

/** Screens. Dump, Library and Settings are tabs; Assistant and Reminders open full screen. */
enum class AppRoute(val isTab: Boolean, val order: Int) {
    Dump(true, 0),
    Library(true, 1),
    Settings(true, 2),
    Assistant(false, 3),
    Reminders(false, 4);

    /** Opening a pushed screen, or moving to a tab further right, travels forward. */
    fun isForwardTo(target: AppRoute): Boolean =
        if (isTab != target.isTab) !target.isTab else target.order > order
}

@Composable
internal fun BrainDumpApp(
    capture: CaptureViewModel,
    database: BrainDumpDatabase
) {

    val context =
        androidx.compose.ui.platform.LocalContext.current

    val preferences =
        remember {
            context.getSharedPreferences(
                "brain_dump_settings",
                Context.MODE_PRIVATE
            )
        }

    // Theme: System (default) / Light / Dark. Existing saved "dark_mode" choices are migrated.
    var themeMode by remember {
        mutableStateOf(ThemePrefs.load(preferences))
    }

    var route by rememberSaveable {
        mutableStateOf(AppRoute.Dump)
    }

    // Where Back goes from Assistant / Reminders: the tab they were opened from.
    var origin by rememberSaveable {
        mutableStateOf(AppRoute.Dump)
    }

    var lastNavAt by remember {
        mutableStateOf(0L)
    }

    var pendingTask by rememberSaveable {
        mutableStateOf<AiRuntime.QuickTask?>(null)
    }

    val screenState = rememberSaveableStateHolder()
    val darkMode =
        themeMode.resolveDark(isSystemInDarkTheme())

    val resumeTick by AppSignals.resumed.collectAsState()

    // Re-arm any upcoming reminder that has no alarm (after boot, update or a granted permission).
    LaunchedEffect(resumeTick) {
        try {
            ReminderRepository.ensureScheduled(context, database)
        } catch (e: Exception) {
            android.util.Log.e("BrainDumpApp", "Could not re-arm reminders", e)
        }
    }

    // One entry point for navigation: ignores the current route and rapid repeat taps while a
    // transition is still running, so a double tap can never stack or flicker screens.
    fun go(target: AppRoute) {
        if (target == route) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastNavAt < 260L) return
        lastNavAt = now
        if (!target.isTab && route.isTab) origin = route
        route = target
    }

    BackHandler(
        enabled = !route.isTab
    ) {
        go(origin)
    }

    BRAINDUMPTheme(
        darkTheme = darkMode
    ) {

        val reduceMotion = LocalBdReduceMotion.current
        val overlay = rememberBdOverlayController()

        CompositionLocalProvider(LocalBdOverlay provides overlay) {
            Box(Modifier.fillMaxSize().bdOverlayBackdrop(overlay, reduceMotion)) {
                BdAtmosphere(
                    modifier = Modifier.fillMaxSize(),
                    variant = when (route) {
                        AppRoute.Assistant -> BdAtmosphereVariant.Assistant
                        else -> BdAtmosphereVariant.Dump
                    }
                ) {

                    Scaffold(
                        modifier =
                            Modifier.fillMaxSize(),
                        containerColor =
                            Color.Transparent,
                        contentColor =
                            BrainDumpTheme.colors.textPrimary,
                        bottomBar = {
                            AnimatedVisibility(
                                visible = route.isTab,
                                enter =
                                    if (reduceMotion) EnterTransition.None
                                    else slideInVertically(tween(BdMotion.SLOW, easing = BdMotion.Emphasized)) { it } +
                                        expandVertically(tween(BdMotion.SLOW, easing = BdMotion.Emphasized)) +
                                        fadeIn(tween(BdMotion.BASE)),
                                exit =
                                    if (reduceMotion) ExitTransition.None
                                    else slideOutVertically(tween(BdMotion.BASE, easing = BdMotion.Exit)) { it } +
                                        shrinkVertically(tween(BdMotion.BASE, easing = BdMotion.Exit)) +
                                        fadeOut(tween(BdMotion.FAST))
                            ) {
                                BdNavBar(
                                    items = listOf(
                                        BdNavItem("Dump", BdIcons.Pen),
                                        BdNavItem("Library", BdIcons.Library),
                                        BdNavItem("Settings", BdIcons.Settings)
                                    ),
                                    selectedIndex = when (route) {
                                        AppRoute.Library -> 1
                                        AppRoute.Settings -> 2
                                        else -> 0
                                    },
                                    onSelect = {
                                        go(
                                            when (it) {
                                                1 -> AppRoute.Library
                                                2 -> AppRoute.Settings
                                                else -> AppRoute.Dump
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    ) { innerPadding ->

                        AnimatedContent(
                            targetState = route,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    // Opening a pushed screen or moving to a tab on the right travels forward.
                                    val forward = initialState.isForwardTo(targetState)
                                    val dir = if (forward) 1 else -1
                                    (
                                        fadeIn(tween(BdMotion.SLOW, delayMillis = 60, easing = BdMotion.Standard)) +
                                            slideInHorizontally(tween(BdMotion.SLOW, easing = BdMotion.Emphasized)) { (it * 0.10f * dir).toInt() } +
                                            scaleIn(tween(BdMotion.SLOW, easing = BdMotion.Standard), initialScale = 0.98f)
                                        ) togetherWith (
                                        fadeOut(tween(BdMotion.BASE, easing = BdMotion.Exit)) +
                                            slideOutHorizontally(tween(BdMotion.SLOW, easing = BdMotion.Emphasized)) { (-it * 0.06f * dir).toInt() }
                                        )
                                }
                            },
                            label = "routeTransition"
                        ) { target ->

                            screenState.SaveableStateProvider(target) {
                                val content = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
                                when (target) {
                                    AppRoute.Dump -> DumpScreen(
                                        capture = capture,
                                        modifier = content,
                                        database = database,
                                        onOpenSettings = { go(AppRoute.Settings) },
                                        onOpenAssistant = { task ->
                                            pendingTask = task
                                            go(AppRoute.Assistant)
                                        },
                                        onOpenReminders = { go(AppRoute.Reminders) }
                                    )
                                    AppRoute.Library -> LibraryScreen(
                                        database, onCapture = { go(AppRoute.Dump) }, modifier = content
                                    )
                                    AppRoute.Settings -> SettingsScreen(
                                        modifier = content,
                                        themeMode = themeMode,
                                        onThemeChanged = {
                                            themeMode = it
                                            ThemePrefs.save(preferences, it)
                                        },
                                        onOpenReminders = { go(AppRoute.Reminders) },
                                        onOpenAssistant = {
                                            pendingTask = null
                                            go(AppRoute.Assistant)
                                        }
                                    )
                                    AppRoute.Assistant -> AssistantScreen(
                                        database = database,
                                        initialTask = pendingTask,
                                        onTaskConsumed = { pendingTask = null },
                                        onBack = { go(origin) },
                                        modifier = content
                                    )
                                    AppRoute.Reminders -> RemindersScreen(
                                        database, onBack = { go(origin) }, modifier = content
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================
// EDIT DIALOG
// ============================================================

@Composable
fun EditThoughtDialog(
    dump: Dump,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {

    var editedText by rememberSaveable(dump.id) {
        mutableStateOf(dump.text)
    }

    BdDialog(onDismiss = onDismiss) { close ->

        BdDialogTitle("Edit thought")

        OutlinedTextField(
            value = editedText,
            onValueChange = { editedText = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 8,
            shape = RoundedCornerShape(16.dp),
            label = { Text("Your thought") }
        )

        BdDialogActions {
            BdDialogButton(text = "Cancel", onClick = close)
            BdDialogButton(
                text = "Save",
                style = BdDialogButtonStyle.Primary,
                enabled = editedText.isNotBlank(),
                onClick = {
                    onSave(editedText)
                    close()
                }
            )
        }
    }
}


// ============================================================
// DELETE CONFIRMATION
// ============================================================

@Composable
fun DeleteConfirmationDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {

    BdDialog(onDismiss = onDismiss) { close ->

        BdDialogTitle("Delete thought?")

        BdDialogBody("This thought and its linked reminders will be permanently removed.")

        BdDialogActions {
            BdDialogButton(text = "Cancel", onClick = close)
            BdDialogButton(
                text = "Delete",
                style = BdDialogButtonStyle.Destructive,
                haptic = com.example.braindump.ui.motion.BdHaptic.Confirm,
                onClick = {
                    onConfirm()
                    close()
                }
            )
        }
    }
}


// ============================================================
// FAVORITE STORAGE
// ============================================================

fun loadFavoriteIds(
    preferences:
    android.content.SharedPreferences
): Set<Int> {

    return preferences
        .getStringSet(
            "favorite_dump_ids",
            emptySet()
        )
        ?.mapNotNull {

            it.toIntOrNull()

        }
        ?.toSet()
        ?: emptySet()
}


fun saveFavoriteIds(
    preferences:
    android.content.SharedPreferences,

    favoriteIds:
    Set<Int>
) {

    preferences.edit()
        .putStringSet(

            "favorite_dump_ids",

            favoriteIds
                .map {
                    it.toString()
                }
                .toSet()
        )
        .apply()
}


// ============================================================
// TIMESTAMP STORAGE
// ============================================================

fun saveTimestamp(
    preferences:
    android.content.SharedPreferences,

    id: Long,

    timestamp: Long
) {

    preferences.edit()
        .putLong(
            "timestamp_$id",
            timestamp
        )
        .apply()
}


fun getTimestamp(
    preferences:
    android.content.SharedPreferences,

    id: Int
): Long? {

    val value =
        preferences.getLong(
            "timestamp_$id",
            0L
        )

    return if (
        value == 0L
    ) {
        null
    } else {
        value
    }
}


fun removeTimestamp(
    preferences:
    android.content.SharedPreferences,

    id: Int
) {

    preferences.edit()
        .remove(
            "timestamp_$id"
        )
        .apply()
}


// ============================================================
// DATE FORMAT
// ============================================================

fun formatTimestamp(
    timestamp: Long?
): String {

    if (timestamp == null) {
        return "Saved earlier"
    }


    val date =
        Date(timestamp)


    val today =
        SimpleDateFormat(
            "yyyyMMdd",
            Locale.getDefault()
        ).format(
            Date()
        )


    val dateValue =
        SimpleDateFormat(
            "yyyyMMdd",
            Locale.getDefault()
        ).format(
            date
        )


    return when {

        today == dateValue -> {

            "Today • " +
                    SimpleDateFormat(
                        "hh:mm a",
                        Locale.getDefault()
                    ).format(date)
        }


        else -> {

            SimpleDateFormat(
                "dd MMM yyyy • hh:mm a",
                Locale.getDefault()
            ).format(date)
        }
    }
}
