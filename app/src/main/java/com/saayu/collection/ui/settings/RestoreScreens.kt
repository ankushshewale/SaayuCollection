package com.saayu.collection.ui.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.AppContainer
import com.saayu.collection.MainActivity
import com.saayu.collection.R
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.BackupZip
import com.saayu.collection.data.RestoreManager
import com.saayu.collection.data.RestorePreview
import com.saayu.collection.data.RestoreStartup
import com.saayu.collection.data.RestoreState
import com.saayu.collection.data.UriTarget
import com.saayu.collection.domain.DisplayDate
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.SareeThumb
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The one restore screen, for a file chosen here or sent from the laptop. It shows whatever [RestoreManager] says. */
@Composable
fun RestoreScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val manager = ((context.applicationContext as SaayuApp).container).restore
    val state by manager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var settingsToo by rememberSaveable { mutableStateOf(true) }
    (state as? RestoreState.Password)?.let { locked ->
        OpenPasswordSheet(locked.error, onDismiss = { manager.cancel(); onClose() }) { password -> scope.launch { manager.unlock(password) } }
    }
    val saveSafety = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch { manager.safety(UriTarget(context.applicationContext, uri)) }
    }
    val choose = { saveSafety.launch("saayu-before-restore-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ENGLISH).format(Date()) + ".zip") }
    fun close() {
        manager.cancel()
        onClose()
    }
    BackHandler { if (state !is RestoreState.Working && state !is RestoreState.Restarting) close() }
    LaunchedEffect(state) {
        if (state is RestoreState.Restarting) restartApp(context)
        if (state is RestoreState.Idle) onClose()
    }

    Scaffold(
        topBar = { BackTopBar("Restore", { if (state !is RestoreState.Working) close() }) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                when (val s = state) {
                    is RestoreState.Preview -> {
                        val confirmed = s.preview.missingNow.isEmpty() || s.missingConfirmed
                        Button(onClick = choose, enabled = confirmed, modifier = wide) { Text(if (s.error == null) "Next: save safety backup" else "Choose another location", fontWeight = FontWeight.SemiBold) }
                        OutlinedButton(onClick = ::close, modifier = wide) { Text("Cancel, keep my data") }
                    }
                    is RestoreState.SafetyReady -> {
                        if (!s.fromLaptop) Button(onClick = { scope.launch { manager.commit(settingsToo) } }, modifier = wide) { Text("Replace everything", fontWeight = FontWeight.SemiBold) }
                        OutlinedButton(onClick = ::close, modifier = wide) { Text("Cancel: nothing changes") }
                    }
                    is RestoreState.Failed -> Button(onClick = ::close, modifier = wide) { Text("Close") }
                    else -> {}
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (val s = state) {
                is RestoreState.Working -> Busy(s.message)
                is RestoreState.Restarting -> Busy("Restarting to restore...")
                is RestoreState.Failed -> Note(s.message + " Nothing on this phone was changed.", bad = true)
                is RestoreState.Preview -> {
                    s.error?.let { Note("Restore stopped. $it Nothing on this phone was changed.", bad = true) }
                    if (s.awaitingPhone) Note("The laptop asked to restore. Choose where to save the safety backup.")
                    Line("Protected", if (s.preview.protected) "Yes" else "No")
                    PreviewBody(s.preview)
                    if (s.preview.missingNow.isNotEmpty()) {
                        Note("Some files were already missing before this restore.", bad = true)
                        s.preview.missingNow.forEach { m ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (m.sareeThumb != null) SareeThumb(m.sareeThumb, width = 40) else SareeThumb(null, width = 40)
                                Text("${m.label}: missing", Modifier.weight(1f))
                            }
                        }
                        Check("I understand these ${s.preview.missingNow.size} files cannot be saved", s.missingConfirmed, manager::confirmMissing)
                    }
                    if (s.preview.hasSettings) Check("Also restore settings", settingsToo) { settingsToo = it }
                    Text("A safety backup of everything here now is required first: database, photos, videos, label photos and settings. Save it on this phone or an attached drive, as a new file. Nothing is uploaded. This safety copy has no password.", color = Muted, fontSize = 13.sp)
                }
                is RestoreState.SafetyReady -> {
                    Note("Safety backup saved, read back and checked.")
                    Line("File", s.fileName)
                    Line("Files matched", "${s.files}")
                    Text(
                        if (s.fromLaptop) "Now confirm on the laptop."
                        else "Replace your current data with this backup? The app will restart.",
                        fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                    )
                }
                else -> {}
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PreviewBody(p: RestorePreview) {
    Line("Made", if (p.created == 0L) "Date not available" else DisplayDate.dayTime(p.created))
    Line("Database check", "Passed")
    Line("Photos in file", "${p.photosInFile}")
    if (!p.videosInBackup) Line("Videos (not in file)", "${p.videosMatched} match, kept")
    if (p.videosMissing > 0) Line("Missing videos", "${p.videosMissing}: picture only")
    if (p.missingAfter - p.videosMissing > 0) Line("Missing photos", "${p.missingAfter - p.videosMissing}")
    Line("Conflicting files", "${p.conflicting}")
    Spacer(Modifier.height(4.dp))
    Row { Text("", Modifier.weight(1.3f)); Text("In backup", Modifier.weight(1f), fontWeight = FontWeight.Bold); Text("On phone", Modifier.weight(1f), fontWeight = FontWeight.Bold) }
    fun day(t: Long) = if (t == 0L) "None" else DisplayDate.day(t)
    listOf(
        Triple("Sarees", "${p.backup.sarees}", "${p.phone.sarees}"), Triple("Photos", "${p.backup.photos}", "${p.phone.photos}"),
        Triple("Suppliers", "${p.backup.suppliers}", "${p.phone.suppliers}"), Triple("Customers", "${p.backup.customers}", "${p.phone.customers}"),
        Triple("Orders", "${p.backup.orders}", "${p.phone.orders}"), Triple("Payments", "${p.backup.payments}", "${p.phone.payments}"),
        Triple("Newest order", day(p.backup.newestOrder), day(p.phone.newestOrder)),
    ).forEach { (name, a, b) -> Row { Text(name, Modifier.weight(1.3f)); Text(a, Modifier.weight(1f)); Text(b, Modifier.weight(1f)) } }
    lossText(p)?.let { Note(it, bad = true) }
}

/** What would be lost, from records matched one by one. */
fun lossText(p: RestorePreview): String? {
    fun many(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"
    val gone = listOfNotNull(
        p.ordersOnlyHere.takeIf { it > 0 }?.let { many(it, "order") },
        p.paymentsOnlyHere.takeIf { it > 0 }?.let { many(it, "payment") },
        p.sareesOnlyHere.takeIf { it > 0 }?.let { many(it, "saree") },
    )
    val parts = listOfNotNull(
        gone.takeIf { it.isNotEmpty() }?.let { "Compared record by record: ${it.joinToString(", ")} on this phone ${if (p.ordersOnlyHere + p.paymentsOnlyHere + p.sareesOnlyHere == 1) "is" else "are"} not in this backup." },
        p.changed.takeIf { it > 0 }?.let { "${many(it, "record")} would go back to older values." },
    )
    return parts.joinToString(" ").ifEmpty { null }
}

@Composable
private fun Busy(message: String) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CircularProgressIndicator()
        Text(message)
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Check(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = on, onCheckedChange = change)
        Text(label, Modifier.weight(1f))
    }
}

@Composable
private fun Note(text: String, bad: Boolean = false) {
    Surface(color = if (bad) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        Text(text, Modifier.fillMaxWidth().padding(12.dp), color = if (bad) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Told once after a restart: done, put back, or previous data kept. */
@Composable
fun RestoreReportDialog() {
    val context = LocalContext.current
    var report by androidx.compose.runtime.remember { mutableStateOf(RestoreStartup.report(context)) }
    val r = report ?: return
    fun seen() {
        RestoreStartup.reportSeen(context)
        report = null
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = ::seen,
        title = { Text(if (r.kind == com.saayu.collection.data.RestoreReport.Kind.PUT_BACK) "Restore did not finish" else "Restore") },
        text = { Text(r.message) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = ::seen) { Text("Continue") } },
    )
}

/** Shown instead of the app when the previous data could not be put back. */
@Composable
fun RestoreBrokenScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by androidx.compose.runtime.remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            message = withContext(Dispatchers.IO) { runCatching { savePrevious(context.applicationContext, uri) }.fold({ "Copy saved." }, { "The copy could not be saved: ${it.message}" }) }
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Restore needs attention", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Note("The previous data could not be put back yet. Nothing has been deleted. The app will not change data until this is fixed.", bad = true)
            Button(onClick = { restartApp(context) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Try again") }
            OutlinedButton(onClick = { save.launch("saayu-previous-data.zip") }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Save a copy of the previous data") }
            if (message.isNotEmpty()) Text(message)
        }
    }
}

/** The previous data as a backup: what was moved aside, and what was never moved. */
private fun savePrevious(context: Context, uri: android.net.Uri) {
    val swap = RestoreStartup.swap(context)
    fun at(item: String, live: File) = File(swap.previousDir, item).takeIf { it.exists() } ?: live
    val db = at(BackupZip.DB_ENTRY, context.getDatabasePath(com.saayu.collection.data.BackupManager.DB_NAME))
    fun dir(name: String) = at(name, File(context.filesDir, name))
    checkNotNull(context.contentResolver.openOutputStream(uri, "w")).use {
        BackupZip.write(it, db, dir(BackupZip.PHOTOS_DIR), dir(BackupZip.THUMBS_DIR), dir(BackupZip.VIDEOS_DIR), dir(BackupZip.PARCELS_DIR))
    }
}

/** Tells the person at the phone that the laptop is waiting for them. */
fun notifyRestoreWaiting(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("restore", "Restore", NotificationManager.IMPORTANCE_HIGH))
    val open = PendingIntent.getActivity(context, 7001, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(context, "restore").setSmallIcon(R.drawable.ic_stat_saayu).setContentTitle("Continue the restore on this phone")
        .setContentText("Open the app to save the safety backup.").setContentIntent(open).setAutoCancel(true).build()
    runCatching { NotificationManagerCompat.from(context).notify(7001, n) }
}
