package com.example.braindump.ai

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A saved thought as the assistant sees it. [createdAt] is null for old, untimestamped thoughts. */
data class ThoughtItem(val id: Int, val text: String, val createdAt: Long? = null)

/**
 * The exact thoughts that were put into a prompt. [usedCount] / [totalCount] let the UI say
 * truthfully how much of the library the answer could see.
 */
data class ContextBundle(
    val text: String,
    val usedCount: Int,
    val totalCount: Int,
    val truncated: Boolean,
    val usedIds: List<Int>
)

/** Pure helpers that turn saved thoughts into prompt context. */
object ThoughtContext {

    /**
     * Character budget for thoughts in one prompt. The Gemma 3 1B model has a small context
     * window; this keeps the prompt well inside it. Raise only after testing on the device.
     */
    const val DEFAULT_MAX_CHARS = 2400
    const val PER_THOUGHT_MAX = 450

    /** Numbers thoughts in the order given (newest first), stopping when the budget is full. */
    fun build(
        thoughts: List<ThoughtItem>,
        maxChars: Int = DEFAULT_MAX_CHARS,
        perThoughtMax: Int = PER_THOUGHT_MAX,
        zone: TimeZone = TimeZone.getDefault()
    ): ContextBundle {
        val fmt = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).apply { timeZone = zone }
        val usable = thoughts.filter { it.text.isNotBlank() }
        val sb = StringBuilder()
        val ids = mutableListOf<Int>()
        var clipped = false
        for (t in usable) {
            val clean = t.text.trim().replace(Regex("""\s+"""), " ")
            val body = if (clean.length > perThoughtMax) {
                clipped = true
                clean.take(perThoughtMax).trimEnd() + "…"
            } else clean
            val date = t.createdAt?.let { fmt.format(Date(it)) }
            val line = "${ids.size + 1}. " + (if (date != null) "($date) " else "") + body + "\n"
            if (sb.length + line.length > maxChars) break
            sb.append(line)
            ids += t.id
        }
        return ContextBundle(
            text = sb.toString().trimEnd(),
            usedCount = ids.size,
            totalCount = usable.size,
            truncated = clipped || ids.size < usable.size,
            usedIds = ids
        )
    }

    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "what", "when", "where", "which", "who", "how",
        "did", "does", "was", "were", "are", "have", "has", "had", "you", "your", "about", "from",
        "any", "all", "can", "could", "would", "should", "tell", "show", "list", "give", "find",
        "saved", "thought", "thoughts", "note", "notes", "mention", "mentioned", "write", "wrote",
        "say", "said", "ideas", "idea", "into", "than", "then", "them", "they", "there", "their",
        "my", "me", "i"
    )

    private fun tokens(text: String): Set<String> =
        text.lowercase(Locale.ENGLISH)
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .map { if (it.length > 3 && it.endsWith("s")) it.dropLast(1) else it }
            .toSet()

    /**
     * Keyword retrieval: thoughts sharing words with [question], best match first (ties keep the
     * incoming newest-first order). Returns an empty list when nothing matches, so callers can say
     * so instead of letting the model guess.
     */
    fun select(question: String, thoughts: List<ThoughtItem>, limit: Int = 10): List<ThoughtItem> {
        val q = tokens(question)
        if (q.isEmpty()) return emptyList()
        return thoughts
            .map { t ->
                val words = tokens(t.text)
                val score = q.count { qt ->
                    qt in words || (qt.length >= 5 && words.any { it.startsWith(qt) || qt.startsWith(it) && it.length >= 5 })
                }
                t to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }
}
