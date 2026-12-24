package com.saayu.collection.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import java.util.Date
import java.text.DateFormat
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.ui.ConfirmSheet
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.web.LocalCerts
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
                        val url = "https://$address:${s.port}"
                        Text("Open this on the laptop:", color = Muted, fontSize = 13.sp)
                        Text(url, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Laptop view", url))
                            android.widget.Toast.makeText(context, "Address copied", android.widget.Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.fillMaxWidth()) { Text("Copy address") }
                    }
                    PairingSection()
                    CertificateSection()
                    Text("The laptop view turns itself off after 4 hours without use.", color = Muted, fontSize = 12.sp)
                }
                is WebState.Failed -> Text(s.reason, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                WebState.Off -> Unit
            }
        }
    }
}

/** Scanning the laptop's QR code, approving it, and the browsers signed in now. */
@Composable
private fun PairingSection() {
    val context = LocalContext.current
    var sessions by remember { mutableStateOf(WebService.auth.sessions()) }
    // A scanned code waiting for Approve: the code and the name of the browser behind it.
    var scanned by remember { mutableStateOf<Pair<String, String>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            sessions = WebService.auth.sessions()
            delay(1000)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Button(onClick = {
        message = null
        scanQr(context, onRead = { code ->
            val name = WebService.auth.nameBehind(code)
            if (name == null) message = "That code is not from this phone's laptop page, or it has expired." else scanned = code to name
        }, onFailed = { message = "The scanner could not open. Try again." })
    }, modifier = Modifier.fillMaxWidth()) { Text("Scan to sign in") }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    if (sessions.isEmpty()) {
        Text("No laptop is signed in.", color = Muted, fontSize = 13.sp)
    } else {
        sessions.forEach { session ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.name, fontWeight = FontWeight.SemiBold)
                    Text("Signed in at " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(session.since)), color = Muted, fontSize = 13.sp)
                }
                TextButton(onClick = { WebService.auth.end(session.id); sessions = WebService.auth.sessions() }) { Text("End session") }
            }
        }
    }
    scanned?.let { (code, name) ->
        ConfirmSheet(
            title = "Sign in this laptop?",
            text = "$name is asking to see and change your shop data. Approve only if this is your laptop and the code on it is the one you just scanned.",
            confirm = "Approve",
            onConfirm = {
                if (!WebService.auth.approve(code)) message = "That code has expired. Scan the new one."
                scanned = null
            },
            onDismiss = { WebService.auth.refuse(code); scanned = null },
        )
    }
}

/** The certificate the laptop must trust once: its fingerprint to compare, the file to move over, and starting again. */
@Composable
private fun CertificateSection() {
    val context = LocalContext.current
    val certs = remember { WebService.phoneCerts(context) }
    var version by remember { mutableStateOf(0) }
    var replacing by remember { mutableStateOf(false) }
    val fingerprint = remember(version) { LocalCerts.fingerprint(certs.authority()) }
    val protection = remember(version) { certs.keyProtection() }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-x509-ca-cert")) { uri ->
        if (uri != null) {
            val saved = runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(LocalCerts.pem(certs.authority()).toByteArray()) } }.isSuccess
            android.widget.Toast.makeText(context, if (saved) "Certificate saved" else "Could not save the certificate", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text("Secure connection", fontWeight = FontWeight.SemiBold)
    Text("Your laptop needs this phone's certificate, once. Move the file by USB cable and compare this SHA-256 fingerprint before trusting it.", color = Muted, fontSize = 13.sp)
    Text(fingerprint.split(':').chunked(8).joinToString("\n") { it.joinToString(" ") }, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
    Text(protection, color = Muted, fontSize = 12.sp)
    OutlinedButton(onClick = { save.launch("saayu-laptop.crt") }, modifier = Modifier.fillMaxWidth()) { Text("Save certificate file") }
    TextButton(onClick = { replacing = true }, modifier = Modifier.fillMaxWidth()) { Text("Replace certificate") }
    if (replacing) {
        ConfirmSheet(
            title = "Replace the certificate?",
            text = "Every laptop is signed out and stops trusting this phone until you remove the old certificate there and trust the new one.",
            confirm = "Replace",
            onConfirm = {
                certs.replace()
                WebService.auth.endAll()
                version++
                replacing = false
            },
            onDismiss = { replacing = false },
        )
    }
}
