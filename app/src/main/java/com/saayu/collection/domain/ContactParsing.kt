package com.saayu.collection.domain

/** What is taken from a phone contact to fill a customer. */
data class ContactInfo(
    val name: String,
    /** Distinct mobile numbers, cleaned to digits, best choice first. */
    val phones: List<String>,
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    /** Cleaned number to a short description such as "Mobile" or "Work (main)". */
    val labels: Map<String, String> = emptyMap(),
)

object ContactParsing {
    /** Digits only, without India's +91 or a leading 0, so the same person always has the same number. */
    fun normalizeMobile(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            else -> digits
        }
    }

    /** Cleans and de-duplicates numbers; mobile numbers (type 2) come before other types. */
    fun orderPhones(numbersWithType: List<Pair<String, Int>>): List<String> =
        numbersWithType
            .sortedBy { if (it.second == MOBILE_TYPE) 0 else 1 }
            .map { normalizeMobile(it.first) }
            .filter { it.isNotEmpty() }
            .distinct()

    fun typeName(type: Int, custom: String): String = when (type) {
        1 -> "Home"; 2 -> "Mobile"; 3 -> "Work"; 4 -> "Work fax"; 5 -> "Home fax"; 6 -> "Pager"
        12 -> "Main"; 17 -> "Work mobile"; 0 -> custom.ifBlank { "Other" }
        else -> "Other"
    }

    /** ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE */
    const val MOBILE_TYPE = 2
}
