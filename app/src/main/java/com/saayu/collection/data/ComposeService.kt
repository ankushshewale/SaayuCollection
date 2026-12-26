package com.saayu.collection.data

import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.delivery
import com.saayu.collection.domain.share.MessageKind
import com.saayu.collection.domain.share.SharePayment
import com.saayu.collection.domain.share.ComposeInput
import com.saayu.collection.domain.share.Sensitive
import com.saayu.collection.domain.share.ShareInvoice
import com.saayu.collection.domain.share.ShareLine
import com.saayu.collection.domain.share.ShareOrder
import com.saayu.collection.domain.share.ShareSaree
import com.saayu.collection.domain.share.WholesalerContact
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A message's data, what must be kept out of it, and who it is usually for. */
data class ComposeData(
    val input: ComposeInput,
    val sensitive: Sensitive,
    val customerName: String = "",
    val customerMobile: String = "",
    val wholesalerName: String = "",
    val wholesalerNumber: String = "",
)

/** Loads what the composer needs, the same for the phone and the laptop. */
class ComposeService(private val db: AppDatabase, private val orders: OrderService, private val ownerMobile: () -> String) {
    private suspend fun text(key: String) = db.appTextDao().get(key)?.value

    private suspend fun base() = ComposeInput(
        custom = MessageKind.entries.mapNotNull { k -> text(k.key)?.takeIf { it.isNotBlank() }?.let { k.key to it } }.toMap(),
        template = CustomerMessage.normalize(text(AppText.TEMPLATE)), terms = text(AppText.TERMS).orEmpty(), ownerMobile = ownerMobile().trim(),
    )

    private suspend fun contacts() = db.wholesalerDao().getAll().map { WholesalerContact(it.name, it.whatsappNumber) }

    /**
     * The sarees to write about, in the order asked. [colors] limits the colors offered (null offers all of them);
     * [photoColor] is the color written on a single photo.
     */
    suspend fun sarees(ids: List<Long>, colors: Set<String>? = null, photoColor: String = ""): ComposeData {
        // A saree of an archived wholesaler is not offered to anyone; messages about its orders go through [order].
        val found = ids.mapNotNull { db.sareeDao().get(it) }.filter { db.sareeDao().isListed(it.id) }
        val list = found.map { s ->
            val all = db.sareeColorDao().get(s.id).map { it.colorName }.distinct()
            ShareSaree(s.name, s.code, s.notes, if (colors == null) all else all.filter { it in colors }, s.sellingPrice, s.wholesalePrice, photoColor)
        }
        val wholesaler = found.firstOrNull()?.let { db.wholesalerDao().get(it.wholesalerId) }
        return ComposeData(
            base().copy(sarees = list),
            Sensitive(
                contacts(), found.map { it.wholesalePrice }.toSet(), found.map { it.margin }.toSet(), found.map { it.sellingPrice }.toSet(),
                listOf(ownerMobile(), text(AppText.SHOP_PHONE).orEmpty()),
            ),
            wholesalerName = wholesaler?.name.orEmpty(), wholesalerNumber = wholesaler?.whatsappNumber.orEmpty(),
        )
    }

    /** The order row, for the courier, tracking number and expected date of a shipment message. */
    suspend fun shipped(id: Long): SareeOrder? = orders.full(id)?.order

    /** [paymentId] is the payment or refund a receipt or confirmation is about. */
    suspend fun order(id: Long, paymentId: Long = 0): ComposeData? {
        val d = orders.full(id) ?: return null
        val o = d.order
        val rows = d.items.mapNotNull { r ->
            val s = r.saree ?: return@mapNotNull null
            ShareLine(
                s.name, s.code, r.item.colorName, r.item.quantity, r.item.unitPrice, r.item.unitWholesalePrice,
                db.sareeColorDao().get(s.id).map { it.colorName }.distinct(), s.notes,
            )
        }
        // An order saved without lines still shows its saree.
        val lines = rows.ifEmpty {
            listOfNotNull(db.sareeDao().get(o.sareeId)?.let { s -> ShareLine(s.name, s.code, o.colorName, 1, o.sellingPrice, o.wholesalePrice, emptyList(), s.notes) })
        }
        val money = orders.orderMoney(o.id)
        val margins = lines.map { it.unitPrice - it.unitWholesalePrice }.toSet()
        val share = ShareOrder(
            o.id, d.customer?.name.orEmpty(), o.delivery(d.customer), lines, o.sellingPrice, d.received,
            o.sentToWholesalerAt?.let { com.saayu.collection.domain.DisplayDate.day(it) },
            o.issueNote, o.cancelReason, money.advance, money.credit, o.splitFromOrderId,
            // Only money really received from or returned to this customer on this order.
            db.paymentDao().forOrder(o.id).firstOrNull { it.id == paymentId && it.direction == PaymentDirection.IN && it.kind != PaymentKind.TRANSFER }?.let { p ->
                SharePayment(kotlin.math.abs(p.amount), when (p.method) { PayMethod.UPI -> "UPI"; PayMethod.CASH -> "cash"; PayMethod.BANK_TRANSFER -> "bank transfer"; null -> "" }, com.saayu.collection.domain.DisplayDate.day(p.paidAt), p.kind == PaymentKind.REFUND)
            },
            discount = d.items.sumOf { it.item.discount },
            nextStep = com.saayu.collection.domain.OrderRules.nextStep(o, d.received, d.paidOut),
        )
        val balance = (o.sellingPrice - d.received).coerceAtLeast(0)
        return ComposeData(
            base().copy(order = share, invoice = ShareInvoice(Invoice.number(o.id), Invoice.SHOP_NAME, o.sellingPrice, balance)),
            Sensitive(
                contacts(), lines.map { it.unitWholesalePrice }.toSet() + o.wholesalePrice, margins, lines.map { it.unitPrice }.toSet() + o.sellingPrice,
                listOf(ownerMobile(), text(AppText.SHOP_PHONE).orEmpty(), d.customer?.mobile.orEmpty(), share.delivery.mobile),
            ),
            d.customer?.name.orEmpty(), d.customer?.mobile.orEmpty(), d.wholesaler?.name.orEmpty(), d.wholesaler?.whatsappNumber.orEmpty(),
        )
    }
}
