package com.saayu.collection.ui.shipping

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.Shipment
import com.saayu.collection.data.ShippingResult
import com.saayu.collection.domain.ParcelLabel
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.FormSheet
import com.saayu.collection.ui.orders.openWhatsApp
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.Red
import kotlinx.coroutines.launch

/**
 * On the page of a shipped order: courier and number, the parcel photo, tracking, sharing again, and fixing
 * a mistake. [changes] is anything that changes when the order does, so the card reloads.
 */
@Composable
fun ShipmentCard(orderId: Long, changes: Any, customerMobile: String) {
    val context = LocalContext.current
    val shipping = (context.applicationContext as SaayuApp).container.shipping
    var version by remember { mutableIntStateOf(0) }
    val loaded by produceState<Shipment?>(null, orderId, changes, version) { value = shipping.shipment(orderId) }
    val s = loaded ?: return
    var photo by remember { mutableStateOf<String?>(null) }
    var tracking by remember { mutableStateOf(false) }
    var reshare by remember { mutableStateOf(false) }
    var fixing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<ByteArray?>(null) }
    var removing by remember { mutableStateOf<Long?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) picked = readPickedPhoto(context, uri)
    }

    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Shipment", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.courier, color = Muted, fontSize = 13.sp)
                    Text(s.docket, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                TextButton(onClick = { copy(context, "Tracking number", s.docket) }) { Text("Copy") }
            }
            if (s.photos.isEmpty()) {
                Text("No parcel photo.", color = Muted, fontSize = 13.sp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    s.photos.forEach { p ->
                        val image = rememberParcelImage(p.filePath, 200)
                        val shape = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable(onClickLabel = "View parcel photo") { photo = p.filePath }
                        if (image != null) Image(image, contentDescription = "Parcel photo", contentScale = ContentScale.Crop, modifier = shape)
                        else androidx.compose.foundation.layout.Box(shape)
                    }
                    TextButton(onClick = { photo = s.photos.first().filePath }) { Text("View parcel photo") }
                }
            }
            s.photos.filter { it.id in s.removable }.forEach { p ->
                TextButton(onClick = { removing = p.id }) { Text("Remove the photo added later", color = Red) }
            }
            // A text button keeps a 48dp touch target.
            TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("Add label photo", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            if (s.sameParcel.isNotEmpty()) Message("plain", "Same parcel as order ${s.sameParcel.joinToString(", ") { "#$it" }}.")
            // Side by side, one above the other on a narrow screen or with large text.
            val largeText = LocalDensity.current.fontScale > 1.15f
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = largeText || maxWidth < 280.dp
                val track: @Composable (Modifier) -> Unit = { m ->
                    Button(onClick = { tracking = true }, modifier = m.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Track shipment", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
                val again: @Composable (Modifier) -> Unit = { m ->
                    OutlinedButton(onClick = { reshare = true }, modifier = m.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("Reshare", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { track(Modifier.fillMaxWidth()); again(Modifier.fillMaxWidth()) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { track(Modifier.weight(1f)); again(Modifier.weight(1f)) }
                }
            }
            if (s.canFix) TextButton(onClick = { fixing = true }, modifier = Modifier.fillMaxWidth()) { Text("Correct docket or undo shipped") }
            if (s.history.isNotEmpty()) {
                Text("History", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                s.history.forEach { Text(it, color = Muted, fontSize = 12.sp) }
            }
        }
    }

    photo?.let { PhotoSheet(it) { photo = null } }
    picked?.let { bytes -> AddLabelSheet(orderId, bytes, onDone = { picked = null; version++ }, onDismiss = { picked = null }) }
    removing?.let { id -> RemovePhotoSheet(orderId, id, s.sameParcel, onDone = { removing = null; version++ }, onDismiss = { removing = null }) }
    if (tracking) TrackSheet(s) { tracking = false }
    if (reshare) ReshareSheet(s, customerMobile) { reshare = false }
    if (fixing) FixSheet(orderId, s, onDone = { fixing = false; version++ }, onDismiss = { fixing = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoSheet(path: String, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LabelViewer(path, 420.dp)
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        }
    }
}

@Composable
private fun TrackSheet(s: Shipment, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val url = s.trackingUrl
    FormSheet(
        "Track shipment", if (url == null) "Copy number" else "Copy and open",
        onButton = {
            copy(context, "Tracking number", s.docket)
            if (url != null) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            onDismiss()
        },
        onDismiss = onDismiss,
    ) {
        Text("${s.courier} \u00B7 ${s.docket}", fontWeight = FontWeight.SemiBold)
        when {
            url == null -> Message("plain", "No official tracking page is set up for this courier.")
            s.courier == ParcelLabel.INDIA_POST -> Message("plain", "Opens $url. Paste the number in the tracking box and complete the CAPTCHA.")
            else -> Message("plain", "Opens $url. The number is also copied, in case the site stops reading the link.")
        }
    }
}

@Composable
private fun ReshareSheet(s: Shipment, mobile: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shipping = (context.applicationContext as SaayuApp).container.shipping
    var withPhoto by remember { mutableStateOf(false) }
    FormSheet(
        "Preview before WhatsApp", "Open WhatsApp",
        onButton = {
            val file = s.photos.firstOrNull()?.takeIf { withPhoto }?.let { shipping.store.file(it.filePath) }
            // WhatsApp may drop the caption of a photo, so the text is copied too.
            if (file != null) copy(context, "Message", s.message)
            openWhatsApp(context, mobile, s.message, file, "image/*")
            onDismiss()
        },
        onDismiss = onDismiss,
    ) {
        Text(s.message, modifier = Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFFDCF8C6), RoundedCornerShape(12.dp)).padding(12.dp))
        Row(Modifier.fillMaxWidth().clickable(enabled = s.photos.isNotEmpty()) { withPhoto = !withPhoto }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = withPhoto, onCheckedChange = { withPhoto = it }, enabled = s.photos.isNotEmpty())
            Text("Include parcel photo")
        }
        if (withPhoto) Message("warn", "The label may show your supplier's name, phone or a handwritten amount. The customer will see them.")
        else Text("Photo is off. Only the text is shared.", color = Muted, fontSize = 13.sp)
        Text("You still press Send in WhatsApp.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun FixSheet(orderId: Long, s: Shipment, onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shipping = (context.applicationContext as SaayuApp).container.shipping
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var docket by remember { mutableStateOf(s.docket) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(action: suspend () -> ShippingResult) {
        scope.launch {
            when (val r = action()) {
                is ShippingResult.Ok -> onDone()
                is ShippingResult.Refused -> error = r.message
            }
        }
    }
    FormSheet("Fix a mistake", "Save corrected number", onButton = { run { shipping.correctDocket(orderId, docket, reason, "Phone") } }, onDismiss = onDismiss) {
        Message("warn", "If the customer already has this number they keep it. Nothing is sent to them; you can reshare yourself.")
        Field("Reason (kept in history)", reason, { reason = it; error = null })
        Field("Docket number", docket, { docket = ParcelLabel.clean(it); error = null }, keyboardType = KeyboardType.Ascii)
        error?.let { Text(it, color = Red, fontSize = 13.sp) }
        OutlinedButton(onClick = { run { shipping.undo(orderId, reason, "Phone") } }, modifier = Modifier.fillMaxWidth()) { Text("Undo shipped", color = Red) }
        Text(
            "Undo puts the order back to Paid, waiting to ship and returns the photo to the Shipping Inbox. The shipped and expected dates are cleared and kept in history; shipping again sets new ones." +
                if (s.sameParcel.isNotEmpty()) " This applies to every order in the parcel." else "",
            color = Muted, fontSize = 13.sp,
        )
    }
}
