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
) {
    /** Only retain the exact excerpts actually supplied, in prompt order. */
    fun sources(): List<ThoughtItem> = usedIds.zip(text.lines()) { id, line ->
        ThoughtItem(id, line.substringAfter(". "))
    }
}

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
        "my", "me", "i", "do", "save", "remember", "recall", "search", "memories", "memory",
        "please", "on", "of", "to", "an", "or", "at", "is", "in", "it", "as", "be", "by", "we",
        "summarize", "summarise", "based", "create", "make", "suggest", "extract", "related"
    )

    private val word = Regex("""[\p{L}\p{M}\p{N}]+""")

    private fun key(raw: String): String? {
        val token = raw.lowercase(Locale.ROOT)
        return when {
            token.length < 2 || token in STOP_WORDS -> null
            token == "application" || token == "applications" -> "app"
            token.length > 3 && token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
            else -> token
        }
    }

    /** Stable sort keeps newer thoughts first for equal scores, including across pages. */
    fun select(question: String, thoughts: List<ThoughtItem>, limit: Int = 10): List<ThoughtItem> {
        val terms = word.findAll(question).mapNotNull { key(it.value) }.toSet()
        if (terms.isEmpty()) return emptyList()
        return thoughts.mapNotNull { item ->
            val hits = word.findAll(item.text).mapNotNull { key(it.value) }
                .filter { it in terms }.toSet()
            if (hits.isEmpty()) null else item to hits.size
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** Keep a match near the end of a long note inside the prompt. */
    fun excerpt(item: ThoughtItem, question: String): ThoughtItem {
        if (item.text.length <= PER_THOUGHT_MAX) return item
        val terms = word.findAll(question).mapNotNull { key(it.value) }.toSet()
        val offset = word.findAll(item.text).firstOrNull { key(it.value) in terms }?.range?.first ?: 0
        return if (offset < PER_THOUGHT_MAX / 2) item
        else item.copy(text = "…" + item.text.drop(offset - 120))
    }
}
