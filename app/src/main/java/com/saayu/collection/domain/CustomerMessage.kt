package com.saayu.collection.domain

/** The message Saayu sends to a customer about a saree, built from an editable template. */
object CustomerMessage {
    const val DEFAULT_TEMPLATE = "Hi! {name} ({code}) is available for {price}.\n\n{details}"
    /**
     * The message as it was before terms were split off. The upgrade to database 18 clears a saved copy of it once,
     * so that nobody gets terms they did not type; after that, saved words are never swapped.
     */
    const val OLD_DEFAULT_TEMPLATE = "Hi! {name} ({code}) is available for {price}.\n\n{terms}"

    fun normalize(stored: String?): String = if (stored.isNullOrBlank()) DEFAULT_TEMPLATE else stored

    private val termsToken = Regex("\\{terms\\}", RegexOption.IGNORE_CASE)

    /** Whether the words place the terms themselves, so they are not added a second time. */
    fun placesTerms(template: String): Boolean = termsToken.containsMatchIn(template)

    /** The message sent once the customer has decided: the message, then the terms and conditions. */
    fun withTerms(message: String, terms: String): String =
        if (terms.isBlank()) message else message.trimEnd() + "\n\n" + terms.trim()

    /** The saree's description lines without any that mention a price. */
    fun detailsOf(notes: String): String =
        notes.lines().map { it.trim() }.filter { it.isNotEmpty() && !priceLine.containsMatchIn(it) }.joinToString("\n")

    /** Placeholder names, in the order the template editor offers them. */
    val placeholders = listOf("name", "code", "price", "colors", "details", "terms")

    private val priceLine = Regex("""(?i)\u20B9|\b(price|mrp|rs\.?|inr)\b|/-""")

    /**
     * Caption for a WhatsApp Status post: name, code, the description notes and colors.
     * Never the price: any note line that looks like a price is left out.
     */
    fun statusCaption(name: String, code: String, colors: List<String>, notes: String = ""): String = buildString {
        append(name.trim())
        if (code.isNotBlank()) append("\nCode: ").append(code.trim())
        val details = notes.lines().map { it.trim() }.filter { it.isNotEmpty() && !priceLine.containsMatchIn(it) }
        if (details.isNotEmpty()) append("\n\n").append(details.joinToString("\n"))
        if (colors.isNotEmpty()) append("\n\nColors: ").append(colors.joinToString(", "))
    }

    fun render(
        template: String,
        name: String,
        code: String,
        price: Int,
        colors: List<String>,
        terms: String = "",
        details: String = "",
    ): String {
        val values = mapOf(
            "name" to name,
            "code" to code,
            "price" to Pricing.rupees(price),
            "colors" to colors.joinToString(", "),
            "terms" to terms.trim(),
            "details" to details,
        )
        // Terms show once, where first typed; with none saved, that line goes like any missing detail.
        var out = if (terms.isBlank()) template.lines().filterNot { placesTerms(it) }.joinToString("\n") else {
            val first = termsToken.find(template)
            if (first == null) template else {
                template.substring(0, first.range.last + 1) + template.substring(first.range.last + 1).replace(termsToken, "")
            }
        }
        for ((key, value) in values) {
            out = Regex("\\{$key\\}", RegexOption.IGNORE_CASE).replace(out, Regex.escapeReplacement(value))
        }
        // A saree without a code leaves "()" behind.
        out = out.replace(Regex("\\s*\\(\\s*\\)"), "")
        // Empty placeholders leave blank lines; keep at most one blank line in a row.
        out = out.lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n")
        return out.trim()
    }
}
