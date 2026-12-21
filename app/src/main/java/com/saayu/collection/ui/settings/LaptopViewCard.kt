package com.saayu.collection.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.web.WebService
import com.saayu.collection.web.WebState

/** The on/off switch for the laptop view, with the address to type on the laptop. */
@Composable
fun LaptopViewCard() {
    val context = LocalContext.current
    val state by WebService.state.collectAsState()
    val on = state is WebState.On
    val address = WebService.wifiAddress()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Use on a laptop", fontWeight = FontWeight.SemiBold)
                    Text("Add and manage sarees, customers and orders from a laptop browser on the same Wi-Fi.", color = Muted, fontSize = 13.sp)
                }
                Switch(checked = on, onCheckedChange = { if (it) WebService.start(context) else WebService.stop(context) })
            }
            when (val s = state) {
                is WebState.On -> {
                    if (address == null) {
                        Text("Connect the phone to Wi-Fi to get the address.", color = Muted, fontSize = 13.sp)
                    } else {
                        val url = "http://$address:${s.port}"
                        Text("Open this on the laptop:", color = Muted, fontSize = 13.sp)
                        Text(url, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Laptop view", url))
                            android.widget.Toast.makeText(context, "Address copied", android.widget.Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.fillMaxWidth()) { Text("Copy address") }
                    }
                    Text("Anyone on this Wi-Fi who knows the address can see and change your data. It turns itself off after 4 hours without use.", color = Muted, fontSize = 12.sp)
                }
                is WebState.Failed -> Text(s.reason, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                WebState.Off -> Unit
            }
        }
    }
}
