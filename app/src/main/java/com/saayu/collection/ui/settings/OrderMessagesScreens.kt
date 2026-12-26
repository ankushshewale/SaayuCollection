package com.saayu.collection.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.share.MessageFields
import com.saayu.collection.domain.share.MessageKind
import com.saayu.collection.domain.share.Templates
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.sarees.FocusedEditor
import com.saayu.collection.ui.sarees.MarkupText
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.Red
import kotlinx.coroutines.launch

/** Every message whose words can be changed, by who it goes to. */
@Composable
fun OrderMessagesScreen(onBack: () -> Unit, onOpen: (MessageKind) -> Unit, onPriceMessage: () -> Unit, onTerms: () -> Unit) {
    val container = (LocalContext.current.applicationContext as SaayuApp).container
    var tab by rememberSaveable { mutableStateOf(0) }
    // Read again each time this page is shown, so "Edited" is current after coming back.
    val edited by produceState(emptySet<MessageKind>()) { value = MessageKind.entries.filter { container.settingsService.message(it).second }.toSet() }
    val priceEdited by produceState<Boolean?>(null) { value = container.settingsService.template() != CustomerMessage.DEFAULT_TEMPLATE }
    val termsEdited by produceState<Boolean?>(null) { value = container.settingsService.terms().isNotBlank() }
    fun state(changed: Boolean?) = when (changed) { null -> ""; true -> "Edited"; false -> "Default" }
    Scaffold(topBar = { BackTopBar("Message Templates", onBack) }) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                listOf("Customer", "Supplier").forEachIndexed { i, label -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) }) }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The app writes these for you. Change one only if you want your own words. Nothing is sent by itself.", color = Muted, fontSize = 13.sp)
                if (tab == 0) {
                    MessageRow("Customer price message", state(priceEdited), onPriceMessage)
                    MessageRow("Terms and conditions", state(termsEdited), onTerms)
                }
                MessageKind.entries.filter { it.supplier == (tab == 1) }.forEach { kind ->
                    MessageRow(kind.title, state(kind in edited)) { onOpen(kind) }
                }
            }
        }
    }
}

@Composable
private fun MessageRow(title: String, state: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(state, color = if (state == "Edited") Plum else Muted, fontSize = 13.sp)
        }
    }
}

/** One message: its words, the placeholders, and how it reads for a made-up order. */
@Composable
fun OrderMessageScreen(key: String, onBack: () -> Unit) {
    val kind = MessageKind.of(key) ?: return onBack()
    val container = (LocalContext.current.applicationContext as SaayuApp).container
    val scope = rememberCoroutineScope()
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (saved == null) {
            val words = container.settingsService.message(kind).first
            saved = words
            value = TextFieldValue(words, TextRange(words.length))
        }
    }
    LaunchedEffect(value.text) { preview = container.settingsService.previewMessage(kind, value.text) }
    val problem = if (saved == null) null else Templates.problem(kind, value.text)
    val changed = saved != null && value.text != saved
    fun back() { if (changed) leaving = true else onBack() }
    androidx.activity.compose.BackHandler(enabled = changed) { leaving = true }

    if (writing) FocusedEditor(
        title = kind.title, initial = value, source = value.text,
        onChange = { value = it; error = null }, onDone = { writing = false },
        notice = { current, _ -> Templates.problem(kind, current)?.let { Text(it, color = Red, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) } },
        extras = { insert -> com.saayu.collection.ui.sarees.FieldChips(MessageFields.list(kind), insert) },
    )

    Scaffold(
        topBar = { BackTopBar(kind.title, ::back) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
                (error ?: problem)?.let { Text(it, color = Red, fontSize = 13.sp) }
                Button(
                    onClick = {
                        scope.launch {
                            error = container.settingsService.saveMessage(kind, value.text)
                            if (error == null) onBack()
                        }
                    },
                    enabled = changed && problem == null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("Save message", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Your words", color = Muted, fontWeight = FontWeight.SemiBold)
            Surface(
                shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Edit") { writing = true },
            ) { MarkupText(value.text, Modifier.padding(14.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { writing = true }) { Text("Edit words") }
                TextButton(onClick = { reset = true }, enabled = value.text != kind.default) { Text("Reset to default") }
            }
            Templates.notes(kind, value.text).forEach { Text(it, color = Muted, fontSize = 13.sp) }
            Text("A line is left out when its detail is missing. ${MessageFields.TICKS}", color = Muted, fontSize = 13.sp)
            Text("Preview with a made-up order", color = Muted, fontWeight = FontWeight.SemiBold)
            Surface(
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
            ) { MarkupText(preview, Modifier.padding(14.dp)) }
        }
    }

    if (reset) ResetDialog(kind.title, onKeep = { reset = false }) {
        reset = false
        scope.launch {
            container.settingsService.resetMessage(kind)
            saved = kind.default
            value = TextFieldValue(kind.default, TextRange(kind.default.length))
            error = null
        }
    }
    if (leaving) LeaveDialog(onKeep = { leaving = false }) { leaving = false; onBack() }
}

@Composable
fun LeaveDialog(onKeep: () -> Unit, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Leave without saving?") },
        confirmButton = { TextButton(onClick = onLeave) { Text("Discard") } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep editing") } },
    )
}

@Composable
fun ResetDialog(title: String, onKeep: () -> Unit, onReset: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Reset to default?") },
        text = { Text("Your words for \u201C$title\u201D will be replaced by the app\u2019s message.") },
        confirmButton = { TextButton(onClick = onReset) { Text("Reset") } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep mine") } },
    )
}
