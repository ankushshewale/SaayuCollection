package com.saayu.collection.ui.wholesalers

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.WholesalerResult
import com.saayu.collection.ui.ConfirmSheet
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.FormSheet
import kotlinx.coroutines.launch

/** Asks, then brings an archived wholesaler back. If an active one has its name, asks for another. */
@Composable
fun ReactivateSheet(id: Long, name: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as SaayuApp).container
    val scope = rememberCoroutineScope()
    val sarees by produceState<Int?>(null, id) { value = container.sarees.getAll(id).size }
    var takenBy by rememberSaveable { mutableStateOf("") }
    var newName by rememberSaveable { mutableStateOf(name) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun go(rename: String?) {
        if (busy) return
        busy = true
        scope.launch {
            when (val r = container.wholesalerService.reactivate(id, rename)) {
                is WholesalerResult.Saved -> {
                    Toast.makeText(context, "Wholesaler reactivated", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
                is WholesalerResult.NameTaken -> {
                    takenBy = r.name
                    error = "A wholesaler called ${r.name} already exists"
                }
                is WholesalerResult.Invalid -> {
                    error = r.message
                    if (takenBy.isEmpty()) {
                        Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
                is WholesalerResult.NameArchived -> Unit
            }
            busy = false
        }
    }

    if (takenBy.isEmpty()) {
        ConfirmSheet(
            "Reactivate $name?",
            "Its ${sarees ?: ""} sarees go back into the Catalogue and new orders. Orders, payments and credit stay as they are.",
            onDismiss = onDismiss,
            confirm = "Reactivate",
            onConfirm = { go(null) },
        )
    } else {
        FormSheet("Another $takenBy is active", "Rename and reactivate", onButton = { go(newName) }, onDismiss = onDismiss, enabled = !busy) {
            androidx.compose.material3.Text("Give the one coming back a different name. The two are not merged.")
            Field("Wholesaler name", newName, { newName = it; error = "" })
            if (error.isNotEmpty()) androidx.compose.material3.Text(error, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
        }
    }
}
