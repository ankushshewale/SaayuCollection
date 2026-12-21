package com.saayu.collection.ui.sarees

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.domain.CardFields
import com.saayu.collection.ui.theme.Muted

/** Check boxes for the details printed on a shared card. The customer's details are offered only when [showCustomer]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardFieldsPicker(fields: CardFields, showCustomer: Boolean, onChange: (CardFields) -> Unit, modifier: Modifier = Modifier, deliveryOnly: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (deliveryOnly) "Delivery details to show in the message" else "Show on the card", color = Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!deliveryOnly) {
                FieldBox("Name", fields.name) { onChange(fields.copy(name = it)) }
                FieldBox("Code", fields.code) { onChange(fields.copy(code = it)) }
                FieldBox("Color", fields.color) { onChange(fields.copy(color = it)) }
            }
            if (showCustomer) {
                if (!deliveryOnly) {
                    FieldBox("Price", fields.price) { onChange(fields.copy(price = it)) }
                    FieldBox("Quantity", fields.quantity) { onChange(fields.copy(quantity = it)) }
                }
                FieldBox("Receiver name", fields.customerName) { onChange(fields.copy(customerName = it)) }
                FieldBox("Mobile", fields.contact) { onChange(fields.copy(contact = it)) }
                FieldBox("Address", fields.address) { onChange(fields.copy(address = it)) }
                FieldBox("Taluka", fields.taluka) { onChange(fields.copy(taluka = it)) }
                FieldBox("District", fields.district) { onChange(fields.copy(district = it)) }
                FieldBox("State", fields.state) { onChange(fields.copy(state = it)) }
                FieldBox("Pin code", fields.pincode) { onChange(fields.copy(pincode = it)) }
            }
        }
    }
}

@Composable
private fun FieldBox(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.clickable { onChange(!checked) }.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 14.sp)
    }
}
