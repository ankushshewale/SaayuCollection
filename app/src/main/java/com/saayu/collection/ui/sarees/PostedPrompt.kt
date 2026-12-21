package com.saayu.collection.ui.sarees

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.SaayuApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * WhatsApp cannot tell us whether a Status was posted, so after Share to Status opens WhatsApp the app asks
 * when the person comes back. Yes writes the posted log (and moves "Not posted yet" sarees to Available).
 */
object PostedPrompt {
    val pending = MutableStateFlow<Set<Long>>(emptySet())

    /** Call just before opening WhatsApp for these sarees. */
    fun expect(ids: Set<Long>) {
        pending.value = ids
    }
}

/** Put once at the root of the app. Shows the question only after the app was left and is back. */
@Composable
fun PostedPromptHost() {
    val context = LocalContext.current
    val service = (context.applicationContext as SaayuApp).container.sareeService
    val pending by PostedPrompt.pending.collectAsStateWithLifecycle()
    var left by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && PostedPrompt.pending.value.isNotEmpty()) left = true
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(pending) { if (pending.isEmpty()) left = false }
    if (pending.isNotEmpty() && left) {
        val many = pending.size > 1
        AlertDialog(
            onDismissRequest = { PostedPrompt.pending.value = emptySet() },
            title = { Text(if (many) "Did you post these ${pending.size} sarees?" else "Did you post it to Status?") },
            text = { Text("The app keeps a log of when each saree was posted. Choose Yes only if you really posted.") },
            confirmButton = {
                TextButton(onClick = {
                    val ids = pending
                    PostedPrompt.pending.value = emptySet()
                    scope.launch {
                        service.logPosted(ids)
                        Toast.makeText(context, "Saved in the posted log", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Yes, posted") }
            },
            dismissButton = { TextButton(onClick = { PostedPrompt.pending.value = emptySet() }) { Text("Not posted") } },
        )
    }
}
