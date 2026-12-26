package com.saayu.collection.ui.orders

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.AppText
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.delivery
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceLine
import com.saayu.collection.domain.InvoicePayment
import com.saayu.collection.domain.InvoiceStyle
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InvoiceViewModel(private val c: AppContainer, private val orderId: Long) : ViewModel() {
    private val detail = OrderDetailViewModel(c, orderId).detail
    private val _style = MutableStateFlow(InvoiceStyle.SIMPLE)
    val style: StateFlow<InvoiceStyle> = _style.asStateFlow()
    fun setStyle(s: InvoiceStyle) {
        _style.value = s
    }

    val shopPhone: StateFlow<String> = c.appTexts.observe(AppText.SHOP_PHONE).map { it?.value.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val shopAddress: StateFlow<String> = c.appTexts.observe(AppText.SHOP_ADDRESS).map { it?.value.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val invoice: StateFlow<InvoiceData?> = combine(detail, shopPhone, shopAddress) { d, phone, address ->
        d?.let { build(it, phone, address) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val customerMobile: String get() = detail.value?.customer?.mobile.orEmpty()

    fun saveShop(phone: String, address: String) {
        viewModelScope.launch {
            c.appTexts.put(AppText(AppText.SHOP_PHONE, phone.trim()))
            c.appTexts.put(AppText(AppText.SHOP_ADDRESS, address.trim()))
        }
    }

    private fun build(d: OrderDetail, phone: String, address: String): InvoiceData {
        val cu = d.customer
        return InvoiceData(
            number = Invoice.number(d.order.id),
            date = formatDay(d.order.orderedAt),
            shopName = Invoice.SHOP_NAME,
            shopPhone = phone,
            shopAddress = address,
            customerName = cu?.name.orEmpty(),
            customerMobile = cu?.mobile.orEmpty(),
            customerAddress = d.order.delivery(cu).address,
            lines = d.items.map { InvoiceLine(it.saree?.name.orEmpty(), it.saree?.code.orEmpty(), it.item.colorName, it.item.quantity, it.item.unitPrice) },
            discount = d.items.sumOf { it.item.discount },
            payments = d.payments.filter { it.direction == PaymentDirection.IN }.map {
                InvoicePayment(formatDay(it.paidAt), when (it.kind) {
                    com.saayu.collection.data.PaymentKind.CASH -> methodName(it.method)
                    com.saayu.collection.data.PaymentKind.REFUND -> "Refund"
                    com.saayu.collection.data.PaymentKind.TRANSFER -> if (it.amount > 0) "From advance" else "Moved to order #${it.linkedOrderId}"
                }, it.amount)
            // Money kept for a later order is not part of what this invoice is paid with.
            } + listOfNotNull(InvoicePayment(formatDay(System.currentTimeMillis()), "Kept for a later order", -d.held).takeIf { d.held > 0 }),
        )
    }

    private fun methodName(m: PayMethod) = when (m) {
        PayMethod.UPI -> "UPI"
        PayMethod.CASH -> "Cash"
        PayMethod.BANK_TRANSFER -> "Bank transfer"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvoiceScreen(orderId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "invoice-$orderId") { InvoiceViewModel(it, orderId) }
    val data by vm.invoice.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val phone by vm.shopPhone.collectAsStateWithLifecycle()
    val address by vm.shopAddress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editShop by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf(false) }
    val invoice = data
    if (composing && invoice != null) InvoiceComposer(orderId, invoice, style, vm.customerMobile, onDismiss = { composing = false })

    Scaffold(
        topBar = { BackTopBar("Invoice", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(
                    enabled = data != null,
                    onClick = { composing = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("Send invoice to customer", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InvoiceStyle.entries.forEach { s -> FilterChip(style == s, { vm.setStyle(s) }, { Text(s.label) }) }
            }
            Text(
                if (style == InvoiceStyle.SIMPLE) "Sent as an image. Shows totals only." else "Sent as a PDF. Shows the item table and each payment.",
                color = Muted, fontSize = 13.sp,
            )
            val d = data
            if (d == null) {
                Box(Modifier.fillMaxWidth().padding(24.dp)) { Text("Order not found", color = Muted) }
            } else {
                val bitmap = remember(d, style) { InvoiceRenderer.bitmap(context, d, style) }
                Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), color = androidx.compose.ui.graphics.Color.White) {
                    Image(bitmap.asImageBitmap(), "Invoice preview", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                }
                Text(
                    "Shop: " + listOf(phone, address).filter { it.isNotBlank() }.joinToString(" \u00B7 ").ifBlank { "no phone or address added" },
                    color = Muted, fontSize = 13.sp,
                )
                TextButton(onClick = { editShop = true }) { Text("Edit shop details") }
            }
        }
    }

    if (editShop) {
        var p by remember { mutableStateOf(phone) }
        var a by remember { mutableStateOf(address) }
        AlertDialog(
            onDismissRequest = { editShop = false },
            title = { Text("Shop details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Phone", p, { p = it }, keyboardType = KeyboardType.Phone)
                    Field("Address", a, { a = it }, singleLine = false, minLines = 2)
                }
            },
            confirmButton = { TextButton(onClick = { vm.saveShop(p, a); editShop = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editShop = false }) { Text("Cancel") } },
        )
    }
}

/** The invoice with its message, on one sheet. The preview is a picture; the classic invoice is sent as a PDF. */
@Composable
private fun InvoiceComposer(orderId: Long, d: InvoiceData, style: InvoiceStyle, mobile: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val loaded = com.saayu.collection.ui.share.rememberOrderData(orderId, d)
    val data = loaded?.let { it.copy(input = it.input.copy(invoice = com.saayu.collection.domain.share.ShareInvoice(d.number, d.shopName, d.total, d.balance))) }
    val state = com.saayu.collection.ui.share.rememberComposerState(com.saayu.collection.domain.share.Audience.CUSTOMER)
    val spec = com.saayu.collection.ui.share.ComposerSpec(
        kind = com.saayu.collection.domain.share.ComposeKind.INVOICE,
        title = "Send invoice",
        to = if (mobile.isBlank()) "No WhatsApp number saved. You choose the chat." else "To ${d.customerName} \u00B7 $mobile",
        data = data,
        images = com.saayu.collection.ui.share.ComposerImages(
            key = d to style,
            build = { _, logo, folder ->
                if (folder == "label_preview") {
                    val dir = java.io.File(context.cacheDir, folder).apply { mkdirs() }
                    val file = java.io.File(dir, "invoice.png")
                    java.io.FileOutputStream(file).use { InvoiceRenderer.bitmap(context, d, style, com.saayu.collection.data.LogoStamp(context), logo).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    listOf(file)
                } else listOf(InvoiceRenderer.export(context, d, style, logo).first)
            },
            logo = com.saayu.collection.ui.share.LogoTargets(
                listOf(com.saayu.collection.ui.share.LogoItem(InvoiceRenderer.LOGO_KEY, null) { InvoiceRenderer.bitmap(context, d, style, com.saayu.collection.data.LogoStamp(context), it) }),
                com.saayu.collection.ui.share.LogoKind.HEADER,
            ),
            requireLabel = false,
            note = if (style == InvoiceStyle.SIMPLE) "Sent as an image." else "Sent as a PDF.",
            count = 1,
        ),
        onPrimary = { text, files ->
            files.firstOrNull()?.let { openWhatsApp(context, mobile, text, it, if (it.extension == "pdf") "application/pdf" else "image/png") }
        },
    )
    com.saayu.collection.ui.share.ComposerDialog(state, spec, onDismiss)
}
