package com.saayu.collection.domain

/** The message Saayu sends to a customer about a saree, built from an editable template. */
object CustomerMessage {
    const val DEFAULT_TEMPLATE = "Hi! {name} ({code}) is available for {price}.\n\n{terms}"

    /** Placeholder names, in the order the template editor offers them. */
    val placeholders = listOf("name", "code", "price", "colors", "terms")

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
        terms: String,
    ): String {
        val values = mapOf(
            "name" to name,
            "code" to code,
            "price" to Pricing.rupees(price),
            "colors" to colors.joinToString(", "),
            "terms" to terms.trim(),
        )
        var out = template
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
