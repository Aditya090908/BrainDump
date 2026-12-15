package com.example.braindump.ai

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ChatTurn(val fromUser: Boolean, val text: String)

/** What a typed message is asking for. Decided locally with simple rules. */
enum class AssistantIntent { SUMMARISE, TASKS, DEADLINES, CATEGORISE, ABOUT_THOUGHTS, GENERAL }

object AssistantIntentClassifier {
    private val mentionsThoughts = Regex(
        """\b(my|saved|all)\s+(thoughts?|notes?|ideas?|brain\s*dump|entries)\b|\bwhat\s+did\s+i\b|\bdid\s+i\s+(write|save|note|mention|say|think)\b""",
        RegexOption.IGNORE_CASE
    )

    fun classify(text: String): AssistantIntent {
        val t = text.lowercase(Locale.ENGLISH).trim()
        val refersToThoughts = mentionsThoughts.containsMatchIn(t) ||
            Regex("""\b(thoughts?|notes?|everything|saved)\b""").containsMatchIn(t)
        return when {
            t.contains("summar") && (refersToThoughts || t.length <= 40) -> AssistantIntent.SUMMARISE
            Regex("""\b(tasks?|to-?do|action items?|extract)\b""").containsMatchIn(t) &&
                (refersToThoughts || t.length <= 40) -> AssistantIntent.TASKS
            Regex("""\b(deadlines?|due dates?|important dates?|upcoming dates?)\b""").containsMatchIn(t) -> AssistantIntent.DEADLINES
            Regex("""\b(categori[sz]e|organi[sz]e|group)\b""").containsMatchIn(t) && refersToThoughts -> AssistantIntent.CATEGORISE
            mentionsThoughts.containsMatchIn(t) -> AssistantIntent.ABOUT_THOUGHTS
            else -> AssistantIntent.GENERAL
        }
    }
}

/**
 * Prompt construction. Every prompt that uses saved thoughts embeds those thoughts verbatim, so
 * the model only "knows" what is actually in the prompt. Pure functions: unit-testable.
 */
object AiPrompts {
    // Bound the content before building instructions, preserving the answer cue.
    const val MAX_QUESTION_CHARS = 600
    internal fun question(text: String) = text.trim().take(MAX_QUESTION_CHARS)


    private const val ROLE =
        "You are BrainDump's private assistant. You run offline on the user's phone."

    fun summariseAll(ctx: ContextBundle): String = """
$ROLE
Below are the user's saved thoughts. Write a concise summary of them as at most 5 short bullet points. Use only these thoughts. Do not invent anything.

Thoughts:
${ctx.text}

Summary:""".trimStart()

    fun summariseOne(thought: String): String = """
$ROLE
Summarise this saved thought in one or two sentences. Use only the thought itself.

Thought:
${thought.trim().take(ThoughtContext.DEFAULT_MAX_CHARS)}

Summary:""".trimStart()

    fun extractTasks(ctx: ContextBundle): String = """
$ROLE
Below are the user's saved thoughts. List every actionable task, one per line, starting each line with "- [ ] ". Add a due date or time only if the thought states one. Use only these thoughts. If there are no tasks, reply exactly: No tasks found.

Thoughts:
${ctx.text}

Tasks:""".trimStart()

    fun deadlines(ctx: ContextBundle, now: Long, zone: TimeZone = TimeZone.getDefault()): String = """
$ROLE
Today is ${todayLabel(now, zone)}.
Below are the user's saved thoughts. List every deadline, appointment or important date they mention, one per line, formatted as "date - what". Use only these thoughts. If there are none, reply exactly: No deadlines found.

Thoughts:
${ctx.text}

Dates:""".trimStart()

    fun categorise(ctx: ContextBundle): String = """
$ROLE
Below are numbered saved thoughts. Group related thoughts into 2 to 6 categories. For each category write its name, then the numbers of the thoughts that belong to it. Use only these thoughts.

Thoughts:
${ctx.text}

Categories:""".trimStart()

    fun answerFromThoughts(question: String, ctx: ContextBundle): String = """
$ROLE
Answer the question using only the saved thoughts below. If the answer is not in them, say you could not find it in the saved thoughts. Keep the answer short.

Thoughts:
${ctx.text}

Question: ${question(question)}
Answer:""".trimStart()

    /** General chat. The model is told it cannot see saved thoughts here. */
    fun general(question: String, history: List<ChatTurn>, maxHistoryChars: Int = 1200): String {
        val recent = ArrayDeque<String>()
        var used = 0
        for (turn in history.asReversed()) {
            val line = (if (turn.fromUser) "User: " else "Assistant: ") + turn.text.trim().take(300)
            if (used + line.length > maxHistoryChars) break
            recent.addFirst(line)
            used += line.length
        }
        val conversation = if (recent.isEmpty()) "" else "Conversation so far:\n${recent.joinToString("\n")}\n\n"
        return """
$ROLE
You cannot see the user's saved thoughts in this conversation. If asked about them, say so and suggest using Summarise or asking about "my thoughts". Answer helpfully and briefly.

${conversation}User: ${question(question)}
Assistant:""".trimStart()
    }

    fun todayLabel(now: Long, zone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).apply { timeZone = zone }.format(Date(now))
}
