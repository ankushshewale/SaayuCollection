package com.saayu.collection.domain

/** What a ready order looks like to the matcher. */
data class MatchOrder(val id: Long, val name: String, val mobile: String, val pincode: String)

data class Candidate(val orderId: Long, val why: String, val score: Int, val phone: Boolean)

/** Finds the ready-to-ship orders a label could belong to, from its printed text. */
object ParcelMatch {
    private val words = Regex("[\\p{L}]{2,}")

    fun candidates(labelText: String, orders: List<MatchOrder>): List<Candidate> {
        if (labelText.isBlank()) return emptyList()
        val lines = labelText.lowercase().lines()
        val labelWords = words.findAll(labelText.lowercase()).map { it.value }.toSet()
        val numbers = lines.flatMap { line ->
            val tight = line.replace(Regex("(?<=\\d)[ -](?=\\d)"), "")
            Regex("\\d+").findAll(tight).map { it.value }.toList()
        }
        val phones = numbers.filter { it.length >= 10 }.map { it.takeLast(10) }.toSet()
        val pins = numbers.filter { it.length == 6 }.toSet()

        val found = orders.mapNotNull { o ->
            val mobile = o.mobile.filter(Char::isDigit).takeLast(10)
            val hasPhone = mobile.length == 10 && mobile in phones
            val hasPin = o.pincode.trim().let { it.length == 6 && it in pins }
            val name = words.findAll(o.name.lowercase()).map { it.value }.toList()
            val hasName = name.isNotEmpty() && name.all { it in labelWords }
            val matched = listOfNotNull("Name".takeIf { hasName }, "phone".takeIf { hasPhone }, "PIN".takeIf { hasPin })
            if (matched.isEmpty() || (!hasPhone && matched.size < 2)) return@mapNotNull null
            val list = if (matched.size == 1) matched[0] else matched.dropLast(1).joinToString(", ") + " and " + matched.last()
            val why = list.replaceFirstChar { it.uppercase() } + if (matched.size == 1) " matches" else " match"
            Candidate(o.id, why, matched.size, hasPhone)
        }
        // A match on the phone alone is only worth showing when nothing matches better.
        val best = found.filter { it.score > 1 }.ifEmpty { found }
        return best.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.orderId })
    }

    /** The order to start chosen: only when it is the one possibility and the phone plus name or PIN match. */
    fun preselect(list: List<Candidate>): Long? = list.singleOrNull()?.takeIf { it.phone && it.score > 1 }?.orderId

    /** Two orders can share a parcel only when these are identical. */
    fun deliveryKey(customerId: Long, name: String, mobile: String, address: String, pincode: String, wholesalerId: Long): String =
        listOf(customerId.toString(), name, mobile, address, pincode, wholesalerId.toString()).joinToString("\u001F") { it.trim().lowercase() }
}
