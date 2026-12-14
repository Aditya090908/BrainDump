package com.example.braindump.ui.library

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.braindump.*
import com.example.braindump.ui.components.*
import com.example.braindump.ui.motion.*
import com.example.braindump.ui.reminders.rememberReminderTime
import com.example.braindump.ui.theme.BrainDumpTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class LibraryFilter(val label: String) {
    All("All"), Favorites("Favorites"), Reminders("Reminders")
}

// Only ASCII pairs can use a simple folded key. Unicode (including Turkish I and
// Kelvin sign) keeps Kotlin's exact ignoreCase behavior. Keys belong to one Room emission.
internal class LibrarySearchIndex(private val rows: List<Dump>) {
    private val keys: List<String?> = buildList(rows.size) {
        var remaining = 1_000_000
        for (row in rows) {
            val text = row.text
            if (text.length <= remaining && text.isAscii()) {
                add(text.lowercase())
                remaining -= text.length
            } else add(null)
        }
    }

    fun matches(source: List<Dump>, position: Int, folded: String): Boolean? {
        if (rows !== source) return null
        return keys[position]?.contains(folded)
    }
}

private fun String.isAscii() = all { it.code < 128 }

internal fun List<Dump>.matching(
    query: String, filter: LibraryFilter, favorites: Set<Int>, upcoming: Set<Int>,
    index: LibrarySearchIndex? = null
): List<Dump> {
    val term = query.trim()
    if (term.isEmpty() && filter == LibraryFilter.All) return this
    val folded = if (index != null && term.isAscii()) term.lowercase() else null
    return filterIndexed { position, dump ->
        val included = when (filter) {
            LibraryFilter.All -> true
            LibraryFilter.Favorites -> dump.id in favorites
            LibraryFilter.Reminders -> dump.id in upcoming
        }
        included && (term.isEmpty() ||
            (folded?.let { index?.matches(this, position, it) }
                ?: dump.text.contains(term, ignoreCase = true)))
    }
}

@Composable
fun LibraryScreen(database: BrainDumpDatabase, onCapture: () -> Unit, modifier: Modifier = Modifier) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("brain_dump_settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val dumps by remember(database) { database.dumpDao().observeDumps() }.collectAsState(initial = null)
    val rows by remember(database) { database.reminderDao().observeReminders() }.collectAsState(emptyList())
    val now = rememberReminderTime(rows)
    val upcoming = remember(rows, now) {
        rows.filter { !it.completed && it.reminderTime > now && it.thoughtId > 0 }
            .mapTo(mutableSetOf()) { it.thoughtId }
    }
    var favorites by remember { mutableStateOf(loadFavoriteIds(prefs)) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.All) }
    var editing by remember { mutableStateOf<Dump?>(null) }
    var deleting by remember { mutableStateOf<Dump?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // Precompute once off the UI thread for large libraries. Until the keys arrive,
    // queries still use the original matcher. Cancelled work never publishes old keys.
    var searchIndex by remember(dumps) { mutableStateOf<LibrarySearchIndex?>(null) }
    LaunchedEffect(dumps) {
        val rows = dumps ?: return@LaunchedEffect
        if (rows.size >= 1_000) {
            searchIndex = withContext(Dispatchers.Default) { LibrarySearchIndex(rows) }
        }
    }
    val index = if (query.isBlank()) null else searchIndex
    val results = remember(dumps, query, filter, favorites, upcoming, index) {
        dumps.orEmpty().matching(query, filter, favorites, upcoming, index)
    }

    fun updateFavorites(ids: Set<Int>) {
        favorites = ids
        saveFavoriteIds(prefs, ids)
    }

    fun write(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn’t update the library. Please try again."
            }
        }
    }

    LazyColumn(
        modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item("title") {
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Library", style = t.headline, color = c.textPrimary, modifier = Modifier.weight(1f))
                dumps?.let { Text("${it.size} saved", style = t.labelLarge, color = c.textSecondary) }
            }
        }
        item("search") { ThoughtSearch(query) { query = it } }
        item("filters") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryFilter.entries.forEach { option ->
                    GlassChip(option.label, filter == option, onClick = {
                        filter = option
                        focus.clearFocus()
                    })
                }
            }
        }
        error?.let { item("error") { Text(it, style = t.bodyMedium, color = c.stateDanger) } }
        if (dumps != null && results.isEmpty()) {
            item("empty") {
                val searching = query.isNotBlank()
                val empty = dumps.orEmpty().isEmpty()
                val title = when {
                    empty -> "A space for your thoughts"
                    searching -> "No matching thoughts"
                    filter == LibraryFilter.Favorites -> "No favorites yet"
                    else -> "No upcoming reminders"
                }
                val body = when {
                    empty -> "Save your first thought on Dump. It will appear here."
                    searching -> "Try another word or clear the filters."
                    filter == LibraryFilter.Favorites -> "Tap the star on a thought to keep it close."
                    else -> "Thoughts with upcoming reminders will appear here."
                }
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(when {
                            searching -> BdIcons.Search
                            filter == LibraryFilter.Favorites -> BdIcons.Star
                            filter == LibraryFilter.Reminders -> BdIcons.Bell
                            else -> BdIcons.Pen
                        }, null, tint = c.accentDefault, modifier = Modifier.size(24.dp))
                        Text(title, style = t.titleLarge, color = c.textPrimary)
                        Text(body, style = t.bodyMedium, color = c.textSecondary)
                        if (empty) EmberButton("Write a thought", onCapture)
                        else BdTextButton(onClick = { query = ""; filter = LibraryFilter.All; focus.clearFocus() }) {
                            Text("Show all thoughts")
                        }
                    }
                }
            }
        } else if (results.isNotEmpty()) {
            item("count") {
                val label = when {
                    query.isNotBlank() -> if (results.size == 1) "1 result" else "${results.size} results"
                    filter == LibraryFilter.Reminders -> "Upcoming"
                    filter == LibraryFilter.Favorites -> "Starred"
                    else -> "Newest first"
                }
                SectionLabel(label)
            }
        }
        items(results, key = { it.id }) { dump ->
            val favorite = dump.id in favorites
            val reduce = LocalBdReduceMotion.current
            SwipeToDelete(
                modifier = if (reduce) Modifier else Modifier.animateItem(),
                onTrigger = { deleting = dump }
            ) {
                LibraryCard(
                    dump, favorite, dump.id in upcoming, getTimestamp(prefs, dump.id),
                    onFavorite = { updateFavorites(if (favorite) favorites - dump.id else favorites + dump.id) },
                    onEdit = { editing = dump },
                    onDelete = { deleting = dump }
                )
            }
        }
    }
    editing?.let { dump ->
        EditThoughtDialog(dump, onDismiss = { editing = null }) { text ->
            write { database.dumpDao().updateDump(dump.copy(text = text.trim())) }
        }
    }
    deleting?.let { dump ->
        DeleteConfirmationDialog(onDismiss = { deleting = null }) {
            write {
                ReminderRepository.deleteThought(context, database, dump)
                updateFavorites(favorites - dump.id)
                removeTimestamp(prefs, dump.id)
            }
        }
    }
}

@Composable
private fun ThoughtSearch(value: String, onChange: (String) -> Unit) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val edge by animateColorAsState(if (focused) c.accentBorder else c.glassBorder,
        motionSpec(BdMotion.fast()), label = "searchEdge")
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        level = GlassLevel.Secondary, edgeColor = edge, elevation = 0.dp) {
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Search thoughts" },
            textStyle = t.bodyLarge.copy(color = c.textPrimary),
            cursorBrush = SolidColor(c.accentDefault),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { input ->
                Row(Modifier.heightIn(min = 54.dp).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(BdIcons.Search, null, Modifier.size(20.dp), if (focused) c.accentDefault else c.textSecondary)
                    Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        if (value.isEmpty()) Text("Search thoughts", color = c.textTertiary, style = t.bodyLarge)
                        input()
                    }
                    if (value.isNotEmpty()) BdIconButton(onClick = { onChange("") }) {
                        Icon(BdIcons.Close, "Clear search", Modifier.size(20.dp), c.textSecondary)
                    }
                }
            }
        )
    }
}

@Composable
private fun LibraryCard(
    dump: Dump, favorite: Boolean, upcoming: Boolean, timestamp: Long?,
    onFavorite: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    GlassSurface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp), elevation = if (dump.text.length < 1200) 8.dp else 0.dp,
        edgeColor = if (favorite) c.accentBorder else c.glassBorder
    ) {
        Column(Modifier.animateContentSize(motionSpec(BdMotion.settleSpring()))
            .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(remember(timestamp) { formatTimestamp(timestamp) }, style = t.labelMedium,
                    color = c.textSecondary, modifier = Modifier.weight(1f))
                if (upcoming) Icon(BdIcons.Bell, "Upcoming reminder", Modifier.size(17.dp), c.accentDefault)
                FavoriteStarButton(favorite, onFavorite)
            }
            Text(dump.text, style = t.thought, color = c.textPrimary,
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                BdIconButton(onClick = onEdit) { Icon(BdIcons.Pen, "Edit thought", Modifier.size(20.dp), c.textSecondary) }
                BdIconButton(onClick = onDelete) { Icon(BdIcons.Trash, "Delete thought", Modifier.size(20.dp), c.textSecondary) }
            }
        }
    }
}
