package com.saayu.collection.domain.share

/**
 * The hand edits of one message. Typed words are never replaced without being asked: when the ticks change
 * afterwards the edit stays and is only marked as made against older selections.
 */
data class Draft(
    /** What was typed, or null while the message follows the ticks. */
    val edit: String? = null,
    /** The built message the edit was made against. */
    val base: String? = null,
    /** The last text copied or shared. */
    val sent: String? = null,
    /** The edit set aside by "Use new message", for Undo. */
    val undo: String? = null,
) {
    fun text(generated: String) = edit ?: generated
    fun stale(generated: String) = edit != null && base != generated
    val unsent: Boolean get() = edit != null && edit != sent

    fun type(value: String, generated: String) = if (value == generated) copy(edit = null, base = null, undo = null) else copy(edit = value, base = base?.takeIf { edit != null } ?: generated, undo = null)
    fun keep(generated: String) = copy(base = generated)
    fun useNew() = copy(edit = null, base = null, undo = edit)
    fun undoUseNew(generated: String) = if (undo == null) this else copy(edit = undo, base = generated, undo = null)
    fun markSent(text: String) = copy(sent = text)

    /** Takes one quoted line out, which counts as a hand edit. */
    fun removeLine(line: String, generated: String): Draft {
        val kept = text(generated).split('\n').filterNot { it.trim() == line.trim() }.joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n").trim()
        return type(kept, generated)
    }
}

/** Remembered ticks as one short string, so a tick turned off stays off and a new one takes its default. */
object TickMemory {
    fun encode(values: Map<String, Boolean>): String = values.entries.joinToString(",") { "${it.key}=${if (it.value) 1 else 0}" }

    fun decode(saved: String?): Map<String, Boolean> = saved.orEmpty().split(',').mapNotNull {
        val at = it.indexOf('=')
        if (at <= 0) null else it.substring(0, at) to (it.substring(at + 1) == "1")
    }.toMap()

    /** The ticks that are on. A disabled tick is off, and remembered keys that no longer exist are ignored. */
    fun on(ticks: List<Tick>, saved: Map<String, Boolean>): Set<String> =
        ticks.filter { it.disabled == null && (saved[it.key] ?: it.default) }.map { it.key }.toSet()
}
