package com.saayu.collection.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.domain.CardFields
import com.saayu.collection.ui.sarees.CardFieldsPicker

/** The remembered choice of card details for one kind of order card (for example "order_customer"). */
@Composable
fun rememberCardFields(key: String, default: CardFields): Pair<CardFields, (CardFields) -> Unit> {
    val settings = (LocalContext.current.applicationContext as SaayuApp).container.settings
    var fields by remember(key) { mutableStateOf(settings.cardFields(key, default)) }
    return fields to { f: CardFields -> fields = f; settings.setCardFields(key, f) }
}

/** Asks which details to print on the order cards, then sends them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderCardsSheet(title: String, key: String, default: CardFields, buttonText: String, onSend: (CardFields) -> Unit, onDismiss: () -> Unit, messageOnly: Boolean = false, groupableLines: Int = 0) {
    val (fields, setFields) = rememberCardFields(key, default)
    var error by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            CardFieldsPicker(fields, showCustomer = true, onChange = { setFields(it); error = false }, deliveryOnly = messageOnly)
            if (groupableLines >= 2) {
                val settings = (LocalContext.current.applicationContext as SaayuApp).container.settings
                var grouped by remember { mutableStateOf(settings.groupWholesalerCards) }
                CardLayoutChoice(groupableLines, grouped) { grouped = it; settings.groupWholesalerCards = it }
            }
            if (error) Text("Tick at least one detail", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            Button(
                onClick = { if (messageOnly || fields.any) onSend(fields) else error = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(buttonText, fontWeight = FontWeight.SemiBold) }
        }
    }
}
