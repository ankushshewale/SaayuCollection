package com.saayu.collection.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** Picks which of the saree's photos one order line shows. Nothing else about the order changes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinePhotoSheet(sareeId: Long, color: String, current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val container = (LocalContext.current.applicationContext as SaayuApp).container
    val tiles by produceState<List<Pair<String, String>>?>(null, sareeId) {
        val colors = container.sareeColors.get(sareeId)
        value = container.sareePhotos.get(sareeId).map { p ->
            p.filePath to colors.filter { it.photoPath == p.filePath }.map { it.colorName }.distinct().joinToString(", ")
        }
    }
    var picked by remember { mutableStateOf(current) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Photo for this item", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                (if (color.isBlank()) "" else "Ordered color: $color. ") + "Only the photo on this order line changes.",
                color = Muted, fontSize = 13.sp,
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tiles?.isEmpty() == true) Text("This saree has no photo. Add one in the Catalogue first.", color = Muted)
                tiles.orEmpty().chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (path, names) ->
                            Column(Modifier.weight(1f).clickable(role = Role.RadioButton, onClickLabel = "Pick this photo") { picked = path }) {
                                PhotoImage(
                                    path, Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(10.dp))
                                        .border(BorderStroke(if (path == picked) 4.dp else 1.dp, if (path == picked) Plum else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(10.dp)),
                                    maxSide = 600, contentScale = ContentScale.Fit,
                                )
                                Text(
                                    listOfNotNull("Selected".takeIf { path == picked }, names.ifBlank { "No color name" }).joinToString(" \u00B7 "),
                                    color = Muted, fontSize = 12.sp,
                                )
                            }
                        }
                        if (row.size == 1) Column(Modifier.weight(1f)) {}
                    }
                }
            }
            Button(
                onClick = { onSave(picked) }, enabled = picked != current && tiles?.any { it.first == picked } == true,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel") }
        }
    }
}
