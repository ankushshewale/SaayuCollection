package com.saayu.collection.domain.share

/**
 * The messages whose words can be changed in Settings. A message nobody changed is built by [ComposeText] as before;
 * only a changed one is stored (in app_text) and filled from its placeholders.
 */
enum class MessageKind(val compose: ComposeKind, val title: String, val placeholders: List<String>, val default: String) {
    ORDER_DETAILS(ComposeKind.ORDER_DETAILS, "Order details", listOf("sarees", "deliver_to", "price_summary", "terms", "first_name", "customer", "greeting", "order_no", "total", "discount"),
        "{sarees}\n\n{deliver_to}\n\n{price_summary}\n\n{terms}"),
    ORDER_CARDS(ComposeKind.ORDER_CARDS, "Order cards note", listOf("first_name", "customer", "greeting", "order_no", "items", "total", "balance"),
        "Hi {customer}, your order is confirmed. Please check the details on each card and tell me if anything is wrong.\n\n{items}\nOrder total: {total}\nBalance due: {balance}"),
    PAYMENT_REMINDER(ComposeKind.PAYMENT_REMINDER, "Payment reminder", listOf("first_name", "customer", "greeting", "items", "balance", "total", "received", "discount", "next_step", "order_no"),
        "Hi {first_name}! A gentle reminder: {balance} is pending for your {items}. {next_step} Thank you!\n\nOrder total: {total}\nReceived: {received}"),
    PAYMENT_RECEIPT(ComposeKind.PAYMENT_RECEIPT, "Payment receipt", listOf("first_name", "customer", "greeting", "amount", "method", "date", "order_no", "total", "after_discount", "discount", "received", "balance"),
        "Hi {first_name}! I received {amount} for order #{order_no}.\n\nTotal: {total} {after_discount}\nReceived: {received}\nBalance: {balance}\n\nThank you!"),
    SHIPPED(ComposeKind.SHIPPED, "Shipment and tracking", listOf("greeting", "first_name", "customer", "shipped_sentence", "items", "courier", "tracking", "expected", "tracking_link", "balance", "order_no"),
        "{greeting} {shipped_sentence}\n\n*Tracking number:* {tracking}\n*Expected delivery:* {expected}\n\n{tracking_link}"),
    DELIVERED_THANKS(ComposeKind.DELIVERED_THANKS, "Delivered thank-you", listOf("first_name", "customer", "greeting", "items", "order_no"),
        "Hi {first_name}! Your sarees have been delivered. Thank you for shopping with Saayu\u2019s Collection!"),
    REFUND_CONFIRMATION(ComposeKind.REFUND_CONFIRMATION, "Refund confirmation", listOf("first_name", "customer", "greeting", "amount", "method", "date", "order_no"),
        "Hi {first_name}! I have refunded {amount} for order #{order_no} by {method} on {date}. Thank you!"),
    ADVANCE_HELD(ComposeKind.ADVANCE_HELD, "Advance held", listOf("first_name", "customer", "greeting", "advance", "order_no"),
        "Hi {first_name}! I am holding {advance} from order #{order_no} for you, to use on a future order. Thank you!"),
    CANCEL_CUSTOMER(ComposeKind.CANCEL_CUSTOMER, "Cancellation", listOf("greeting", "first_name", "customer", "items", "what_happened", "held_sentence", "order_no"),
        "{greeting} Sorry, {items} {what_happened}. {held_sentence} Thank you!"),
    INVOICE(ComposeKind.INVOICE, "Invoice caption", listOf("invoice_no", "shop", "amounts", "total", "paid_line", "first_name", "customer", "greeting", "order_no"),
        "Invoice {invoice_no} from {shop}. {amounts} Thank you!"),
    NEW_ORDER(ComposeKind.WHOLESALER_ORDER, "New order", listOf("items_with_cost", "delivery_details", "my_mobile", "order_no"),
        "*New order* | Saayu's Collection\nSaayu's mobile: {my_mobile}\n\n{items_with_cost}\n\n{delivery_details}"),
    SHIP_REMINDER(ComposeKind.WHOLESALER_REMINDER, "Reminder to ship", listOf("items_with_cost", "delivery_details", "my_mobile", "sent_line", "sent_date", "order_no"),
        "*Reminder: please ship this order* | Saayu's Collection\n{sent_line} Please ship it soon and share the courier and tracking number.\nSaayu's mobile: {my_mobile}\n\n{items_with_cost}\n\n{delivery_details}"),
    CLAIM(ComposeKind.CLAIM, "Problem or claim", listOf("order_no", "items", "customer", "issue", "video_line"),
        "Hi, there is a problem with an order.\nOrder #{order_no}: {items}\nCustomer: {customer}\nIssue: {issue}\n{video_line}"),
    CANCEL_SUPPLIER(ComposeKind.CANCEL_WHOLESALER, "Cancellation or credit", listOf("order_no", "what_happened", "items", "credit_sentence"),
        "*Order update* | Saayu's Collection\nOrder #{order_no}\n\n{what_happened}\n{items}\n\n{credit_sentence}");

    val key: String get() = "msg_" + compose.key
    val supplier: Boolean get() = compose.audiences.first() == Audience.WHOLESALER

    companion object {
        fun of(compose: ComposeKind) = entries.firstOrNull { it.compose == compose }
        fun of(key: String) = entries.firstOrNull { it.compose.key == key }
    }
}

object Templates {
    private val placeholder = Regex("\\{([^{}\\n]*)\\}")

    /** A placeholder with one bracket only, which would otherwise be sent as typed. */
    private val halfTyped = Regex("\\{[A-Za-z_]+|[A-Za-z_]+\\}")

    /** Placeholders that are a whole sentence inside a line: when empty only they go, not the line. */
    private val sentences = setOf("next_step", "held_sentence", "credit_sentence", "greeting", "amounts", "sent_line", "after_discount")

    /** Why [text] cannot be saved, or null. No placeholder is compulsory: only empty, unknown or half-typed text is refused. */
    fun problem(text: String, offered: List<String>): String? {
        if (text.isBlank()) return "The message is empty. Use Reset to default instead."
        placeholder.findAll(text).map { it.groupValues[1] }.firstOrNull { name -> offered.none { it.equals(name, ignoreCase = true) } }?.let { wrong ->
            val closest = offered.minBy { distance(it, wrong.lowercase()) }
            return "{$wrong} is not a placeholder." + if (distance(closest, wrong.lowercase()) <= 3) " Did you mean {$closest}?" else ""
        }
        halfTyped.find(placeholder.replace(text, " "))?.let { return "\"${it.value}\" is missing a bracket." }
        return null
    }

    fun problem(kind: MessageKind, text: String): String? = problem(text, kind.placeholders)

    /** Optional remarks about saved words. They never stop a save and nothing is put back. */
    fun notes(kind: MessageKind, text: String): List<String> = listOfNotNull(
        "An advance that is kept is not a refund.".takeIf { kind == MessageKind.ADVANCE_HELD && text.contains("refund", ignoreCase = true) },
        "This message has no saree list.".takeIf {
            (kind == MessageKind.NEW_ORDER || kind == MessageKind.SHIP_REMINDER) && !has(text, "items_with_cost")
        },
        "This message has no delivery address.".takeIf {
            (kind == MessageKind.NEW_ORDER || kind == MessageKind.SHIP_REMINDER) && !has(text, "delivery_details")
        },
    )

    fun has(text: String, name: String) = text.contains("{$name}", ignoreCase = true)

    /** Fills [template]. A line whose detail is missing is left out. */
    fun render(template: String, values: Map<String, String>): String {
        val lines = template.lines().mapNotNull { line ->
            var drop = false
            val filled = placeholder.replace(line) { m ->
                val name = m.groupValues[1].lowercase()
                val value = values[name] ?: return@replace m.value
                if (value.isEmpty() && name !in sentences) drop = true
                value
            }
            when {
                drop -> null
                filled == line -> line
                else -> filled.replace(Regex("(?<=\\S)  +"), " ").trim()
            }
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }
}
