package com.saayu.collection.ui.settings

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.RadioButton
import com.saayu.collection.domain.BackupReminder
import com.saayu.collection.data.BackupManager
import com.saayu.collection.data.BackupRecord
import com.saayu.collection.data.DeletePlan
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Back up now, restore, and the last backups with what was in each and whether it has been checked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupScreen(onBack: () -> Unit, onRestore: () -> Unit) {
    val vm = appViewModel { BackupViewModel(it) }
    val history by vm.history.collectAsStateWithLifecycle()
    val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()
    val laptop by vm.laptopDownload.collectAsStateWithLifecycle()
    val folder by vm.folder.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val withVideos by vm.includeVideos.collectAsStateWithLifecycle()
    val remind by vm.reminderDays.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH) }
    var protect by rememberSaveable { mutableStateOf(false) }
    var choosingPassword by remember { mutableStateOf(false) }
    var choosingReminder by remember { mutableStateOf(false) }
    var folderLater by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf<BackupRecord?>(null) }

    LaunchedEffect(Unit) { vm.refresh() }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.backup(uri)
    }
    val protectedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.backup(uri, protect = true) else vm.pendingPassword = null
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.chooseFolder(uri) }

    fun fileName(extension: String) = "saayu-backup-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ENGLISH).format(Date()) + extension
    /** Writes into the chosen folder, or asks where when none was chosen. */
    fun write(protected: Boolean) {
        val extension = if (protected) com.saayu.collection.data.BackupCrypto.EXTENSION else ".zip"
        val mime = if (protected) "application/octet-stream" else "application/zip"
        if (folder.isNotEmpty()) vm.backupToFolder(fileName(extension), mime, protected)
        else (if (protected) protectedLauncher else backupLauncher).launch(fileName(extension))
    }
    fun start(protected: Boolean) { if (protected) choosingPassword = true else write(false) }

    LaunchedEffect(message) {
        message?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            vm.messageShown()
        }
    }

    Scaffold(topBar = { BackTopBar("Backup & restore", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(if (lastBackup == 0L) "No verified backup yet" else "Last verified backup", color = Muted, fontSize = 13.sp)
                if (lastBackup != 0L) {
                    Text(dateFormat.format(Date(lastBackup)), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("Read back and checked. File unchanged since.", color = Muted, fontSize = 13.sp)
                }
                if (laptop != 0L) Text("Last laptop download: ${dateFormat.format(Date(laptop))} \u00B7 Not verified by the phone", color = Muted, fontSize = 13.sp)
            }

            when (val run = vm.run) {
                null -> Unit
                is BackupRun.Working -> BackupCard {
                    val writing = run.step == BackupManager.Step.WRITING
                    Text(if (writing) "Step 1 of 2: Writing the backup" else "Step 2 of 2: Reading it back to check", fontWeight = FontWeight.Bold)
                    if (run.total > 0) LinearProgressIndicator(progress = { (run.done.toFloat() / run.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("${run.done} of ${run.total} files. Keep the app open.", color = Muted, fontSize = 13.sp)
                }
                is BackupRun.Saved -> BackupCard {
                    Text("Saved and checked.", fontWeight = FontWeight.Bold)
                    Text(run.fileName, color = Muted, fontSize = 13.sp)
                }
                is BackupRun.Failed -> BackupCard {
                    val checkFailed = run.step == BackupManager.Step.CHECKING
                    Text(if (checkFailed) "Backup failed its check" else "Backup not made", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Text(run.reason)
                    Text(
                        "Your app data is unchanged. " +
                            (if (lastBackup == 0L) "There is still no verified backup." else "Last verified backup is still ${dateFormat.format(Date(lastBackup))}.") +
                            (if (checkFailed) " The file is listed \"Failed check\"." else ""),
                        fontSize = 13.sp,
                    )
                    Button(onClick = { vm.run = null; start(run.protect) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Retry") }
                    TextButton(onClick = { vm.run = null }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Close") }
                }
            }

            if (folder.isEmpty() && !folderLater) BackupCard {
                Text("Choose a backup folder", fontWeight = FontWeight.Bold)
                Text("Optional. The app can open only the folder you pick. Nothing is uploaded.", color = Muted, fontSize = 13.sp)
                Button(onClick = { folderLauncher.launch(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Choose folder") }
                TextButton(onClick = { folderLater = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Not now") }
            } else if (folder.isNotEmpty() && vm.folderReachable == false) BackupCard {
                Text("Backup folder not available. No file was changed.", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                Button(onClick = { folderLauncher.launch(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Choose folder again") }
            } else SettingRow("Backup folder", if (folder.isEmpty()) "Not chosen" else vm.folderName(), if (folder.isEmpty()) "Choose" else "Change") { folderLauncher.launch(null) }

            SwitchRow("Include videos", "${vm.videosHere} video${if (vm.videosHere == 1) "" else "s"} on this phone. Photos are always included.", withVideos, vm::setIncludeVideos)
            SwitchRow("Protect with a password", if (protect) "Only this password opens the file. It cannot be recovered." else "Off: a plain zip anyone can read.", protect) { protect = it }
            SettingRow("Remind me", BackupReminder.label(remind), "\u203A") { choosingReminder = true }

            Button(enabled = !busy, onClick = { vm.run = null; start(protect) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Back up now", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                enabled = !busy,
                onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Restore from a file", fontWeight = FontWeight.SemiBold) }

            Text("Recent backups", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            if (history.isEmpty()) Text("Backups you make here will be listed with what was inside.", color = Muted, fontSize = 13.sp)
            history.forEach { r ->
                BackupCard {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(dateFormat.format(Date(r.time)), fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                        if (r.sizeBytes > 0) Text(formatSize(r.sizeBytes), color = Muted, fontSize = 13.sp)
                    }
                    val kind = if (r.safety) "Safety copy" else if (r.protected) "Protected" else "Backup"
                    Text("$kind \u00B7 ${r.status()}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (r.status() == "Verified") Plum else MaterialTheme.colorScheme.error)
                    if (r.failed.isNotEmpty()) Text("Not usable. ${r.failed}", fontSize = 13.sp)
                    else {
                        val only = r.verified && r.videos > 0 && onlyCopyOfVideos(r, history)
                        Text(r.videoLine() + if (only) ". Only backup with these videos." else "", fontSize = 13.sp)
                        if (r.safety) Text("Not counted as Last backup.", color = Muted, fontSize = 13.sp)
                        if (r.seen.isNotEmpty()) Text("Not counted until checked again.", color = Muted, fontSize = 13.sp)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        val link: @Composable (String, () -> Unit) -> Unit = { label, onClick ->
                            TextButton(enabled = !busy, onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(label, color = Plum, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        val check = { if (r.protected) checking = r else vm.check(r) }
                        when {
                            r.failed.isNotEmpty() -> link("Remove from list") { vm.removeFromList(r.uri) }
                            r.verifiedAt == 0L -> link("Check now", check)
                            r.seen.isNotEmpty() -> link("Check again", check)
                            else -> link("Restore") { vm.checkFile(r) { uri -> restoreUri = uri } }
                        }
                        link("Details") { details = r.uri }
                    }
                }
            }
            Text("The list only shows backups made from this page and safety copies.", color = Muted, fontSize = 12.sp)
            Row(Modifier.height(16.dp)) {}
        }
    }

    history.firstOrNull { it.uri == details }?.let { r ->
        val inFolder = remember(r.uri, folder) { vm.canDelete(r) }
        com.saayu.collection.ui.ConfirmSheet(
            title = dateFormat.format(Date(r.time)),
            text = listOf(
                r.fileName, r.summary(), r.videoLine(),
                if (r.verifiedAt > 0) "Checked ${dateFormat.format(Date(r.verifiedAt))}" else r.status(),
                if (inFolder) "In the backup folder." else "Outside the backup folder: the app can only remove it from this list.",
            ).joinToString("\n"),
            onDismiss = { details = null }, confirm = "Close", onConfirm = { details = null }, dismiss = "",
            extra = {
                if (r.verified) OutlinedButton(onClick = { details = null; vm.checkFile(r) { uri -> restoreUri = uri } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Restore this backup") }
                if (r.failed.isEmpty()) OutlinedButton(onClick = { details = null; if (r.protected) checking = r else vm.check(r) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Check now") }
                if (inFolder && r.failed.isEmpty() && vm.canDelete(r)) OutlinedButton(onClick = { details = null; vm.askDelete(r) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Delete file", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { details = null; vm.removeFromList(r.uri) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Remove from list") }
            },
        )
    }

    vm.deleting?.let { DeleteSheet(it, busy, vm) }

    checking?.let { r ->
        PasswordSheet(null, onDismiss = { checking = null }) { password -> checking = null; vm.check(r, password) }
    }

    if (choosingReminder) ReminderSheet(remind, onDismiss = { choosingReminder = false }) { vm.setReminderDays(it); choosingReminder = false }

    if (choosingPassword) NewPasswordSheet(onDismiss = { choosingPassword = false }) { password ->
        choosingPassword = false
        vm.pendingPassword = password
        write(true)
    }

    restoreUri?.let { uri ->
        // Nothing is replaced from here: the file is checked, and the restore screen shows what it would do.
        LaunchedEffect(uri) {
            restoreUri = null
            vm.inspect(uri)
            onRestore()
        }
    }
}

/** No other checked backup holds all the videos this one does. */
private fun onlyCopyOfVideos(r: BackupRecord, all: List<BackupRecord>): Boolean {
    fun videos(x: BackupRecord) = x.media.filterKeys { it.startsWith("videos/") }.values.map { it.sha256 }.toSet()
    val mine = videos(r)
    return mine.isNotEmpty() && all.none { it.uri != r.uri && it.verified && it.seen.isEmpty() && videos(it).containsAll(mine) }
}

@Composable
private fun DeleteSheet(state: Deleting, busy: Boolean, vm: BackupViewModel) {
    val plan = state.plan
    if (plan is DeletePlan.NeedsPassword) {
        PasswordSheet(if (plan.wrong) "That password did not open ${plan.fileName}." else null, onDismiss = vm::closeDelete) {
            if (plan.forOther) vm.otherPassword(it) else vm.ownPassword(it)
        }
        return
    }
    var ticked by remember(plan) { mutableStateOf(false) }
    val ready = plan as? DeletePlan.Ready
    com.saayu.collection.ui.ConfirmSheet(
        title = "Delete this backup file?",
        text = state.record.fileName + "\n" + when (plan) {
            null -> "Reading your other backup to make sure..."
            is DeletePlan.Refused -> plan.reason
            is DeletePlan.Ready -> "Checked just now: ${plan.otherName} reads back in full."
            else -> ""
        },
        onDismiss = vm::closeDelete,
        confirm = if (ready == null) "Close" else "Keep the file", onConfirm = vm::closeDelete, dismiss = "",
        extra = {
            if (plan == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
            if (ready != null) {
                if (ready.warns) Row(Modifier.fillMaxWidth().clickable { ticked = !ticked }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = ticked, onCheckedChange = null)
                    Text(
                        "${ready.videos} videos and ${ready.photos} photos are on this phone but not in your other backup. Delete anyway.",
                        Modifier.padding(start = 10.dp),
                    )
                }
                OutlinedButton(enabled = !busy && (!ready.warns || ticked), onClick = vm::delete, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Delete file", color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

/** Asks for the password of a protected file. It is used once and not kept. */
@Composable
private fun PasswordSheet(error: String?, onDismiss: () -> Unit, onPassword: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    com.saayu.collection.ui.FormSheet(title = "Password of the backup", button = "Open", enabled = typed.isNotEmpty(), onButton = { onPassword(typed) }, onDismiss = onDismiss) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        com.saayu.collection.ui.Field(
            "Password", typed, { typed = it }, keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
        )
    }
}

/** Applies on Save; Cancel, swipe or Back keeps the old choice. */
@Composable
private fun ReminderSheet(current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(current) }
    com.saayu.collection.ui.FormSheet(title = "Remind me to back up", button = "Save", onButton = { onSave(chosen) }, onDismiss = onDismiss, secondary = "Cancel" to onDismiss) {
        BackupReminder.CHOICES.forEach { days ->
            Row(Modifier.fillMaxWidth().clickable { chosen = days }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = days == chosen, onClick = null)
                Text(BackupReminder.label(days), Modifier.padding(start = 10.dp))
            }
        }
        Text("A reminder never makes or sends a backup.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun BackupCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 12.sp)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingRow(title: String, detail: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 13.sp)
        }
        Text(action, color = Plum, fontWeight = FontWeight.Bold)
    }
}
