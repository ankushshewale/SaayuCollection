package com.saayu.collection.ui.share

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.ComposeData
import com.saayu.collection.data.Shipment
import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.share.ComposeKind
import com.saayu.collection.domain.share.ShareShipment
import com.saayu.collection.ui.orders.CardLayoutChoice
import com.saayu.collection.ui.orders.OrderDetail
import com.saayu.collection.ui.orders.buildOrderCards
import com.saayu.collection.ui.orders.openWhatsApp
import com.saayu.collection.ui.orders.orderLinePhotos
import com.saayu.collection.ui.sarees.withLogo
import com.saayu.collection.data.LogoStamp
import com.saayu.collection.ui.sarees.CardStyle
import com.saayu.collection.ui.sarees.GROUP_CARD_LINES
import com.saayu.collection.ui.sarees.copyMessage
import com.saayu.collection.ui.sarees.deliveryText
import com.saayu.collection.ui.sarees.shareCardsToWhatsApp
import com.saayu.collection.ui.shipping.Message
import com.saayu.collection.ui.theme.Muted
import java.io.File

/** The order's message data; [changes] is anything that changes when the order does. */
@Composable
fun rememberOrderData(orderId: Long, changes: Any?, paymentId: Long = 0): ComposeData? {
    val container = (LocalContext.current.applicationContext as SaayuApp).container
    val data by produceState<ComposeData?>(null, orderId, changes) { value = container.composeService.order(orderId, paymentId) }
    return data
}

/** The label cards of an order, one a line or grouped for the wholesaler, as pictures of a composer. */
@Composable
fun orderCardImages(context: Context, detail: OrderDetail, data: ComposeData, style: CardStyle, grouped: Boolean): ComposerImages {
    val c = (context.applicationContext as SaayuApp).container
    val group = grouped && style == CardStyle.WHOLESALER && detail.items.size >= 2
    val lines = data.input.order?.lines.orEmpty()
    val photos by produceState(emptyList<File>(), detail) { value = orderLinePhotos(c, detail).filterNotNull().distinct() }
    return ComposerImages(
        logo = LogoTargets(photos.map { LogoItem(it.path, it) }, if (group) LogoKind.TILE else LogoKind.PHOTO),
        key = Triple(detail, style, group),
        build = { fields, logo, folder -> buildOrderCards(c, context, detail, style, fields, group, folder, logo) },
        labels = true, orderLabels = true,
        labelStrings = { f ->
            val d = data.input.order?.delivery
            val named = lines.flatMap { l -> listOfNotNull(l.name.takeIf { f.name }, l.code.takeIf { f.code }, l.color.takeIf { f.color }) }
            named + if (d == null) emptyList() else deliveryText(f, d.name, d.mobile, d.street, d.taluka, d.district, d.state, d.pincode)
        },
        note = if (group) "Group card: up to $GROUP_CARD_LINES sarees on each, numbered as in the message." else "",
        warning = missingPhotos(detail).takeIf { it.isNotEmpty() }?.let {
            "Photo not available for: ${it.joinToString(", ")}. The card shows an empty box. " +
                "Use \u201CChoose photo\u201D on the order to fix it, or send without it."
        }.orEmpty(),
        count = if (group) (detail.items.size + GROUP_CARD_LINES - 1) / GROUP_CARD_LINES else detail.items.size,
    )
}

/** The lines whose ordered color has no photo of its own. */
private fun missingPhotos(d: OrderDetail) = d.items.filter { it.item.photoPath.isBlank() && (it.item.colorName.isNotBlank() || it.cover == null) }
    .map { r -> listOfNotNull(r.saree?.name, r.item.colorName.ifBlank { null }?.let { "($it)" }).joinToString(" ") }

private fun to(name: String, number: String) =
    if (number.isBlank()) "No WhatsApp number saved. You choose the chat." else "To $name \u00B7 $number"

/**
 * The composer for a message about one order. [cards] adds the label cards (they need [detail]); [shipment] is the
 * shipment being told again, which may take its parcel photo along.
 */
@Composable
fun OrderComposer(
    orderId: Long, kind: ComposeKind, onDismiss: () -> Unit,
    detail: OrderDetail? = null, cards: Boolean = false, shipment: Shipment? = null, parcelFile: ((String) -> File)? = null,
    paymentId: Long = 0,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as SaayuApp).container
    val loaded = rememberOrderData(orderId, detail ?: shipment, paymentId)
    val data = loaded?.let { d ->
        if (shipment == null) d else d.copy(input = d.input.copy(shipment = ShareShipment(shipment.courier, shipment.docket, shipment.expected)))
    }
    val state = rememberComposerState(kind.audiences.first())
    val wholesaler = kind.audiences.first() == com.saayu.collection.domain.share.Audience.WHOLESALER
    val number = data?.let { if (wholesaler) it.wholesalerNumber else it.customerMobile }.orEmpty()
    val name = data?.let { if (wholesaler) it.wholesalerName else it.customerName }.orEmpty()
    var grouped by remember { mutableStateOf(container.settings.groupWholesalerCards) }
    var withPhoto by remember { mutableStateOf(false) }
    val style = if (wholesaler) CardStyle.WHOLESALER else CardStyle.CUSTOMER
    val parcel = shipment?.photos?.firstOrNull()?.let { p -> parcelFile?.invoke(p.filePath) }

    val images = when {
        cards && detail != null && data != null -> orderCardImages(context, detail, data, style, grouped)
        withPhoto && parcel != null -> ComposerImages(
            key = parcel, build = { _, logo, folder -> withLogo(context, listOf(parcel), logo, folder, parcel = true) }, requireLabel = false, count = 1,
            logo = LogoTargets(listOf(LogoItem(parcel.path, parcel) { LogoStamp(context).parcel(parcel, it, parcel.path, most = 1280) }), LogoKind.PARCEL),
        )
        else -> null
    }
    val spec = ComposerSpec(
        kind = kind,
        title = title(kind, cards),
        to = if (data == null) "" else to(name, number),
        data = data,
        images = images,
        onPrimary = { text, files ->
            when {
                cards -> shareCardsToWhatsApp(
                    context, files, text, number,
                    if (wholesaler) "Message copied. Paste it as the caption" else "Message copied. Paste it in the chat if it does not appear",
                )
                files.isNotEmpty() -> {
                    // WhatsApp may drop the caption of a photo, so the text is copied too.
                    copyMessage(context, text)
                    openWhatsApp(context, number, text, files.first(), "image/*")
                }
                else -> openWhatsApp(context, number, text)
            }
        },
    )
    ComposerDialog(state, spec, onDismiss) {
        if (cards && wholesaler && detail != null && detail.items.size >= 2) {
            CardLayoutChoice(detail.items.size, grouped) { grouped = it; container.settings.groupWholesalerCards = it }
        }
        if (shipment != null) {
            val has = parcel != null
            Row(Modifier.fillMaxWidth().clickable(enabled = has) { withPhoto = !withPhoto }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = withPhoto, onCheckedChange = { withPhoto = it }, enabled = has)
                Text("Include parcel photo")
            }
            if (withPhoto) Message("warn", "The label may show your supplier's name, phone or a handwritten amount. The customer will see them.")
            else Text("Photo is off. Only the text is shared.", color = Muted, fontSize = 13.sp)
        }
    }
}

private fun title(kind: ComposeKind, cards: Boolean): String = when (kind) {
    ComposeKind.ORDER_CARDS -> "Order cards for the customer"
    ComposeKind.ORDER_DETAILS -> "Details and terms for the customer"
    ComposeKind.WHOLESALER_REMINDER -> if (cards) "Order cards for the supplier" else "Reminder for the supplier"
    ComposeKind.WHOLESALER_ORDER -> "Send to supplier"
    ComposeKind.PAYMENT_REMINDER -> "Payment reminder"
    ComposeKind.CLAIM -> "Claim to the supplier"
    ComposeKind.CANCEL_CUSTOMER -> "Tell the customer"
    ComposeKind.CANCEL_WHOLESALER -> "Tell the supplier"
    ComposeKind.SHIPPED -> "Reshare tracking"
    ComposeKind.PAYMENT_RECEIPT -> "Payment receipt"
    ComposeKind.DELIVERED_THANKS -> "Send a thank-you?"
    ComposeKind.REFUND_CONFIRMATION -> "Refund confirmation"
    ComposeKind.ADVANCE_HELD -> "Amount held for a future order"
    else -> "Message"
}
