package com.saayu.collection.domain

import com.saayu.collection.data.Saree
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * How the Catalogue filters sarees. Type and color groups are worked out from the saree's name and color names
 * each time; nothing is saved. The laptop page gets [types] and [colorKeys] per saree and applies the same rules.
 */
object CatalogueFilter {
    const val OTHER_TYPE = "Other"
    const val NO_COLOR = "No color saved"

    private val typeWords = listOf(
        "Paithani" to "paithani",
        "Banarasi" to "banarasi|banarsi",
        "Kanjivaram" to "kanjivaram|kanjeevaram|kanjivarm|kanchipuram|kanchivaram",
        "Chanderi" to "chanderi",
        "Maheshwari" to "maheshwari",
        "Kota" to "kota",
        "Organza" to "organza",
        "Georgette" to "georgette",
        "Chiffon" to "chiffon",
        "Crepe" to "crepe",
        "Satin" to "satin",
        "Linen" to "linen",
        "Tussar" to "tussar|tassar|tusser",
        "Silk" to "silk",
        "Cotton" to "cotton",
    ).map { (name, words) -> name to Regex("\\b($words)\\b", RegexOption.IGNORE_CASE) }

    /** Every type, in the order the filter shows them. */
    val allTypes: List<String> = typeWords.map { it.first } + OTHER_TYPE

    /** The simple color words shown first; other saved names are under "More colors". */
    val basicColors: List<String> = listOf(
        "Pink", "Red", "Maroon", "Orange", "Yellow", "Green", "Blue", "Purple", "Brown", "Black", "White", "Grey", "Gold", "Beige",
    )

    fun types(name: String): List<String> =
        typeWords.filter { it.second.containsMatchIn(name) }.map { it.first }.ifEmpty { listOf(OTHER_TYPE) }

    /**
     * What a saree with these color names can be picked by: each basic word inside a name, and each name itself
     * without its number ("Red 2" is "Red"). Only [NO_COLOR] when nothing is saved.
     */
    fun colorKeys(names: List<String>): List<String> {
        val clean = names.map { it.replace(Regex("\\s+\\d+$"), "").trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return listOf(NO_COLOR)
        val basic = basicColors.filter { word ->
            val re = Regex("\\b$word\\b", RegexOption.IGNORE_CASE)
            clean.any { re.containsMatchIn(it) }
        }
        val exact = clean.map { name ->
            SareeColors.all.firstOrNull { it.name.equals(name, ignoreCase = true) }?.name
                ?: name.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        }
        return (basic + exact).distinct()
    }

    enum class Added(val label: String) { ANY("Any time"), TODAY("Today"), WEEK("Last 7 days"), MONTH("Last 30 days"), CUSTOM("Custom") }

    enum class Part { WHOLESALER, TYPE, COLOR, PRICE, ADDED }

    data class Filters(
        val query: String = "",
        /** 0 is all wholesalers. It starts as Home's choice ([CatalogueHandoff]); changing it here leaves Home's alone. */
        val wholesalerId: Long = 0,
        val types: Set<String> = emptySet(),
        val colors: Set<String> = emptySet(),
        val minPrice: String = "",
        val maxPrice: String = "",
        val added: Added = Added.ANY,
        val from: LocalDate? = null,
        val to: LocalDate? = null,
    ) {
        val priceWrong: Boolean get() {
            val min = minPrice.toLongOrNull()
            val max = maxPrice.toLongOrNull()
            return min != null && max != null && min > max
        }
        val datesWrong: Boolean get() = added == Added.CUSTOM && from != null && to != null && from > to

        /** True when this filter is narrowing the list. */
        fun isOn(part: Part): Boolean = when (part) {
            Part.WHOLESALER -> wholesalerId != 0L
            Part.TYPE -> types.isNotEmpty()
            Part.COLOR -> colors.isNotEmpty()
            Part.PRICE -> !priceWrong && (minPrice.isNotEmpty() || maxPrice.isNotEmpty())
            Part.ADDED -> added != Added.ANY && !datesWrong && (added != Added.CUSTOM || from != null || to != null)
        }

        fun cleared(part: Part): Filters = when (part) {
            Part.WHOLESALER -> copy(wholesalerId = 0)
            Part.TYPE -> copy(types = emptySet())
            Part.COLOR -> copy(colors = emptySet())
            Part.PRICE -> copy(minPrice = "", maxPrice = "")
            Part.ADDED -> copy(added = Added.ANY, from = null, to = null)
        }
    }

    /** A saree with what the filters look at. */
    data class Item(val saree: Saree, val colorNames: List<String>) {
        val types: List<String> = types(saree.name)
        val colorKeys: List<String> = colorKeys(colorNames)
    }

    /** All filters must pass; within types or colors any one is enough. [skip] leaves one out, for its own counts. */
    fun matches(item: Item, f: Filters, today: LocalDate, zone: ZoneId, skip: Part? = null): Boolean {
        val s = item.saree
        val text = f.query.trim()
        if (text.isNotEmpty() && !(s.name.contains(text, true) || s.code.contains(text, true) || item.colorNames.any { it.contains(text, true) })) return false
        fun on(part: Part) = part != skip && f.isOn(part)
        if (on(Part.WHOLESALER) && s.wholesalerId != f.wholesalerId) return false
        if (on(Part.TYPE) && item.types.none { it in f.types }) return false
        if (on(Part.COLOR) && item.colorKeys.none { it in f.colors }) return false
        if (on(Part.PRICE)) {
            f.minPrice.toLongOrNull()?.let { if (s.sellingPrice < it) return false }
            f.maxPrice.toLongOrNull()?.let { if (s.sellingPrice > it) return false }
        }
        if (on(Part.ADDED)) {
            if (s.createdAt <= 0) return false
            val day = Instant.ofEpochMilli(s.createdAt).atZone(zone).toLocalDate()
            val first = when (f.added) {
                Added.TODAY -> today
                Added.WEEK -> today.minusDays(6)
                Added.MONTH -> today.minusDays(29)
                else -> f.from
            }
            val last = if (f.added == Added.CUSTOM) f.to else today
            if (first != null && day < first) return false
            if (last != null && day > last) return false
        }
        return true
    }
}
