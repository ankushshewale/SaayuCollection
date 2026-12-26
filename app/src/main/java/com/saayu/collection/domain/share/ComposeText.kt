package com.saayu.collection.domain.share

import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.Money
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.Pricing

/**
 * The words of every shared message, for the phone and the laptop. With the default ticks each one is what the
 * app sent before the composer, except where the approved decisions turn a detail off (color list, price).
 */
object ComposeText {
    private const val AVAILABILITY = "Is this saree available in these colors?"

    /** True when the saved customer template is not the built-in one, so it decides for itself what it says. */
    fun isOwnTemplate(template: String) = CustomerMessage.normalize(template) != CustomerMessage.DEFAULT_TEMPLATE

    private fun templateHas(template: String, name: String) = CustomerMessage.normalize(template).contains("{$name}", ignoreCase = true)

    private const val TEMPLATE_DECIDES = "your template decides"

    private fun templateTicks(input: ComposeInput, priceDefault: Boolean, detailsLabel: String): List<Tick> {
        val own = isOwnTemplate(input.template)
        return listOf(
            Tick("price", "Selling price", priceDefault, TEMPLATE_DECIDES.takeIf { own }),
            Tick("details", detailsLabel, true, TEMPLATE_DECIDES.takeIf { own && !templateHas(input.template, "details") }),
        )
    }

    private val colorList = Tick("colors", "Color list", false)

    fun ticks(kind: ComposeKind, audience: Audience, input: ComposeInput, variant: PriceVariant = PriceVariant.MESSAGE): List<Tick> {
        val offered = appTicks(kind, audience, input, variant)
        val words = MessageKind.of(kind)?.let { input.custom[it.key] } ?: return offered
        // Own words decide what can be said: a tick they have no place for is switched off, never added.
        return offered.map { t ->
            val places = placesFor[t.key]
            if (t.disabled == null && places != null && places.none { Templates.has(words, it) }) t.copy(disabled = NOT_IN_WORDS) else t
        }
    }

    const val NOT_IN_WORDS = "Not in your words"

    /** The placeholders that carry each tick's detail. An empty list means the app's own words only. */
    private val placesFor: Map<String, List<String>> = mapOf(
        "price" to listOf("sarees"), "details" to listOf("sarees"), "ordered" to listOf("sarees"),
        "terms" to listOf("terms"), "greet" to emptyList(), "thanks" to emptyList(),
        "items" to listOf("items"), "total" to listOf("total", "amounts"), "due" to listOf("balance"),
        "totals" to listOf("total", "received"), "status" to listOf("amounts", "paid_line"),
        "mine" to listOf("my_mobile"), "code" to listOf("items_with_cost"), "wprice" to listOf("items_with_cost"),
        "cust" to listOf("customer"), "video" to listOf("video_line"), "held" to listOf("held_sentence"),
        "credit" to listOf("credit_sentence"), "tracking" to listOf("tracking"), "expected" to listOf("expected"),
        "link" to listOf("tracking_link"),
    ) + DeliveryTicks.keys.associateWith { listOf("deliver_to", "delivery_details") }

    private fun appTicks(kind: ComposeKind, audience: Audience, input: ComposeInput, variant: PriceVariant): List<Tick> {
        val order = input.order
        return when (kind) {
            ComposeKind.PRODUCT -> when (audience) {
                Audience.STATUS -> statusTicks()
                Audience.CUSTOMER -> listOf(
                    Tick("name", "Name", true), Tick("code", "Code", true), colorList, Tick("details", "Details", true),
                    Tick("price", "Selling price", false), Tick("terms", "Terms", false, "no terms saved".takeIf { input.terms.isBlank() }),
                )
                Audience.WHOLESALER -> listOf(
                    Tick("ask", "Availability question", true), Tick("name", "Name", false), Tick("code", "Code", false),
                    colorList, Tick("wprice", "Supplier cost", false),
                )
            }
            ComposeKind.PHOTO -> listOf(
                Tick("name", "Name", true), Tick("code", "Code", true), Tick("color", "Color", true), Tick("details", "Details", true),
                if (audience == Audience.WHOLESALER) Tick("wprice", "Supplier cost", true) else Tick("price", "Selling price", false),
            )
            ComposeKind.STATUS_MANY -> statusTicks()
            ComposeKind.PRICE_REPLY -> if (variant == PriceVariant.TERMS_ONLY) emptyList() else templateTicks(input, true, "Details") +
                colorList.copy(disabled = TEMPLATE_DECIDES.takeIf { templateHas(input.template, "colors") })
            ComposeKind.ORDER_DETAILS -> templateTicks(input, true, "Saree details") +
                Tick("ordered", "Ordered color and quantity", false) + DeliveryTicks.of(CardFields.ORDER_CUSTOMER) +
                Tick("terms", "Terms", true, "no terms saved".takeIf { input.terms.isBlank() })
            ComposeKind.ORDER_CARDS -> listOf(
                Tick("greet", "Confirmation note", true), Tick("items", "Item list", false),
                Tick("total", "Order total", false), Tick("due", "Balance due", false),
            )
            ComposeKind.WHOLESALER_ORDER, ComposeKind.WHOLESALER_REMINDER -> listOf(
                Tick("mine", "Saayu\u2019s mobile", true, "not saved in Settings".takeIf { input.ownerMobile.isBlank() }),
                Tick("code", "Code", true), Tick("wprice", "Supplier cost", true),
            ) + DeliveryTicks.of(CardFields.ORDER_WHOLESALER)
            ComposeKind.PAYMENT_REMINDER -> listOf(Tick("items", "Saree names", true), Tick("totals", "Total and received", false))
            ComposeKind.CLAIM -> listOf(Tick("cust", "Customer name", true), Tick("video", "Unboxing video line", true))
            ComposeKind.CANCEL_CUSTOMER -> if ((order?.advance ?: 0) > 0) listOf(Tick("held", "Money held for the customer", true)) else emptyList()
            ComposeKind.CANCEL_WHOLESALER -> if ((order?.credit ?: 0) > 0) listOf(Tick("credit", "Credit to adjust", true)) else emptyList()
            ComposeKind.SHIPPED -> listOf(Tick("tracking", "Tracking number", true), Tick("expected", "Expected date", true), Tick("link", "Tracking link", true))
            ComposeKind.INVOICE -> listOf(Tick("total", "Total", true), Tick("status", "Balance / paid line", true), Tick("thanks", "Thank you", true))
            ComposeKind.PAYMENT_RECEIPT, ComposeKind.DELIVERED_THANKS, ComposeKind.REFUND_CONFIRMATION, ComposeKind.ADVANCE_HELD -> emptyList()
        }
    }

    private fun statusTicks() = listOf(Tick("name", "Name", true), Tick("code", "Code", true), Tick("details", "Details", true), colorList)

    private fun lines(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString("\n")
    private fun blocks(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString("\n\n")

    /** The message for the ticked fields. A disabled tick counts as off, except where the template decides. */
    fun text(kind: ComposeKind, audience: Audience, input: ComposeInput, on: Set<String>, variant: PriceVariant = PriceVariant.MESSAGE): String {
        val message = MessageKind.of(kind)
        if (message != null) {
            // The four optional messages are always filled from words; the rest only once somebody changed them.
            val words = input.custom[message.key] ?: message.default.takeIf { kind in optional }
            if (words != null) return values(message, input, on)?.let { Templates.render(words, it) }.orEmpty()
        }
        val order = input.order
        return when (kind) {
            ComposeKind.PRODUCT -> input.sarees.firstOrNull()?.let { s ->
                when (audience) {
                    Audience.STATUS -> statusCaption(s, on)
                    Audience.CUSTOMER -> blocks(
                        lines(
                            s.name.takeIf { "name" in on },
                            "Code: ${s.code}".takeIf { "code" in on && s.code.isNotBlank() },
                            "Available colors: ${s.colors.joinToString(", ")}".takeIf { "colors" in on && s.colors.isNotEmpty() },
                            "Price: ${Pricing.rupees(s.sellingPrice)}".takeIf { "price" in on },
                        ),
                        CustomerMessage.detailsOf(s.notes).takeIf { "details" in on },
                        input.terms.trim().takeIf { "terms" in on },
                    )
                    Audience.WHOLESALER -> blocks(
                        AVAILABILITY.takeIf { "ask" in on },
                        lines(
                            s.name.takeIf { "name" in on },
                            "Code: ${s.code}".takeIf { "code" in on && s.code.isNotBlank() },
                            "Colors: ${s.colors.joinToString(", ")}".takeIf { "colors" in on && s.colors.isNotEmpty() },
                            "Price: ${Pricing.rupees(s.wholesalePrice)}".takeIf { "wprice" in on },
                        ),
                    )
                }
            }.orEmpty()
            ComposeKind.PHOTO -> input.sarees.firstOrNull()?.let { photo(it, audience, on) }.orEmpty()
            ComposeKind.STATUS_MANY -> input.sarees.map { statusCaption(it, on) }.filter { it.isNotEmpty() }.distinct()
                .joinToString("\n\n\u2014\u2014\u2014\n\n")
            ComposeKind.PRICE_REPLY -> priceReply(input, on, variant)
            ComposeKind.ORDER_DETAILS -> order?.let { orderDetails(input, it, on) }.orEmpty()
            ComposeKind.ORDER_CARDS -> order?.let { orderCards(it, on) }.orEmpty()
            ComposeKind.WHOLESALER_ORDER, ComposeKind.WHOLESALER_REMINDER -> order?.let { o ->
                val items = o.lines.map { OrderRules.Line(it.name, if ("code" in on) it.code else "", it.color, it.quantity, it.unitWholesalePrice) }
                val mine = if ("mine" in on) input.ownerMobile else ""
                val fields = DeliveryTicks.fields(on)
                if (kind == ComposeKind.WHOLESALER_ORDER) OrderRules.wholesalerMessage(items, o.delivery, fields, mine, showPrice = "wprice" in on)
                else OrderRules.wholesalerReminder(items, o.delivery, fields, mine, o.sentOn, showPrice = "wprice" in on)
            }.orEmpty()
            ComposeKind.PAYMENT_REMINDER -> order?.let { o ->
                val items = if ("items" in on) OrderRules.itemsPhrase(o.lines.map { it.name }.filter { it.isNotEmpty() }) else "order"
                val message = OrderRules.reminderMessage(o.customerName, items, OrderRules.remaining(o.total, o.received), o.nextStep)
                blocks(message, "Order total: ${Pricing.rupees(o.total)}\nReceived: ${Pricing.rupees(o.received)}".takeIf { "totals" in on })
            }.orEmpty()
            ComposeKind.CLAIM -> order?.let { o ->
                lines(
                    "Hi, there is a problem with an order.",
                    "Order #${o.id}: " + o.lines.filter { it.name.isNotEmpty() }.joinToString(", ") { if (it.quantity > 1) "${it.name} x${it.quantity}" else it.name },
                    "Customer: ${o.customerName}".takeIf { "cust" in on },
                    "Issue: ${o.issueNote}",
                    "I will share the unboxing video.".takeIf { "video" in on },
                )
            }.orEmpty()
            ComposeKind.CANCEL_CUSTOMER -> order?.let { o ->
                Money.customerNote(o.customerName, o.lines.map { it.name }.filter { it.isNotEmpty() }.distinct(), o.cancelReason, if ("held" in on) o.advance else 0)
            }.orEmpty()
            ComposeKind.CANCEL_WHOLESALER -> order?.let { o ->
                Money.wholesalerNote(
                    o.splitFromId.takeIf { it != 0L } ?: o.id,
                    o.lines.map { l -> listOf(l.name, l.code, l.color).filter { it.isNotBlank() }.joinToString(" ") + " \u00D7 " + l.quantity },
                    o.cancelReason, if ("credit" in on) o.credit else 0,
                )
            }.orEmpty()
            ComposeKind.SHIPPED -> order?.let { o ->
                input.shipment?.let { s ->
                    OrderRules.shippedMessage(
                        o.customerName, o.lines.map { it.name to it.quantity }, s.courier, s.tracking,
                        if ("expected" in on) s.expected else "", showTracking = "tracking" in on, showLink = "link" in on,
                    )
                }
            }.orEmpty()
            ComposeKind.INVOICE -> input.invoice?.let { invoice(it, on) }.orEmpty()
            else -> ""
        }
    }

    private val optional = setOf(ComposeKind.PAYMENT_RECEIPT, ComposeKind.DELIVERED_THANKS, ComposeKind.REFUND_CONFIRMATION, ComposeKind.ADVANCE_HELD)

    /**
     * What each placeholder stands for, with the ticks applied: an unticked detail is empty, so its line goes. A
     * customer message is never given supplier data, nor a supplier message a selling price. Null when the message
     * has nothing to say.
     */
    private fun values(kind: MessageKind, input: ComposeInput, on: Set<String>): Map<String, String>? {
        val o = input.order ?: return null
        val names = o.lines.map { it.name }.filter { it.isNotEmpty() }
        val first = o.customerName.trim().substringBefore(' ')
        val balance = OrderRules.remaining(o.total, o.received)
        fun rupees(n: Int) = Pricing.rupees(n)
        fun counted(lines: List<ShareLine>) = lines.filter { it.name.isNotEmpty() }.joinToString(", ") { if (it.quantity > 1) "${it.name} x${it.quantity}" else it.name }
        val base = mapOf(
            "first_name" to first, "customer" to o.customerName, "order_no" to "${o.id}",
            "greeting" to if (first.isEmpty()) "Hi!" else "Hi $first!",
        )
        val own: Map<String, String> = when (kind) {
            MessageKind.ORDER_DETAILS -> {
                if (o.lines.isEmpty()) return null
                val sarees = o.lines.joinToString("\n\n") { l ->
                    blocks(
                        templated(input, l.name, l.code, l.unitPrice, l.allColors, l.notes, on),
                        "Color: ${l.color} \u00D7 ${l.quantity}".takeIf { "ordered" in on },
                    )
                }
                val deliver = OrderRules.deliveryLines(o.delivery, DeliveryTicks.fields(on))
                mapOf(
                    "sarees" to sarees, "deliver_to" to if (deliver.isEmpty()) "" else "*Deliver to*\n" + deliver.joinToString("\n"),
                    "terms" to if ("terms" in on) input.terms.trim() else "", "total" to rupees(o.total), "price_summary" to priceSummary(o),
                    "discount" to if (o.discount > 0) rupees(o.discount) else "",
                )
            }
            MessageKind.ORDER_CARDS -> mapOf(
                "items" to if ("items" in on) o.lines.mapIndexed { i, l -> "${i + 1}. ${l.name}, ${l.color} \u00D7 ${l.quantity}" }.joinToString("\n") else "",
                "total" to if ("total" in on) rupees(o.total) else "", "balance" to if ("due" in on) rupees(balance) else "",
            )
            MessageKind.PAYMENT_REMINDER -> mapOf(
                "items" to if ("items" in on) OrderRules.itemsPhrase(names) else "order", "balance" to rupees(balance),
                "total" to if ("totals" in on) rupees(o.total) else "", "received" to if ("totals" in on) rupees(o.received) else "",
                "next_step" to o.nextStep, "discount" to if (o.discount > 0) rupees(o.discount) else "",
            )
            MessageKind.PAYMENT_RECEIPT -> {
                val p = o.payment?.takeIf { !it.refund } ?: return null
                mapOf(
                    "amount" to rupees(p.amount), "method" to p.method, "date" to p.date,
                    "total" to rupees(o.total), "received" to rupees(o.received), "balance" to rupees(balance),
                    "discount" to if (o.discount > 0) rupees(o.discount) else "",
                    "after_discount" to if (o.discount > 0) "(after ${rupees(o.discount)} off)" else "",
                )
            }
            MessageKind.REFUND_CONFIRMATION -> {
                val p = o.payment?.takeIf { it.refund } ?: return null
                mapOf("amount" to rupees(p.amount), "method" to p.method, "date" to p.date)
            }
            MessageKind.ADVANCE_HELD -> {
                if (o.advance <= 0) return null
                mapOf("advance" to rupees(o.advance))
            }
            MessageKind.DELIVERED_THANKS -> mapOf("items" to OrderRules.itemsPhrase(names))
            MessageKind.SHIPPED -> {
                val s = input.shipment ?: return null
                val number = s.tracking.trim()
                val plain = OrderRules.shippedMessage(o.customerName, o.lines.map { it.name to it.quantity }, s.courier, s.tracking, "", showTracking = false, showLink = false)
                val link = OrderRules.shippedMessage(o.customerName, o.lines.map { it.name to it.quantity }, s.courier, s.tracking, "", showTracking = false, showLink = "link" in on)
                mapOf(
                    "shipped_sentence" to plain.removePrefix(base.getValue("greeting")).trim(), "items" to OrderRules.itemsPhrase(names),
                    "courier" to s.courier, "tracking" to if ("tracking" in on) number else "",
                    "expected" to if ("expected" in on) s.expected.takeIf { it != "-" }.orEmpty() else "",
                    "tracking_link" to link.removePrefix(plain).trim(), "balance" to if (balance > 0) rupees(balance) else "",
                )
            }
            MessageKind.CANCEL_CUSTOMER -> mapOf(
                "items" to names.distinct().joinToString(", ").ifEmpty { "your saree" },
                "what_happened" to if (o.cancelReason == Money.OUT_OF_STOCK) "is out of stock and has been cancelled" else "has been cancelled",
                "held_sentence" to if (o.advance > 0 && "held" in on) "We are holding ${rupees(o.advance)} for you, to use on another saree." else "",
            )
            MessageKind.INVOICE -> {
                val d = input.invoice ?: return null
                mapOf(
                    "invoice_no" to d.number, "shop" to d.shopName,
                    "amounts" to invoice(d, on - "thanks").removePrefix("Invoice ${d.number} from ${d.shopName}.").trim(), "total" to if ("total" in on) rupees(d.total) else "",
                    "paid_line" to if ("status" !in on) "" else if (d.balance > 0) "Balance due ${rupees(d.balance)}" else "Paid in full",
                )
            }
            MessageKind.NEW_ORDER, MessageKind.SHIP_REMINDER -> {
                val items = o.lines.map { OrderRules.Line(it.name, if ("code" in on) it.code else "", it.color, it.quantity, it.unitWholesalePrice) }
                val deliver = OrderRules.deliveryLines(o.delivery, DeliveryTicks.fields(on))
                mapOf(
                    "items_with_cost" to OrderRules.supplierItems(items, "wprice" in on),
                    "delivery_details" to if (deliver.isEmpty()) "" else "*Deliver to*\n" + deliver.joinToString("\n"),
                    "my_mobile" to if ("mine" in on) input.ownerMobile else "", "sent_date" to o.sentOn.orEmpty(),
                    "sent_line" to o.sentOn?.let { "Sent to you on $it." }.orEmpty(),
                )
            }
            MessageKind.CLAIM -> mapOf(
                "items" to counted(o.lines), "customer" to if ("cust" in on) o.customerName else "", "issue" to o.issueNote,
                "video_line" to if ("video" in on) "I will share the unboxing video." else "",
            )
            MessageKind.CANCEL_SUPPLIER -> mapOf(
                "order_no" to "${o.splitFromId.takeIf { it != 0L } ?: o.id}",
                "what_happened" to if (o.cancelReason == Money.OUT_OF_STOCK) "Cancelled, out of stock:" else "Please cancel:",
                "items" to o.lines.joinToString("\n") { l -> listOf(l.name, l.code, l.color).filter { it.isNotBlank() }.joinToString(" ") + " \u00D7 " + l.quantity },
                "credit_sentence" to if (o.credit > 0 && "credit" in on) "Please adjust ${rupees(o.credit)} against our next order." else "",
            )
        }
        return base + own
    }

    private fun statusCaption(s: ShareSaree, on: Set<String>): String = blocks(
        lines(s.name.trim().takeIf { "name" in on }, "Code: ${s.code.trim()}".takeIf { "code" in on && s.code.isNotBlank() }),
        CustomerMessage.detailsOf(s.notes).takeIf { "details" in on },
        "Colors: ${s.colors.joinToString(", ")}".takeIf { "colors" in on && s.colors.isNotEmpty() },
    )

    private fun photo(s: ShareSaree, audience: Audience, on: Set<String>): String {
        val details = CustomerMessage.detailsOf(s.notes)
        return buildList {
            if ("name" in on) add(s.name)
            if ("code" in on && s.code.isNotBlank()) add("Code: ${s.code}")
            if ("color" in on && s.color.isNotBlank()) add("Color: ${s.color}")
            if ("details" in on && details.isNotBlank()) add("\n$details")
            // Each side only ever has its own price.
            if (audience == Audience.WHOLESALER && "wprice" in on) add("\nPrice: \u20B9${s.wholesalePrice}")
            if (audience == Audience.CUSTOMER && "price" in on) add("\nPrice: \u20B9${s.sellingPrice}")
        }.joinToString("\n").trim()
    }

    /** The saved template filled in. With the built-in one, price and details follow their ticks. */
    private fun templated(input: ComposeInput, name: String, code: String, price: Int, colors: List<String>, notes: String, on: Set<String>, terms: String = ""): String {
        val own = isOwnTemplate(input.template)
        val template = CustomerMessage.normalize(input.template).let {
            if (!own && "price" !in on) it.replace(" for {price}", "") else it
        }
        val details = if ("details" in on) CustomerMessage.detailsOf(notes) else ""
        return CustomerMessage.render(template, name, code, price, colors, terms, details)
    }

    private fun priceReply(input: ComposeInput, on: Set<String>, variant: PriceVariant): String {
        if (variant == PriceVariant.TERMS_ONLY) return input.terms.trim()
        val s = input.sarees.firstOrNull() ?: return ""
        val template = CustomerMessage.normalize(input.template)
        var message = templated(input, s.name, s.code, s.sellingPrice, s.colors, s.notes, on, input.terms)
        if ("colors" in on && !templateHas(input.template, "colors") && s.colors.isNotEmpty()) {
            message = blocks(message, "Colors: ${s.colors.joinToString(", ")}")
        }
        return if (variant == PriceVariant.WITH_TERMS && !CustomerMessage.placesTerms(template)) CustomerMessage.withTerms(message, input.terms) else message
    }

    private fun orderDetails(input: ComposeInput, o: ShareOrder, on: Set<String>): String {
        if (o.lines.isEmpty()) return ""
        val parts = o.lines.map { l ->
            blocks(
                templated(input, l.name, l.code, l.unitPrice, l.allColors, l.notes, on),
                "Color: ${l.color} \u00D7 ${l.quantity}".takeIf { "ordered" in on },
            )
        }
        val deliver = OrderRules.deliveryLines(o.delivery, DeliveryTicks.fields(on))
        val body = blocks(
            parts.joinToString("\n\n") + if (deliver.isEmpty()) "" else "\n\n*Deliver to*\n" + deliver.joinToString("\n"),
            priceSummary(o).ifEmpty { null },
        )
        return if ("terms" in on) CustomerMessage.withTerms(body, input.terms) else body
    }

    /** Only an order with a discount spells out its total. */
    private fun priceSummary(o: ShareOrder): String = if (o.discount <= 0) "" else
        "Total: ${Pricing.rupees(o.total + o.discount)}\nDiscount: ${Pricing.rupees(o.discount)}\nTo pay: ${Pricing.rupees(o.total)}"

    private fun orderCards(o: ShareOrder, on: Set<String>): String = blocks(
        "Hi ${o.customerName}, your order is confirmed. Please check the details on each card and tell me if anything is wrong."
            .takeIf { "greet" in on },
        lines(
            o.lines.mapIndexed { i, l -> "${i + 1}. ${l.name}, ${l.color} \u00D7 ${l.quantity}" }.joinToString("\n").takeIf { "items" in on },
            "Order total: ${Pricing.rupees(o.total)}".takeIf { "total" in on },
            "Balance due: ${Pricing.rupees(OrderRules.remaining(o.total, o.received))}".takeIf { "due" in on },
        ),
    )

    private fun invoice(d: ShareInvoice, on: Set<String>): String = buildString {
        append("Invoice ${d.number} from ${d.shopName}.")
        val total = "total" in on
        val status = "status" in on
        if (total) append(" Total ${Pricing.rupees(d.total)}")
        if (status) {
            val line = if (d.balance > 0) "balance due ${Pricing.rupees(d.balance)}" else "paid in full"
            append(if (total) ", $line" else " ${line.replaceFirstChar { it.uppercase() }}")
        }
        if (total || status) append(".")
        if ("thanks" in on) append(" Thank you!")
    }
}
