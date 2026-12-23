package com.saayu.collection.domain

/** What the reader found on a label photo. */
data class LabelRead(val barcodes: List<String>, val text: String)

/** The courier and docket worked out from a label. [docket] is empty when unreadable or when the two sources disagree. */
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

    /** Docket numbers are compared and stored without spaces, in capitals. */
    fun clean(docket: String): String = docket.uppercase().filter { it.isLetterOrDigit() }

    fun isDocketShape(value: String) = postArticle.matches(value) || anjaniDocket.matches(value)

    /** [knownPhones] are 10 digit mobile numbers of customers and suppliers, never taken for a docket. */
    fun facts(read: LabelRead, knownPhones: Set<String>): LabelFacts {
        val upper = read.text.uppercase()
        val barcodes = read.barcodes.map(::clean).filter { it.isNotEmpty() && it !in knownPhones }.distinct()
        val barcode = barcodes.filter(::isDocketShape).singleOrNull()
            ?: barcodes.takeIf { list -> list.none(::isDocketShape) }?.singleOrNull()

        val inText = buildList {
            upper.lines().forEach { line ->
                postInText.findAll(line).forEach { add(clean(it.value)) }
                if (!phoneWords.containsMatchIn(line)) tenDigits.findAll(line).forEach { add(it.value) }
            }
        }.filter { it !in knownPhones }.distinct()
        // The barcode's number also counts as printed when the whole of it is there, in groups or not. A part of a
        // longer number never does: a misread barcode must not look confirmed by the text.
        val printed = barcode != null && barcode.length >= 8 &&
            Regex("(?<![A-Z0-9])" + barcode.toList().joinToString("[ -]?") + "(?![A-Z0-9])").containsMatchIn(upper)
        val text = when {
            barcode != null && (barcode in inText || printed) -> barcode
            // Several numbers that could be a docket: none is taken on its own.
            else -> inText.singleOrNull().orEmpty()
        }
        val severalBarcodes = barcodes.count(::isDocketShape) > 1
        val disagree = barcode != null && text.isNotEmpty() && text != barcode
        val read1 = when {
            severalBarcodes || disagree -> ""
            barcode != null -> barcode
            else -> text
        }
        val courier = when {
            "ANJANI" in upper -> ANJANI
            "INDIA POST" in upper || "SPEED POST" in upper || "INDIAPOST" in upper -> INDIA_POST
            postArticle.matches(read1) -> INDIA_POST
            else -> ""
        }
        // A barcode alone that cannot be this courier's number is left for the person to check.
        val unfit = text.isEmpty() && (courier == ANJANI && !anjaniDocket.matches(read1) || courier == INDIA_POST && !postArticle.matches(read1))
        val docket = if (unfit) "" else read1
        return LabelFacts(courier, docket, barcode.orEmpty(), text)
    }

    /** A warning (never a block) when the number does not look like the courier's. */
    fun formatNote(courier: String, docket: String): String? {
        if (docket.isEmpty()) return null
        if (courier == ANJANI && !anjaniDocket.matches(docket)) return "A Shree Anjani docket has 10 digits."
        if (courier == INDIA_POST) {
            if (!postArticle.matches(docket)) return "An India Post article number is 2 letters, 9 digits, then IN."
            val weights = intArrayOf(8, 6, 4, 2, 3, 5, 9, 7)
            val sum = weights.indices.sumOf { weights[it] * (docket[2 + it] - '0') }
            val check = when (val c = 11 - sum % 11) { 10 -> 0; 11 -> 5; else -> c }
            if (check != docket[10] - '0') return "The check digit does not add up. Compare with the label."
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
