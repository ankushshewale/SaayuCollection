package com.saayu.collection.domain

/** What we could read from a wholesaler's WhatsApp message. Null means "not found". */
data class ParsedSaree(
    val code: String? = null,
    val name: String? = null,
    val price: Int? = null,
    val freeShipping: Boolean? = null,
    val inStock: Boolean? = null,
    val notes: String = "",
)

/**
 * Reads a pasted wholesaler message such as:
 *
 *   Product code : VK4498
 *   Soft pure Georgette handwork sarees
 *   ...
 *   New price 799 /-fix free shipping
 *   Ready stocks
 *
 * Anything that cannot be found is left null so the person can type it.
 */
object WhatsAppParser {
    private val codeRegex = Regex("""product\s*code\s*[:\-]?\s*([A-Za-z0-9][A-Za-z0-9\-_/]*)""", RegexOption.IGNORE_CASE)
    private val priceRegex = Regex("""price\s*[:\-]?\s*(?:rs\.?|inr|\u20B9)?\s*(\d{2,6})""", RegexOption.IGNORE_CASE)
    private val freeShippingRegex = Regex("""free\s*shipping""", RegexOption.IGNORE_CASE)
    private val inStockRegex = Regex("""ready\s*stock""", RegexOption.IGNORE_CASE)
    private val outOfStockRegex = Regex("""out\s*of\s*stock|sold\s*out|no\s*stock""", RegexOption.IGNORE_CASE)
    private const val MAX_NAME_LENGTH = 60
    private const val ALLOWED_SYMBOLS = ":-./()&,'\u20B9"

    fun parse(text: String): ParsedSaree {
        val lines = text.lines()
            .map { cleanLine(it) }
            .filter { line -> line.any { it.isLetterOrDigit() } }

        val code = lines.firstNotNullOfOrNull { codeRegex.find(it)?.groupValues?.get(1) }
        val price = lines.firstNotNullOfOrNull { priceRegex.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        val freeShipping = if (lines.any { freeShippingRegex.containsMatchIn(it) }) true else null
        val inStock = when {
            lines.any { outOfStockRegex.containsMatchIn(it) } -> false
            lines.any { inStockRegex.containsMatchIn(it) } -> true
            else -> null
        }

        val descriptionLines = lines.filterNot {
            codeRegex.containsMatchIn(it) ||
                priceRegex.containsMatchIn(it) ||
                freeShippingRegex.containsMatchIn(it) ||
                inStockRegex.containsMatchIn(it) ||
                outOfStockRegex.containsMatchIn(it)
        }
        val name = descriptionLines.firstOrNull()?.let { shorten(it) }
        val notes = descriptionLines.drop(1).joinToString("\n")

        return ParsedSaree(code, name, price, freeShipping, inStock, notes)
    }

    /** Removes WhatsApp bold stars and extra spaces, and drops emoji and symbols. */
    private fun cleanLine(raw: String): String {
        val sb = StringBuilder()
        var index = 0
        while (index < raw.length) {
            val cp = raw.codePointAt(index)
            index += Character.charCount(cp)
            val keep = Character.isLetterOrDigit(cp) || Character.isWhitespace(cp) ||
                (cp < 0x10000 && cp.toChar() in ALLOWED_SYMBOLS)
            if (keep) sb.appendCodePoint(cp)
        }
        return sb.toString().replace(Regex("""\s+"""), " ").trim()
    }

    private fun shorten(line: String): String {
        if (line.length <= MAX_NAME_LENGTH) return line
        val cut = line.take(MAX_NAME_LENGTH)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > 20) cut.take(lastSpace) else cut).trim()
    }
}
