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
                    colorList, Tick("wprice", "Wholesale price", false),
                )
            }
            ComposeKind.PHOTO -> listOf(
                Tick("name", "Name", true), Tick("code", "Code", true), Tick("color", "Color", true), Tick("details", "Details", true),
                if (audience == Audience.WHOLESALER) Tick("wprice", "Wholesale price", true) else Tick("price", "Selling price", false),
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
                Tick("code", "Code", true), Tick("wprice", "Wholesale price", true),
            ) + DeliveryTicks.of(CardFields.ORDER_WHOLESALER)
            ComposeKind.PAYMENT_REMINDER -> listOf(Tick("items", "Saree names", true), Tick("totals", "Total and received", false))
            ComposeKind.CLAIM -> listOf(Tick("cust", "Customer name", true), Tick("video", "Unboxing video line", true))
            ComposeKind.CANCEL_CUSTOMER -> if ((order?.advance ?: 0) > 0) listOf(Tick("held", "Money held for the customer", true)) else emptyList()
            ComposeKind.CANCEL_WHOLESALER -> if ((order?.credit ?: 0) > 0) listOf(Tick("credit", "Credit to adjust", true)) else emptyList()
            ComposeKind.SHIPPED -> listOf(Tick("tracking", "Tracking number", true), Tick("expected", "Expected date", true), Tick("link", "Tracking link", true))
            ComposeKind.INVOICE -> listOf(Tick("total", "Total", true), Tick("status", "Balance / paid line", true), Tick("thanks", "Thank you", true))
        }
    }

    private fun statusTicks() = listOf(Tick("name", "Name", true), Tick("code", "Code", true), Tick("details", "Details", true), colorList)

    private fun lines(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString("\n")
    private fun blocks(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString("\n\n")

    /** The message for the ticked fields. A disabled tick counts as off, except where the template decides. */
    fun text(kind: ComposeKind, audience: Audience, input: ComposeInput, on: Set<String>, variant: PriceVariant = PriceVariant.MESSAGE): String {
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
                val message = OrderRules.reminderMessage(o.customerName, items, OrderRules.remaining(o.total, o.received))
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
        }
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
    private fun templated(input: ComposeInput, name: String, code: String, price: Int, colors: List<String>, notes: String, on: Set<String>): String {
        val own = isOwnTemplate(input.template)
        val template = CustomerMessage.normalize(input.template).let {
            if (!own && "price" !in on) it.replace(" for {price}", "") else it
        }
        val details = if ("details" in on) CustomerMessage.detailsOf(notes) else ""
        return CustomerMessage.render(template, name, code, price, colors, "", details)
    }

    private fun priceReply(input: ComposeInput, on: Set<String>, variant: PriceVariant): String {
        if (variant == PriceVariant.TERMS_ONLY) return input.terms.trim()
        val s = input.sarees.firstOrNull() ?: return ""
        var message = templated(input, s.name, s.code, s.sellingPrice, s.colors, s.notes, on)
        if ("colors" in on && !templateHas(input.template, "colors") && s.colors.isNotEmpty()) {
            message = blocks(message, "Colors: ${s.colors.joinToString(", ")}")
        }
        return if (variant == PriceVariant.WITH_TERMS) CustomerMessage.withTerms(message, input.terms) else message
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
        val body = parts.joinToString("\n\n") + if (deliver.isEmpty()) "" else "\n\n*Deliver to*\n" + deliver.joinToString("\n")
        return if ("terms" in on) CustomerMessage.withTerms(body, input.terms) else body
    }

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
