package com.saayu.collection.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.RadioButton
import com.saayu.collection.domain.BackupReminder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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

/** Back up now, restore, and the last 5 backups with what was in each. */
@Composable
fun BackupScreen(onBack: () -> Unit, onRestore: () -> Unit) {
    val vm = appViewModel { BackupViewModel(it) }
    val history by vm.history.collectAsStateWithLifecycle()
    val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val withVideos by vm.includeVideos.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH) }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.backup(uri)
    }
    val protectedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.backup(uri, protect = true) else vm.pendingPassword = null
    }
    var protect by rememberSaveable { mutableStateOf(false) }
    var choosingPassword by remember { mutableStateOf(false) }
    fun fileName(extension: String) = "saayu-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) + extension
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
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
            Text(
                if (lastBackup == 0L) "Never backed up" else "Last backup ${dateFormat.format(Date(lastBackup))}",
                fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
            )
            Text("One file with all your sarees, photos, customers and orders. Save it to Google Drive or phone storage.", color = Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Include videos", fontWeight = FontWeight.SemiBold)
                    Text("Videos are large and can make the backup file very big. Photos are always included.", color = Muted, fontSize = 12.sp)
                }
                Switch(checked = withVideos, onCheckedChange = vm::setIncludeVideos)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Protect with a password", fontWeight = FontWeight.SemiBold)
                    Text("Off by default. Without it the file is a plain zip that anyone with the file can read.", color = Muted, fontSize = 12.sp)
                }
                Switch(checked = protect, onCheckedChange = { protect = it })
            }
            val remind by vm.reminderDays.collectAsStateWithLifecycle()
            var choosing by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clickable { choosing = true }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Remind me", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(BackupReminder.label(remind), color = Plum, fontWeight = FontWeight.SemiBold)
            }
            if (choosing) AlertDialog(
                onDismissRequest = { choosing = false },
                title = { Text("Remind me to back up") },
                text = {
                    Column {
                        BackupReminder.CHOICES.forEach { days ->
                            Row(Modifier.fillMaxWidth().clickable { vm.setReminderDays(days); choosing = false }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = days == remind, onClick = null)
                                Text(BackupReminder.label(days), Modifier.padding(start = 10.dp))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { choosing = false }) { Text("Close") } },
            )
            Button(
                enabled = !busy,
                onClick = { if (protect) choosingPassword = true else backupLauncher.launch(fileName(".zip")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (busy) "Please wait..." else "Back up now", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                enabled = !busy,
                onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Restore from a file", fontWeight = FontWeight.SemiBold) }

            Text("Recent backups (last 5)", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            if (history.isEmpty()) Text("Backups you make here will be listed with what was inside.", color = Muted, fontSize = 13.sp)
            history.forEach { r ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dateFormat.format(Date(r.time)), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (r.sizeBytes > 0) Text(formatSize(r.sizeBytes), color = Muted, fontSize = 13.sp)
                        }
                        Text(r.fileName, color = Muted, fontSize = 12.sp)
                        Text(r.summary(), fontSize = 13.sp)
                        TextButton(
                            enabled = !busy,
                            onClick = { vm.checkFile(r) { uri -> restoreUri = uri } },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        ) { Text("Restore this backup", color = Plum, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Text("The list only shows backups made from this page.", color = Muted, fontSize = 12.sp)
            Row(Modifier.height(16.dp)) {}
        }
    }

    if (choosingPassword) NewPasswordSheet(onDismiss = { choosingPassword = false }) { password ->
        choosingPassword = false
        vm.pendingPassword = password
        protectedLauncher.launch(fileName(com.saayu.collection.data.BackupCrypto.EXTENSION))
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
