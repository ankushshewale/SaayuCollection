package com.saayu.collection.ui.customers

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
import androidx.compose.material3.Button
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

    fun paste(p: com.saayu.collection.domain.PastedCustomer) {
        val f = _form.value
        _form.value = f.copy(
            receiverName = p.name.ifBlank { f.receiverName }, receiverMobile = p.mobile.ifBlank { f.receiverMobile }, address = p.address.ifBlank { f.address },
            taluka = p.taluka.ifBlank { f.taluka }, district = p.district.ifBlank { f.district }, state = p.state.ifBlank { f.state },
            pincode = p.pincode.ifBlank { f.pincode },
        )
        _error.value = null
    }

    fun save(onDone: () -> Unit) {
        val a = _form.value.let {
            it.copy(
                label = it.label.trim(), receiverName = it.receiverName.trim(), receiverMobile = it.receiverMobile.trim(), address = it.address.trim(),
                city = it.city.trim(), pincode = it.pincode.trim(), taluka = it.taluka.trim(), district = it.district.trim(), state = it.state.trim(),
            )
        }
        when {
            a.label.isBlank() -> _error.value = "Type a name for this address, like Home or Office"
            a.text.isBlank() -> _error.value = "Enter the address"
            else -> viewModelScope.launch {
                if (a.isDefault) c.addresses.clearDefault(customerId)
                if (addressId == 0L) c.addresses.insert(a) else c.addresses.update(a)
                onDone()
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
    Scaffold(
        topBar = { BackTopBar(if (addressId == 0L) "New address" else "Edit address", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(onClick = { vm.save(onBack) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Save address", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PasteDetailsButton { vm.paste(it) }
            Field("Name of this address", form.label, { v -> vm.change { it.copy(label = v) } }, supportingText = "For example Home, Office, Mother's house")
            Field("Receiver name", form.receiverName, { v -> vm.change { it.copy(receiverName = v) } }, supportingText = "Who receives the parcel. The courier and wholesaler see this.")
            Field("Receiver mobile", form.receiverMobile, { v -> vm.change { it.copy(receiverMobile = digitsOnly(v)) } }, keyboardType = KeyboardType.Phone)
            Field("Address", form.address, { v -> vm.change { it.copy(address = v) } }, singleLine = false, minLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field("City / Village", form.city, { v -> vm.change { it.copy(city = v) } }, Modifier.weight(1f))
                Field("Taluka", form.taluka, { v -> vm.change { it.copy(taluka = v) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
}
