package com.saayu.collection.ui.orders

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
import androidx.compose.material3.Button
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
            customerAddress = OrderRules.address(cu?.address.orEmpty(), cu?.city.orEmpty(), cu?.pincode.orEmpty(), cu?.taluka.orEmpty(), cu?.district.orEmpty(), cu?.state.orEmpty()),
            lines = d.items.map { InvoiceLine(it.saree?.name.orEmpty(), it.saree?.code.orEmpty(), it.item.colorName, it.item.quantity, it.item.unitPrice) },
            payments = d.payments.filter { it.direction == PaymentDirection.IN }.map {
                InvoicePayment(formatDay(it.paidAt), methodName(it.method), it.amount)
            },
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

    Scaffold(
        topBar = { BackTopBar("Invoice", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(
                    enabled = data != null,
                    onClick = {
                        val d = data ?: return@Button
                        scope.launch {
                            val (file, mime) = withContext(Dispatchers.IO) { InvoiceRenderer.export(context, d, style) }
                            openWhatsApp(context, vm.customerMobile, Invoice.caption(d), file, mime)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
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
                val bitmap = remember(d, style) { InvoiceRenderer.bitmap(d, style) }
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
