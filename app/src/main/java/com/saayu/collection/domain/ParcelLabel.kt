package com.saayu.collection.domain

/** What the reader found on a label photo. [beside] holds the text lines printed next to a barcode. */
data class LabelRead(val barcodes: List<String>, val text: String, val beside: List<String> = emptyList())

/**
 * The courier and docket worked out from a label. [docket] is filled only when a barcode backs it;
 * [barcodeValue] and [textValue] are what each source read (several are separated by spaces), to choose from.
 */
data class LabelFacts(val courier: String, val docket: String, val barcodeValue: String, val textValue: String)

/** Rules about courier labels and dockets. Nothing here guesses a number that was not read. */
object ParcelLabel {
    const val ANJANI = "Shree Anjani Courier"
    const val INDIA_POST = "India Post"
    val couriers = listOf(INDIA_POST, ANJANI)

    private val postArticle = Regex("[A-Z]{2}\\d{9}IN")
    private val anjaniDocket = Regex("\\d{10}")
    private val postInText = Regex("\\b[A-Z]{2}[ -]?\\d{3}[ -]?\\d{3}[ -]?\\d{3}[ -]?IN\\b")
    private val tenDigits = Regex("(?<![\\dA-Z+])\\d{10}(?![\\dA-Z])")
    private val phoneWords = Regex("\\b(PH|PHONE|MOB|MOBILE|MO|TEL|CONTACT|CELL)\\b|\\+91")
    private val senderStart = Regex("^\\W*FROM\\b")
    // The Anjani logo is stylised, so a partly read name counts when the courier line is there too.
    private val anjaniLogo = Regex("AN[J1I]A?N[I1L]|ANJNI")
    private val zeroAsO = Regex("(?<![A-Z0-9])(?=(?:O*\\d){3})[0-9O]{10}(?![A-Z0-9])")
    /** The sender's name and number follow "From" within this many lines. */
    private const val SENDER_LINES = 3

    /** Docket numbers are compared and stored without spaces, in capitals. */
    fun clean(docket: String): String = docket.uppercase().filter { it.isLetterOrDigit() }

    /** The numbers held in [LabelFacts.barcodeValue] or [LabelFacts.textValue]. */
    fun values(joined: String): List<String> = joined.split(' ').filter { it.isNotEmpty() }

    fun isDocketShape(value: String) = postArticle.matches(value) || anjaniDocket.matches(value)

    private fun postCheckDigit(value: String): Boolean {
        val weights = intArrayOf(8, 6, 4, 2, 3, 5, 9, 7)
        val sum = weights.indices.sumOf { weights[it] * (value[2 + it] - '0') }
        val check = when (val c = 11 - sum % 11) { 10 -> 0; 11 -> 5; else -> c }
        return check == value[10] - '0'
    }

    /** May [value] be filled in as this courier's docket without anyone choosing it? */
    private fun fits(value: String, courier: String): Boolean {
        val anjani = anjaniDocket.matches(value)
        val post = postArticle.matches(value) && postCheckDigit(value)
        return when (courier) {
            ANJANI -> anjani
            INDIA_POST -> post
            "" -> anjani || post
            else -> false
        }
    }

    private fun courierOn(upper: String): String = when {
        "ANJANI" in upper || "COURIER" in upper && anjaniLogo.containsMatchIn(upper) -> ANJANI
        "INDIA POST" in upper || "SPEED POST" in upper || "INDIAPOST" in upper -> INDIA_POST
        else -> ""
    }

    /** Numbers printed in [lines] that could be a docket: never a phone number or the sender's. */
    private fun printedIn(lines: List<String>, courier: String): List<String> {
        var sender = 0
        return buildList {
            lines.forEach { line ->
                if (senderStart.containsMatchIn(line)) sender = SENDER_LINES + 1
                if (courier != ANJANI) postInText.findAll(line).forEach { add(clean(it.value)) }
                if (courier != INDIA_POST && sender == 0 && !phoneWords.containsMatchIn(line)) tenDigits.findAll(line).forEach { add(it.value) }
                if (sender > 0) sender--
            }
        }.distinct()
    }

    /**
     * [knownPhones] are 10 digit mobile numbers of the owner, customers and suppliers, never taken for a docket.
     * [chosenCourier] is what the person picked, when they have.
     */
    fun facts(read: LabelRead, knownPhones: Set<String>, chosenCourier: String = ""): LabelFacts {
        val upper = read.text.uppercase()
        val courier = chosenCourier.ifBlank { courierOn(upper) }
        val all = read.barcodes.map(::clean).filter { it.isNotEmpty() && it !in knownPhones }.distinct()
        val barcodes = all.filter(::isDocketShape).ifEmpty { all }
        val inText = printedIn(upper.lines(), courier).filter { it !in knownPhones }
        // What is printed next to a barcode is the docket, whatever other numbers the label carries.
        val beside = printedIn(read.beside.map { it.uppercase() }, courier).filter { it in inText }

        // The whole number has to be there, in groups or not. A part of a longer number never counts.
        fun printed(value: String) = value.length >= 8 &&
            Regex("(?<![A-Z0-9])" + value.toList().joinToString("[ -]?") + "(?![A-Z0-9])").containsMatchIn(upper)

        val fitting = barcodes.filter { fits(it, courier) }.singleOrNull()?.takeIf { barcodes.count(::isDocketShape) <= 1 }
        val agreed = fitting != null && printed(fitting)
        var text = if (agreed) listOf(fitting!!) else beside.ifEmpty { inText }
        // A zero is often read as the letter O. The number with zeros is only ever offered, never filled in.
        if (text.isEmpty() && fitting == null) {
            text = printedIn(upper.lines().map { line -> zeroAsO.replace(line) { it.value.replace('O', '0') } }, courier).filter { it !in knownPhones }
        }
        // A barcode alone is filled in (to be checked); printed numbers that differ from it leave both to choose.
        val docket = if (fitting != null && (agreed || text.isEmpty())) fitting else ""
        val found = courier.ifBlank { if (postArticle.matches(docket.ifEmpty { text.singleOrNull().orEmpty() })) INDIA_POST else "" }
        return LabelFacts(found, docket, barcodes.joinToString(" "), text.joinToString(" "))
    }

    /** A warning (never a block) when the number does not look like the courier's. */
    fun formatNote(courier: String, docket: String): String? {
        if (docket.isEmpty()) return null
        if (courier == ANJANI && !anjaniDocket.matches(docket)) return "A Shree Anjani docket has 10 digits."
        if (courier == INDIA_POST) {
            if (!postArticle.matches(docket)) return "An India Post article number is 2 letters, 9 digits, then IN."
            if (!postCheckDigit(docket)) return "The check digit does not add up. Compare with the label."
        }
        return null
    }

    /**
     * The courier's own page. Anjani's reads the number from the address (not a documented promise, so the
     * number is also copied). India Post has no such link: its home page holds the tracking box.
     */
    fun trackingUrl(courier: String, docket: String): String? = when (courier.trim()) {
        ANJANI -> "https://shreeanjani.co.in/tracking/?awb=" + java.net.URLEncoder.encode(docket, "UTF-8")
        INDIA_POST -> "https://www.indiapost.gov.in/"
        else -> null
    }
}
