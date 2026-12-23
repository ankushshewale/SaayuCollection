package com.saayu.collection.domain

/** The fields a pasted message can fill. [ADD_TO_ADDRESS] puts a value at the end of the address. */
enum class PasteField(val label: String) {
    NAME("Name"), MOBILE("Mobile"), ADDRESS("Address"), CITY("City / Village"), TALUKA("Taluka"),
    DISTRICT("District"), STATE("State"), PINCODE("Pincode"), ADD_TO_ADDRESS("Address")
}

/** Something found in the message that is offered, not filled: one tap puts [value] in [field]. */
data class PasteChip(val field: PasteField, val value: String, val label: String)

/** Customer details read from a pasted message, and what still needs a person to decide. */
data class PastedCustomer(
    val name: String = "", val mobile: String = "", val address: String = "", val taluka: String = "",
    val district: String = "", val state: String = "", val pincode: String = "", val city: String = "",
    val suggestions: List<PasteChip> = emptyList(),
    val notes: List<String> = emptyList(),
    /** The message as pasted, shown while the form is checked. It is never saved. */
    val source: String = "",
) {
    /** True when at least one detail was found. */
    val found: Boolean
        get() = listOf(name, mobile, address, taluka, district, state, pincode, city).any { it.isNotBlank() } || suggestions.isNotEmpty()

    fun get(field: PasteField): String = when (field) {
        PasteField.NAME -> name
        PasteField.MOBILE -> mobile
        PasteField.ADDRESS, PasteField.ADD_TO_ADDRESS -> address
        PasteField.CITY -> city
        PasteField.TALUKA -> taluka
        PasteField.DISTRICT -> district
        PasteField.STATE -> state
        PasteField.PINCODE -> pincode
    }

    fun with(field: PasteField, value: String): PastedCustomer = when (field) {
        PasteField.NAME -> copy(name = value)
        PasteField.MOBILE -> copy(mobile = value)
        PasteField.ADDRESS -> copy(address = value)
        PasteField.ADD_TO_ADDRESS -> copy(address = if (address.isBlank()) value else "$address, $value")
        PasteField.CITY -> copy(city = value)
        PasteField.TALUKA -> copy(taluka = value)
        PasteField.DISTRICT -> copy(district = value)
        PasteField.STATE -> copy(state = value)
        PasteField.PINCODE -> copy(pincode = value)
    }
}

/** The form after a paste: only empty fields are filled; everything else waits in [chips]. */
data class PasteReview(val values: PastedCustomer, val chips: List<PasteChip>, val notes: List<String>, val source: String = "")

/**
 * Reads the message a customer sent, with or without labels, in English or Marathi. It works on the phone only and
 * never looks anything up: a detail is filled when the text says it, offered when it probably does, and otherwise
 * stays in the address as written.
 */
object CustomerPaste {
    fun review(current: PastedCustomer, read: PastedCustomer): PasteReview {
        var values = current
        val chips = mutableListOf<PasteChip>()
        for (f in PasteField.entries) {
            if (f == PasteField.ADD_TO_ADDRESS) continue
            val new = read.get(f)
            if (new.isBlank()) continue
            val old = current.get(f)
            if (old.isBlank()) values = values.with(f, new)
            else if (!same(f, old, new)) chips += PasteChip(f, new, "Use pasted ${f.label.lowercase()}: $new")
        }
        read.suggestions.forEach { c ->
            if (c.field == PasteField.ADD_TO_ADDRESS || !values.get(c.field).equals(c.value, ignoreCase = true)) chips += c
        }
        return PasteReview(values, chips.distinct(), read.notes, read.source)
    }

    /** "+91 90000 00000" typed in the form is the same number as "9000000000" in the message. */
    private fun same(field: PasteField, a: String, b: String) =
        if (field == PasteField.MOBILE) ContactParsing.normalizeMobile(a) == ContactParsing.normalizeMobile(b)
        else a.trim().equals(b.trim(), ignoreCase = true)

    /** Applies a tapped chip. A value it replaces is offered back, so no choice is lost. */
    fun use(current: PastedCustomer, chip: PasteChip): Pair<PastedCustomer, PasteChip?> {
        val old = current.get(chip.field)
        val back = if (chip.field != PasteField.ADD_TO_ADDRESS && old.isNotBlank() && !old.equals(chip.value, ignoreCase = true)) {
            PasteChip(chip.field, old, "Put back ${chip.field.label.lowercase()}: $old")
        } else null
        return current.with(chip.field, chip.value) to back
    }

    private enum class Key { NAME, MOBILE, ADDRESS, CITY, STATE, PINCODE }

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private const val END = """(?![\p{L}\p{M}])"""
    private val labels: List<Pair<Key, Regex>> = listOf(
        Key.NAME to """full\s*name|customer\s*name|name|नाव|नांव|नाम""",
        Key.MOBILE to """mobile|mob|phone|ph|contact|whats\s*app|मोबाईल|मोबाइल|मो|फोन|संपर्क""",
        Key.ADDRESS to """address|addr|add|पत्ता|पता""",
        Key.CITY to """city|village|town|गाव|शहर""",
        Key.STATE to """state|राज्य""",
        Key.PINCODE to """pin\s*code|pin|postal\s*code|zip|पिन\s*कोड|पिन""",
    ).map { (key, words) -> key to rx("""^($words)$END(?:\s*\.?\s*(?:number|no|नंबर|नं)$END)?\s*([:=.\-\u2013]*)\s*(.*)$""") }

    /** A label later on the same line starts a new part: "Name: A Mobile: 9...". */
    private val inline = rx("""(?<=\s)(?:(?=(?:mobile|mob|phone|pin\s?code|pin|address|state|village|city)$END[. ]*(?:no[. ]*)?[:=])|(?<!customer\s)(?<!full\s)(?=name$END\s*[:=]))""")

    private val locality = rx(
        """(?<![\p{L}\p{M}])(taluka|taluk|tehsil|tahsil|tal|district|distt|dist|तालुका|ता(?=\s*[.:\-])|जिल्हा|जिला|जि(?=\s*[.:\-]))$END\s*([.:=\-\u2013]*)\s*""",
    )

    private val phone = Regex(
        """(?<![\d+])(?:(?:\+\s?91|91(?=[\s\-]?[6-9])|0)[\s\-]?)?([6-9](?:\d{9}|\d{4}[\s\-]\d{5}|\d{2}[\s\-]\d{3}[\s\-]\d{4}|\d{3}[\s\-]\d{3}[\s\-]\d{3}))(?!\d)""",
    )
    private val pin = Regex("""(?<!\d)([1-9]\d{2} ?\d{3})(?!\d)""")
    private val greeting = rx("""^(hi+|hello|hey|namaste|namaskar|नमस्कार|thanks|thank you|ok|okay)[\s!.]*$""")
    private val phoneWords = setOf("alt", "alternate", "no", "number", "or", "and", "whatsapp", "ph", "mob", "mobile", "contact", "phone", "मो")
    private val addressWords = rx(
        """(?<![\p{L}\p{M}])(road|rd|lane|gali|galli|street|nagar|colony|society|apartments?|flat|house|plot|sector|ward|near|opp|behind|chowk|peth|wadi|village|gaon|post|at|floor|building|bungalow|residency|heights|park|tank|school|temple|mandir|court|market|station|stand|taluka|tal|district|dist|गाव|रोड|नगर|मु|पो|वाडी|चौक|जवळ|सोसायटी)$END""",
    )

    private val districts = listOf(
        "Ahmednagar", "Ahmed Nagar", "Ahilyanagar", "Akola", "Amravati", "Aurangabad", "Chhatrapati Sambhajinagar", "Chhatrapati Sambhaji Nagar",
        "Beed", "Bhandara", "Buldhana", "Chandrapur", "Dhule", "Gadchiroli", "Gondia", "Hingoli", "Jalgaon", "Jalna", "Kolhapur", "Latur",
        "Mumbai Suburban", "Mumbai City", "Nagpur", "Nanded", "Nandurbar", "Nashik", "Nasik", "Osmanabad", "Dharashiv", "Palghar", "Parbhani",
        "Pune", "Raigad", "Ratnagiri", "Sangli", "Satara", "Sindhudurg", "Solapur", "Thane", "Wardha", "Washim", "Yavatmal",
        "पुणे", "नाशिक", "सातारा", "सांगली", "कोल्हापूर", "सोलापूर", "ठाणे", "नागपूर", "अहमदनगर",
    )

    /** Spellings of each state, the usual name first. */
    private val states = listOf(
        listOf("Maharashtra", "Maharastra", "Maharshtra", "MH", "M.H", "महाराष्ट्र"), listOf("Andhra Pradesh"), listOf("Arunachal Pradesh"),
        listOf("Assam"), listOf("Bihar"), listOf("Chhattisgarh", "Chattisgarh"), listOf("Goa"), listOf("Gujarat", "Gujrat"), listOf("Haryana"),
        listOf("Himachal Pradesh"), listOf("Jharkhand"), listOf("Karnataka"), listOf("Kerala"), listOf("Madhya Pradesh", "MP"), listOf("Manipur"),
        listOf("Meghalaya"), listOf("Mizoram"), listOf("Nagaland"), listOf("Odisha", "Orissa"), listOf("Punjab"), listOf("Rajasthan"),
        listOf("Sikkim"), listOf("Tamil Nadu", "Tamilnadu"), listOf("Telangana"), listOf("Tripura"), listOf("Uttar Pradesh", "UP"),
        listOf("Uttarakhand"), listOf("West Bengal"), listOf("Delhi", "New Delhi"), listOf("Jammu and Kashmir"), listOf("Ladakh"),
        listOf("Chandigarh"), listOf("Puducherry", "Pondicherry"),
    )

    private fun stateNamed(text: String): Boolean = states.any { s -> s.any { it.equals(text.trim().trimEnd('.'), ignoreCase = true) } }

    private fun tidy(text: String) = text.trim().trim(' ', '-', '\u2013', ':', '=', '/', '\t').trimStart('.').trim()

    /** Devanagari digits as ordinary ones. Every other character, and every position, stays as it is. */
    private fun plainDigits(text: String) = String(CharArray(text.length) { i -> text[i].let { if (it in '\u0966'..'\u096F') '0' + (it - '\u0966') else it } })

    private data class Part(val text: String, val order: Int)

    fun parse(text: String): PastedCustomer {
        val named = LinkedHashMap<PasteField, String>()
        val rest = mutableListOf<Part>()
        val phones = mutableListOf<Pair<String, Boolean>>()
        val chips = mutableListOf<PasteChip>()
        val notes = mutableListOf<String>()
        var pending: Any? = null
        var order = 0
        var evidence = false

        fun put(field: PasteField, value: String) {
            val v = tidy(value)
            if (v.isEmpty()) return
            val old = named[field]
            if (old == null) named[field] = v
            else if (!old.equals(v, ignoreCase = true)) chips += PasteChip(field, v, "Also found ${field.label.lowercase()}: $v")
        }

        fun localityField(word: String) =
            if (word.lowercase().startsWith("d") || word.startsWith("ज")) PasteField.DISTRICT else PasteField.TALUKA

        /** Takes taluka and district out of [part] when the text clearly names them; returns what is left. */
        fun readLocality(part: String): String {
            val found = locality.findAll(part).toList()
            if (found.isEmpty()) return part
            evidence = true
            val values = found.mapIndexed { i, m ->
                part.substring(m.range.last + 1, found.getOrNull(i + 1)?.range?.first ?: part.length)
            }
            // "Taluka: Name" on its own: the whole rest is the name, however many words.
            val only = found.singleOrNull()
            if (only != null && only.range.first == 0 && only.groupValues[2].isNotEmpty() && tidy(values[0]).isNotEmpty() && !addressWords.containsMatchIn(values[0])) {
                put(localityField(only.groupValues[1]), values[0])
                return ""
            }
            val taken = found.mapIndexed { i, m ->
                val value = tidy(values[i])
                val district = districts.firstOrNull { value.startsWith(it, ignoreCase = true) && value.drop(it.length).firstOrNull()?.isLetter() != true }
                when {
                    localityField(m.groupValues[1]) == PasteField.DISTRICT && district != null -> value.take(district.length)
                    value.isNotEmpty() && value.none { it.isWhitespace() || it.isDigit() } && !addressWords.containsMatchIn(value) -> value
                    else -> null
                }
            }
            if (taken.all { it != null }) {
                var left = part
                for (i in found.indices.reversed()) {
                    val from = found[i].range.first
                    val to = part.indexOf(taken[i]!!, found[i].range.last + 1) + taken[i]!!.length
                    left = left.removeRange(from, to)
                    put(localityField(found[i].groupValues[1]), taken[i]!!)
                }
                return left.replace(Regex("""\s+"""), " ")
            }
            found.forEachIndexed { i, m ->
                val field = localityField(m.groupValues[1])
                val after = tidy(values[i]).substringBefore(' ')
                // "Haveli Taluka": the name is in front.
                val before = if (found.size == 1 && after.isEmpty()) tidy(part.substring(0, m.range.first)).substringAfterLast(' ') else ""
                val guess = after.ifEmpty { before }
                if (guess.isNotEmpty() && guess.none { it.isDigit() } && !addressWords.containsMatchIn(guess)) {
                    chips += PasteChip(field, guess, "Is the ${field.label.lowercase()} $guess?")
                }
            }
            return part
        }

        val lines = text.replace("\r", "").replace("*", "").lines()
            .map { it.replace(Regex("""^\s*\[[^\]]{4,40}]\s*[^:]{0,40}:\s*"""), "") }
        for (line in lines) {
            for (raw in line.split(inline).flatMap { it.split(',', ';', '|') }) {
                var part = tidy(raw)
                if (part.isEmpty() || greeting.matches(part)) continue
                val position = order++
                var key: Key? = null
                var labelled = ""
                for ((k, pattern) in labels) {
                    val m = pattern.find(part) ?: continue
                    val word = m.groupValues[1]
                    val separator = m.groupValues[2]
                    val value = m.groupValues[3].trim()
                    val accepted = separator.isNotEmpty() || value.isEmpty() || when (k) {
                        Key.MOBILE, Key.PINCODE -> plainDigits(value).first().let { it.isDigit() || it == '+' }
                        Key.ADDRESS -> word.equals("address", true) || word == "पत्ता"
                        Key.STATE -> stateNamed(value)
                        else -> false
                    }
                    if (!accepted) continue
                    key = k
                    labelled = part
                    part = value
                    evidence = evidence || value.isNotEmpty()
                    break
                }
                // A label on its own line: the value is on the next one.
                if (key != null && part.isEmpty()) { pending = key; continue }
                if (key == null) {
                    val bare = locality.find(part)
                    if (bare != null && bare.range.first == 0 && tidy(part.substring(bare.range.last + 1)).isEmpty()) {
                        pending = localityField(bare.groupValues[1])
                        continue
                    }
                    when (val waiting = pending) {
                        is Key -> { key = waiting; labelled = part }
                        is PasteField -> if (!locality.containsMatchIn(part) && part.none { it.isDigit() }) {
                            put(waiting, part)
                            pending = null
                            evidence = true
                            continue
                        }
                    }
                }
                pending = null

                val digits = plainDigits(part)
                val numbers = phone.findAll(digits).toList()
                if (numbers.isNotEmpty()) {
                    evidence = true
                    numbers.forEach { m -> phones += m.groupValues[1].filter { it.isDigit() } to (key == Key.MOBILE) }
                    for (m in numbers.reversed()) part = part.removeRange(m.range)
                    part = tidy(part.replace("()", ""))
                    val words = part.lowercase().split(Regex("""[^\p{L}\p{M}]+""")).filter { it.isNotEmpty() }
                    if (words.all { it in phoneWords } && part.none { plainDigits(it.toString())[0].isDigit() }) part = ""
                    if (part.isEmpty()) continue
                } else if (key == Key.MOBILE) {
                    notes += "Check this number, it is not a 10-digit mobile: $part"
                }

                val pinMatch = pin.findAll(plainDigits(part)).lastOrNull()?.takeIf { m ->
                    val after = tidy(part.substring(m.range.last + 1)).trim('.', ' ')
                    key == Key.PINCODE || after.isEmpty() || stateNamed(after)
                }
                if (pinMatch != null) {
                    evidence = true
                    put(PasteField.PINCODE, pinMatch.groupValues[1].filter { it.isDigit() })
                    part = tidy(part.removeRange(pinMatch.range))
                    if (part.isEmpty()) continue
                } else {
                    Regex("""(?<!\d)0\d{5}(?!\d)""").find(plainDigits(part))?.let {
                        notes += "${it.value} is not a valid PIN code. It is left in the address."
                    }
                    if (key == Key.PINCODE) {
                        notes += "Check the PIN code: $part"
                        rest += Part(labelled, position)
                        continue
                    }
                }

                when (key) {
                    Key.NAME -> { put(PasteField.NAME, part); continue }
                    Key.CITY -> { put(PasteField.CITY, part); continue }
                    Key.STATE -> {
                        val usual = states.firstOrNull { s -> s.any { it.equals(part.trimEnd('.'), true) } }?.first()
                        put(PasteField.STATE, usual ?: part)
                        continue
                    }
                    else -> {}
                }

                part = tidy(readLocality(part))
                if (part.isEmpty()) continue

                // A state written by itself, or Maharashtra closing a place name.
                val whole = states.firstOrNull { s -> s.any { it.equals(part.trimEnd('.'), true) } }
                if (whole != null) {
                    put(PasteField.STATE, whole.first())
                    continue
                }
                for (s in states) {
                    val spelling = s.firstOrNull { it.length > 2 && part.endsWith(" $it", ignoreCase = true) } ?: continue
                    val before = tidy(part.dropLast(spelling.length))
                    if (before.lowercase().endsWith(" of")) continue
                    if (s.first() == "Maharashtra") {
                        put(PasteField.STATE, s.first())
                        part = before
                    } else if (s.first() != "Goa") {
                        chips += PasteChip(PasteField.STATE, s.first(), "Is the state ${s.first()}?")
                    }
                }
                districts.firstOrNull { part.equals(it, true) || part.endsWith(" $it", true) }?.let {
                    chips += PasteChip(PasteField.DISTRICT, it, "Is the district $it?")
                }
                if (part.equals("Haveli", true) || part.startsWith("Haveli ", true)) {
                    chips += PasteChip(PasteField.TALUKA, "Haveli", "Is the taluka Haveli?")
                }
                if (part.isNotEmpty()) rest += Part(part, position)
            }
        }

        if (phones.isNotEmpty()) {
            val main = (phones.firstOrNull { it.second } ?: phones.first()).first
            named[PasteField.MOBILE] = main
            phones.map { it.first }.distinct().filter { it != main }.forEach {
                chips += PasteChip(PasteField.MOBILE, it, "Also found $it: use as mobile")
                chips += PasteChip(PasteField.ADD_TO_ADDRESS, it, "Add $it to the address")
            }
        }

        fun looksLikeName(p: String) = p.split(' ').size <= 4 && p.all { it.isLetter() || it in " .'" || Character.getType(it).toByte() == Character.NON_SPACING_MARK || Character.getType(it).toByte() == Character.COMBINING_SPACING_MARK } &&
            !addressWords.containsMatchIn(p) && !stateNamed(p) && districts.none { it.equals(p, true) }

        if (PasteField.NAME !in named && (phones.isNotEmpty() || PasteField.PINCODE in named)) {
            val first = rest.firstOrNull { it.order == 0 }
            val last = rest.lastOrNull()
            if (first != null && ' ' in first.text && looksLikeName(first.text)) {
                named[PasteField.NAME] = first.text
                rest.remove(first)
                notes += "Name is a guess from the first line. Please check it."
            } else {
                val maybe = first?.takeIf { looksLikeName(it.text) } ?: last?.takeIf { ' ' in it.text && looksLikeName(it.text) }
                maybe?.let { chips += PasteChip(PasteField.NAME, it.text, "Is the name ${it.text}?") }
            }
        }

        // Text that says nothing about a person or a place is left alone.
        if (!evidence && named.isEmpty() && rest.none { addressWords.containsMatchIn(it.text) }) return PastedCustomer()

        fun v(f: PasteField) = named[f].orEmpty()
        return PastedCustomer(
            name = v(PasteField.NAME), mobile = v(PasteField.MOBILE), address = rest.joinToString(", ") { it.text },
            taluka = v(PasteField.TALUKA), district = v(PasteField.DISTRICT), state = v(PasteField.STATE),
            pincode = v(PasteField.PINCODE), city = v(PasteField.CITY),
            suggestions = chips.distinct().filter { c -> c.field == PasteField.ADD_TO_ADDRESS || !v(c.field).equals(c.value, true) },
            notes = notes.distinct(),
            source = text.trim(),
        )
    }
}
