package com.saayu.collection.ui.shipping

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.LabelCheck
import com.saayu.collection.data.ShippingResult
import com.saayu.collection.domain.LabelRegion
import com.saayu.collection.domain.ParcelLabel
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.FormSheet
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Red
import kotlinx.coroutines.launch
import java.io.File

/** The picked photo beside what the order says, before anything is saved. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddLabelSheet(orderId: Long, bytes: ByteArray, onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shipping = (context.applicationContext as SaayuApp).container.shipping
    val scope = rememberCoroutineScope()
    // A throw-away copy to look at; the original bytes are what gets saved.
    val preview = remember(bytes) { File.createTempFile("label-preview", ".img", context.cacheDir).apply { writeBytes(bytes) } }
    DisposableEffect(preview) { onDispose { preview.delete() } }
    var areas by remember(bytes) { mutableStateOf(emptyList<LabelRegion>()) }
    var reading by remember(bytes) { mutableStateOf(true) }
    val check by produceState<LabelCheck?>(null, bytes, areas) {
        reading = true
        value = shipping.checkLabel(orderId, bytes, areas)
        reading = false
    }
    var seen by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var fill by remember { mutableStateOf(false) }
    var courier by remember { mutableStateOf("") }
    var docket by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val c = check
    val ready = c != null && c.blocker == null && !reading && seen && !saving && (!c.mustType || typed.isNotBlank()) &&
        (!fill || (!c.missingCourier || courier.isNotBlank()) && (!c.missingDocket || docket.isNotBlank()))

    FormSheet(
        "Add label photo", if (saving) "Saving\u2026" else "Attach photo",
        onButton = {
            val now = check ?: return@FormSheet
            saving = true
            scope.launch {
                val r = shipping.attachPhoto(
                    orderId, bytes, now.stamp, typed,
                    if (fill && now.missingCourier) courier else "", if (fill && now.missingDocket) docket else "", "Phone", areas,
                )
                saving = false
                when (r) {
                    is ShippingResult.Ok -> onDone()
                    is ShippingResult.Refused -> error = r.message
                }
            }
        },
        onDismiss = onDismiss, enabled = ready,
    ) {
        LabelViewer(preview.absolutePath, 260.dp, reading = reading, onRead = { areas = (areas + it).takeLast(8); error = null })
        if (c == null) {
            Message("plain", "Reading the label on the phone\u2026")
            return@FormSheet
        }
        Line("This order", "${c.courier.ifBlank { "No courier" }} \u00B7 ${c.docket.ifBlank { "No docket" }}")
        val none = c.suggestion.isEmpty() && c.choices.isEmpty()
        Line("On the photo", "${c.readCourier.ifBlank { "Courier not read" }}${if (none) " \u00B7 No number read" else ""}")
        if (c.viewEmpty) Message("warn", "No number found in this view. Zoom closer or type it.")
        // A tap fills the box that is waiting for a number; nothing is chosen for the person.
        val use: ((String) -> Unit)? = when {
            c.blocker != null -> null
            c.mustType -> { v -> typed = v; error = null }
            c.missingDocket && fill -> { v -> docket = v; error = null }
            else -> null
        }
        val order = ParcelLabel.clean(c.docket)
        if (!none) {
            Text(if (c.suggestion.isNotEmpty()) "Barcode and printed number agree" else "Numbers read", color = Muted, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOfNotNull(c.suggestion.takeIf { it.isNotEmpty() }?.let { it to "" }) + c.choices).forEach { (number, source) ->
                    val matches = number == order
                    FilterChip(
                        selected = matches || number == typed || number == docket, onClick = { use?.invoke(number) }, enabled = use != null || matches,
                        label = { Text(listOf(source, number).filter { it.isNotEmpty() }.joinToString(": ") + if (matches) " \u2713 matches" else "") },
                    )
                }
            }
            if (c.blocker == null && c.missingDocket && !fill) Text("Tick the box below to use one of these.", color = Muted, fontSize = 12.sp)
        }
        c.blocker?.let {
            Message("bad", it)
            return@FormSheet
        }
        if (c.orderIds.size > 1) Message("warn", "These orders share the parcel, and all get the photo: ${c.orderIds.joinToString(", ") { "#$it" }}.")
        if (c.mustType) {
            Message("warn", "The reading does not show this order's docket. Look at the photo and type the number printed on it.")
            Field("Docket on the photo", typed, { typed = ParcelLabel.clean(it); error = null }, keyboardType = KeyboardType.Ascii)
        }
        if (c.missingCourier || c.missingDocket) {
            Tick("Also add the missing tracking details to the order", fill) { fill = it }
            if (fill && c.missingCourier) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ParcelLabel.couriers.forEach { name -> FilterChip(selected = courier == name, onClick = { courier = name }, label = { Text(name) }) }
                }
                Field("Courier", courier, { courier = it })
            }
            if (fill && c.missingDocket) {
                Field("Docket number", docket, { docket = ParcelLabel.clean(it); error = null }, keyboardType = KeyboardType.Ascii)
            }
        }
        Tick("I checked the photo: it is this order's label", seen) { seen = it }
        error?.let { Text(it, color = Red, fontSize = 13.sp) }
        Text("Status, dates and payments stay as they are, tracking is never replaced, and nothing is sent.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Tick(text: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = on, onCheckedChange = change)
        Text(text, fontSize = 14.sp)
    }
}

@Composable
fun RemovePhotoSheet(orderId: Long, photoId: Long, sameParcel: List<Long>, onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shipping = (context.applicationContext as SaayuApp).container.shipping
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    FormSheet(
        "Remove this photo?", "Remove photo",
        onButton = {
            scope.launch {
                when (val r = shipping.removeAddedPhoto(orderId, photoId, reason, "Phone")) {
                    is ShippingResult.Ok -> onDone()
                    is ShippingResult.Refused -> error = r.message
                }
            }
        },
        onDismiss = onDismiss,
    ) {
        Message(
            "warn", "The photo added later is deleted from the phone. The order, its tracking and other photos stay." +
                if (sameParcel.isNotEmpty()) " It is also removed from ${sameParcel.joinToString(", ") { "#$it" }}." else "",
        )
        Field("Reason (kept in history)", reason, { reason = it; error = null })
        error?.let { Text(it, color = Red, fontSize = 13.sp) }
    }
}
