package com.saayu.collection.ui.shipping

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark

/** The row on Orders that opens the Shipping Inbox, like the Saree Inbox row on the Catalogue. */
@Composable
fun ShippingEntry(onOpen: () -> Unit) {
    val app = LocalContext.current.applicationContext as SaayuApp
    val pending by remember { pendingParcels(app.container) }.collectAsStateWithLifecycle(0)
    Surface(onClick = onOpen, shape = RoundedCornerShape(12.dp), color = Blush, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = Plum, modifier = Modifier.size(20.dp))
            Text("Shipping Inbox", fontWeight = FontWeight.SemiBold, color = PlumDark, modifier = Modifier.weight(1f).padding(start = 10.dp))
            if (pending > 0) Text("$pending to review", color = PlumDark, fontSize = 13.sp)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = PlumDark)
        }
    }
}
