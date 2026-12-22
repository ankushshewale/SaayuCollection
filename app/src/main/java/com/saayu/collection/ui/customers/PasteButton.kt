package com.saayu.collection.ui.customers

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.saayu.collection.domain.CustomerPaste
import com.saayu.collection.domain.PastedCustomer

/** Reads the copied text (Name, Mobile, Address, Taluka, District, State, Pin code) and hands over what it found. */
@Composable
fun PasteDetailsButton(modifier: Modifier = Modifier, label: String = "Paste customer details", onPasted: (PastedCustomer) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
            val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            val parsed = CustomerPaste.parse(text)
            if (parsed.found) {
                onPasted(parsed)
                Toast.makeText(context, "Filled from the copied text. Please check the details.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Copy the customer's message first (Name, Mobile, Address...).", Toast.LENGTH_LONG).show()
            }
        },
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}
