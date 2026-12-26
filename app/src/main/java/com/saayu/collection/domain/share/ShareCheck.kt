package com.saayu.collection.domain.share

/** A line that must not be shared ([block]) or should be looked at first, and why. */
data class Finding(val line: String, val why: String, val block: Boolean)

data class WholesalerContact(val name: String, val number: String)

/** What the checks know about the shop's own data. */
data class Sensitive(
    val wholesalers: List<WholesalerContact> = emptyList(),
    val wholesalePrices: Set<Int> = emptySet(),
    val margins: Set<Int> = emptySet(),
    val sellingPrices: Set<Int> = emptySet(),
    /** Saayu's and the customer's own numbers, which are fine to send. */
    val ownNumbers: List<String> = emptyList(),
)

/**
 * The last guard before a message leaves. The real protection is that a customer message has no cost field and a
 * wholesaler message has no selling price field; this catches what was typed or saved in free text. An amount on
 * its own never counts, because it can match by chance.
 */
object ShareCheck {
    private val GENERIC = setOf("textiles", "textile", "traders", "sarees", "saree", "sari", "silk", "silks", "fashion", "collection", "creation", "creations", "and", "co")
    private const val AMOUNT = """\s*(is\b|[:=\-])?\s*(\u20B9|rs\.?|inr)?\s*\d"""
    private val COST = Regex("""(?i)\b(wholesale(\s+(price|rate|cost))?|supplier(\s+(price|rate|cost))|cost price|purchase price|buying price|margin)\b$AMOUNT""")
    private val SELLING = Regex("""(?i)\b(selling price|customer'?s? price|customer paid|margin)\b$AMOUNT""")
    private val SUPPLIER_WORD = Regex("""(?i)\b(wholesale|supplier)\b""")
    private val PHONE = Regex("""\+?\d[\d \-]{8,}\d""")

    private fun tail(number: String) = number.filter { it.isDigit() }.takeLast(10)
    private fun phones(line: String) = PHONE.findAll(line).map { tail(it.value) }.filter { it.length == 10 }.toList()
    private fun amounts(line: String) = Regex("""\d+""").findAll(line.replace(Regex("""(?<=\d),(?=\d)"""), "")).mapNotNull { it.value.toIntOrNull() }.toList()
    private fun word(text: String) = Regex("(?i)(?<![\\p{L}\\p{N}])" + text.trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) } + "(?![\\p{L}\\p{N}])")

    fun check(texts: List<String>, audience: Audience, s: Sensitive): List<Finding> {
        val ours = s.ownNumbers.map(::tail).filter { it.length == 10 }.toSet()
        val supplierPhones = s.wholesalers.map { tail(it.number) }.filter { it.length == 10 && it !in ours }.toSet()
        val fullNames = s.wholesalers.map { it.name.trim() }.filter { it.split(Regex("\\s+")).size >= 2 }.map(::word)
        val nameParts = s.wholesalers.flatMap { w -> w.name.trim().split(Regex("\\s+")) }
            .filter { it.length >= 3 && it.lowercase() !in GENERIC }.distinct().map(::word)
        val costs = s.wholesalePrices + s.margins
        return texts.flatMap { it.split('\n') }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().mapNotNull { line ->
            fun block(why: String) = Finding(line, why, true)
            fun warn(why: String) = Finding(line, why, false)
            if (audience == Audience.WHOLESALER) {
                when {
                    SELLING.containsMatchIn(line) -> block("Selling price or margin. The supplier must not see it.")
                    Regex("(?i)\\bprofit\\b").containsMatchIn(line) -> warn("Mentions profit.")
                    Regex("(?i)\\bprice\\b").containsMatchIn(line) && amounts(line).any { it in s.sellingPrices && it !in s.wholesalePrices } ->
                        warn("This price matches a selling price.")
                    else -> null
                }
            } else {
                val numbers = phones(line)
                when {
                    fullNames.any { it.containsMatchIn(line) } -> block("Supplier\u2019s name.")
                    numbers.any { it in supplierPhones } -> block("Supplier\u2019s number.")
                    COST.containsMatchIn(line) -> block("Supplier cost or margin.")
                    SUPPLIER_WORD.containsMatchIn(line) || nameParts.any { it.containsMatchIn(line) } -> warn("May refer to your supplier.")
                    numbers.any { it !in ours } -> warn("A phone number that is not yours or the customer\u2019s.")
                    Regex("(?i)\\b(rate|cost|paid)\\b").containsMatchIn(line) && amounts(line).any { it in costs } -> warn("May be your cost.")
                    audience == Audience.STATUS && line.contains('\u20B9') -> warn("Status posts normally carry no price.")
                    else -> null
                }
            }
        }
    }
}
