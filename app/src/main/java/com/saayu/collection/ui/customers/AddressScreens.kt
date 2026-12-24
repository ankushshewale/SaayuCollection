package com.saayu.collection.ui.customers

import androidx.compose.runtime.setValue
import com.saayu.collection.ui.FormSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Muted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AddressEditViewModel(private val c: AppContainer, private val customerId: Long, private val addressId: Long) : ViewModel() {
    private val _form = MutableStateFlow(CustomerAddress(customerId = customerId))
    val form: StateFlow<CustomerAddress> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        viewModelScope.launch {
            if (addressId != 0L) c.addresses.get(addressId)?.let { _form.value = it }
            else c.customers.get(customerId)?.let { cu ->
                // A new address starts with the customer as receiver, and is the default if it is the first.
                val first = c.addresses.listFor(customerId).isEmpty()
                _form.value = _form.value.copy(receiverName = cu.name, receiverMobile = cu.mobile, isDefault = first, label = "")
            }
        }
    }

    fun change(f: (CustomerAddress) -> CustomerAddress) {
        _form.value = f(_form.value)
        _error.value = null
    }

    /** The form as the paste reader sees it: the receiver is the person. */
    fun pasteValues() = _form.value.let {
        com.saayu.collection.domain.PastedCustomer(
            name = it.receiverName, mobile = it.receiverMobile, address = it.address, city = it.city,
            taluka = it.taluka, district = it.district, state = it.state, pincode = it.pincode,
        )
    }

    fun applyPaste(p: com.saayu.collection.domain.PastedCustomer) {
        _form.value = _form.value.copy(
            receiverName = p.name, receiverMobile = p.mobile, address = p.address, city = p.city,
            taluka = p.taluka, district = p.district, state = p.state, pincode = p.pincode,
        )
        _error.value = null
    }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        val draft = com.saayu.collection.data.AddressDraft(f.label, f.receiverName, f.receiverMobile, f.address, f.city, f.pincode, f.taluka, f.district, f.state, f.isDefault)
        viewModelScope.launch {
            when (val r = c.customerService.saveAddress(customerId, addressId, draft)) {
                is com.saayu.collection.data.CustomerResult.Saved -> onDone()
                is com.saayu.collection.data.CustomerResult.Invalid -> _error.value = r.message
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddressEditScreen(customerId: Long, addressId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "address-$customerId-$addressId") { AddressEditViewModel(it, customerId, addressId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var review by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.saayu.collection.domain.PasteReview?>(null) }
    FormSheet(
        title = if (addressId == 0L) "New address" else "Edit address",
        button = "Save address",
        onButton = { vm.save(onBack) },
        onDismiss = onBack,
    ) {
        PasteDetailsButton(label = "Paste details") { p ->
            val read = com.saayu.collection.domain.CustomerPaste.review(vm.pasteValues(), p)
            vm.applyPaste(read.values)
            review = read
        }
        PasteReviewPanel(review, vm.pasteValues(), vm::applyPaste) { review = it }
        Field("Name of this address", form.label, { v -> vm.change { it.copy(label = v) } }, supportingText = "For example Home, Office, Mother's house")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Receiver name", form.receiverName, { v -> vm.change { it.copy(receiverName = v) } }, Modifier.weight(1f))
            Field("Receiver mobile", form.receiverMobile, { v -> vm.change { it.copy(receiverMobile = digitsOnly(v)) } }, Modifier.weight(1f), KeyboardType.Phone)
        }
        Text("The receiver is who gets the parcel. The courier and wholesaler see this.", color = Muted, fontSize = 12.sp)
        Field("Address", form.address, { v -> vm.change { it.copy(address = v) } }, singleLine = false, minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("City / Village", form.city, { v -> vm.change { it.copy(city = v) } }, Modifier.weight(1f))
            Field("Taluka", form.taluka, { v -> vm.change { it.copy(taluka = v) } }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("District", form.district, { v -> vm.change { it.copy(district = v) } }, Modifier.weight(1f))
            Field("State", form.state, { v -> vm.change { it.copy(state = v) } }, Modifier.weight(1f))
        }
        Field("Pincode", form.pincode, { v -> vm.change { it.copy(pincode = digitsOnly(v)) } }, Modifier.fillMaxWidth(), KeyboardType.Number)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = form.isDefault, onCheckedChange = { v -> vm.change { it.copy(isDefault = v) } })
            Text("Use this address first when placing orders")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Text("Changing an address later does not change orders already placed.", color = Muted, fontSize = 12.sp)
    }
}
