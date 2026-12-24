package com.saayu.collection.ui.cart

import com.saayu.collection.ui.stayAboveKeyboard
import com.saayu.collection.ui.SectionTitle
import com.saayu.collection.ui.FillFromRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.data.AddressDraft
import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerDraft
import com.saayu.collection.domain.ContactParsing
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.rememberStillSheetScroll
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** A round badge with the first letters of a customer's name. */
@Composable
internal fun Initials(name: String) {
    Box(Modifier.size(40.dp).background(Blush, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
            color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        )
    }
}

/** Checkout's customer picker and new-customer form, in a sheet from the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomerSheet(customers: List<Customer>, onDismiss: () -> Unit, onPick: (Customer) -> Unit, onCreate: (CustomerDraft) -> Unit) {
    var adding by remember { mutableStateOf(customers.isEmpty()) }
    var query by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var address by remember { mutableStateOf(AddressDraft()) }
    var review by remember { mutableStateOf<com.saayu.collection.domain.PasteReview?>(null) }
    fun pasteValues() = com.saayu.collection.domain.PastedCustomer(
        name = name, mobile = mobile, address = address.address, city = address.city,
        taluka = address.taluka, district = address.district, state = address.state, pincode = address.pincode,
    )
    fun applyPaste(p: com.saayu.collection.domain.PastedCustomer) {
        name = p.name
        mobile = p.mobile
        address = address.copy(address = p.address, city = p.city, taluka = p.taluka, district = p.district, state = p.state, pincode = p.pincode)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            (if (adding) Modifier.fillMaxHeight(0.95f) else Modifier)
                .navigationBarsPadding().imePadding().padding(horizontal = 20.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!adding) {
                Text("Choose customer", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                OutlinedTextField(
                    query, { query = it }, placeholder = { Text("Search name or number") }, singleLine = true,
                    shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth().stayAboveKeyboard(),
                )
                val typed = query.trim()
                val found = customers.filter { it.name.contains(typed, true) || it.mobile.contains(typed) }
                LazyColumn(Modifier.weight(1f, fill = false).nestedScroll(rememberStillSheetScroll())) {
                    items(found, key = { it.id }) { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Initials(c.name)
                            Column {
                                Text(c.name, fontWeight = FontWeight.SemiBold)
                                val sub = listOf(c.mobile, c.city).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
                                if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 13.sp)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                if (found.isEmpty()) {
                    Text("No customer called \"$typed\"", color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
                    Button(
                        onClick = {
                            // What was searched for is already filled in: a number as the mobile, anything else as the name.
                            if (typed.all { it.isDigit() }) mobile = typed else name = typed
                            adding = true
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("+ New customer \"$typed\"", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                } else {
                    OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("+ New customer", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                val number = ContactParsing.normalizeMobile(mobile)
                val owner = if (number.isEmpty()) null else customers.firstOrNull { it.mobile == number }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("New customer", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    if (customers.isNotEmpty()) TextButton(onClick = { adding = false }) { Text("Back to list") }
                }
                Column(
                    Modifier.weight(1f).nestedScroll(rememberStillSheetScroll()).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FillFromRow(
                        onContact = { info, picked ->
                            name = info.name
                            mobile = picked
                            address = address.copy(
                                address = info.address.ifBlank { address.address }, city = info.city.ifBlank { address.city },
                                pincode = info.pincode.ifBlank { address.pincode },
                            )
                        },
                        onPaste = { p ->
                            val read = com.saayu.collection.domain.CustomerPaste.review(pasteValues(), p)
                            applyPaste(read.values)
                            review = read
                        },
                    )
                    com.saayu.collection.ui.customers.PasteReviewPanel(review, pasteValues(), ::applyPaste) { review = it }
                    SectionTitle("Person")
                    Field("Name", name, { name = it })
                    Field("Mobile", mobile, { mobile = digitsOnly(it) }, keyboardType = KeyboardType.Phone)
                    if (owner != null) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("${owner.name} already has this number", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Use ${owner.name}", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onPick(owner) }.padding(vertical = 6.dp))
                            }
                        }
                    }
                    SectionTitle("Address")
                    Field("Name of this address", address.label, { address = address.copy(label = it) }, supportingText = "For example Home or Office. Empty means Home.")
                    Field("Address", address.address, { address = address.copy(address = it) }, singleLine = false, minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("City / Village", address.city, { address = address.copy(city = it) }, Modifier.weight(1f))
                        Field("Taluka", address.taluka, { address = address.copy(taluka = it) }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("District", address.district, { address = address.copy(district = it) }, Modifier.weight(1f))
                        Field("State", address.state, { address = address.copy(state = it) }, Modifier.weight(1f))
                    }
                    Field("Pincode", address.pincode, { address = address.copy(pincode = digitsOnly(it)) }, keyboardType = KeyboardType.Number)
                }
                Button(
                    enabled = name.isNotBlank() && owner == null,
                    onClick = { onCreate(CustomerDraft(name = name, mobile = mobile, firstAddress = address)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Save customer", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
