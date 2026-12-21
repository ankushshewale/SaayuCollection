package com.saayu.collection.domain

/** Customer details read from a message the customer filled in (Name, Mobile, Address, Taluka, District, State, Pin code). */
data class PastedCustomer(
    val name: String = "", val mobile: String = "", val address: String = "", val taluka: String = "",
    val district: String = "", val state: String = "", val pincode: String = "",
) {
    /** True when at least one detail was found. */
    val found: Boolean get() = listOf(name, mobile, address, taluka, district, state, pincode).any { it.isNotBlank() }
}

object CustomerPaste {
    private enum class Key { NAME, MOBILE, ADDRESS, TALUKA, DISTRICT, STATE, PINCODE }

    /** Matches the start of a line such as "Name:", "Mobile. No :", "Pin code -". The value follows, or is on the next lines. */
    private val keyLine = Regex("""^\s*([A-Za-z][A-Za-z .]*?)\s*[:\-\u2013=]\s*(.*)$""")

    private fun keyOf(label: String): Key? {
        val l = label.lowercase().replace(Regex("[^a-z]"), "")
        return when {
            l == "name" || l == "fullname" || l == "customername" -> Key.NAME
            l.startsWith("mobile") || l.startsWith("phone") || l.startsWith("contact") || l == "mob" || l == "whatsapp" || l == "whatsappno" -> Key.MOBILE
            l.startsWith("address") || l == "add" -> Key.ADDRESS
            l == "taluka" || l == "tal" || l == "tehsil" || l == "taluk" -> Key.TALUKA
            l == "district" || l == "dist" -> Key.DISTRICT
            l == "state" -> Key.STATE
            l == "pincode" || l == "pin" || l == "zip" || l == "postalcode" -> Key.PINCODE
            else -> null
        }
    }

    fun parse(text: String): PastedCustomer {
        val values = mutableMapOf<Key, StringBuilder>()
        var current: Key? = null
        for (raw in text.replace("\r", "").lines()) {
            val m = keyLine.matchEntire(raw)
            val key = m?.let { keyOf(it.groupValues[1]) }
            if (key != null) {
                current = key
                values.getOrPut(key) { StringBuilder() }.apply { if (isNotEmpty()) append(", "); append(m.groupValues[2].trim()) }
            } else if (current != null && raw.isNotBlank()) {
                // The address often runs over several lines.
                values.getValue(current).apply { if (isNotEmpty()) append(", "); append(raw.trim()) }
            }
        }
        fun v(k: Key) = values[k]?.toString().orEmpty().trim().trim(',').trim()
        val digits = v(Key.MOBILE).filter { it.isDigit() }
        val mobile = when {
            digits.length >= 10 -> digits.takeLast(10)
            else -> digits
        }
        return PastedCustomer(
            name = v(Key.NAME), mobile = mobile, address = v(Key.ADDRESS), taluka = v(Key.TALUKA),
            district = v(Key.DISTRICT), state = v(Key.STATE), pincode = v(Key.PINCODE).filter { it.isDigit() }.take(6),
        )
    }
}
