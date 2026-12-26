package com.saayu.collection.ui.sarees

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.share.MessageFields
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Muted

/** Edit the customer message template, the same for every wholesaler, with a live preview. */
@Composable
fun TemplateScreen(sareeId: Long, onBack: () -> Unit, onEditTerms: (Long) -> Unit) {
    val vm = appViewModel(key = "template-$sareeId") { TemplateViewModel(it, sareeId) }
    val value by vm.value.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    // The message opens as a preview; Edit switches to the template editor.
    var editing by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    val problem by vm.problem.collectAsStateWithLifecycle()
    if (reset) com.saayu.collection.ui.settings.ResetDialog("Customer price message", onKeep = { reset = false }) { reset = false; vm.reset() }

    var leaving by remember { mutableStateOf(false) }
    val unsaved by vm.unsaved.collectAsStateWithLifecycle()
    fun back() { if (unsaved) leaving = true else onBack() }
    androidx.activity.compose.BackHandler(enabled = unsaved) { leaving = true }
    if (leaving) com.saayu.collection.ui.settings.LeaveDialog(onKeep = { leaving = false }) { leaving = false; onBack() }

    if (writing) FocusedEditor(
        title = "Message template", initial = value, source = value.text,
        onChange = vm::change, onDone = { writing = false },
        extras = { insert -> FieldChips(MessageFields.price(), insert) },
    )

    Scaffold(
        topBar = { BackTopBar("Customer price message", ::back) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                problem?.let { Text(it, color = com.saayu.collection.ui.theme.Red, fontSize = 13.sp) }
                if (value.text != CustomerMessage.DEFAULT_TEMPLATE) {
                    androidx.compose.material3.TextButton(onClick = { reset = true }) { Text("Reset to default") }
                }
                Button(
                    onClick = { if (editing) vm.save { editing = false } else { editing = true; writing = true } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(if (editing) "Save template" else "Edit message", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!editing) Text("Message customers get", color = Muted, fontWeight = FontWeight.SemiBold)
            if (editing) Text("Message template", color = Muted, fontWeight = FontWeight.SemiBold)
            if (editing) Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Edit") { writing = true },
            ) { MarkupText(value.text, Modifier.padding(16.dp)) }
            Text(
                "This is what you send when a customer asks about a saree. Terms are sent with it only if you add {terms}, or choose them when sending. ${MessageFields.TICKS}",
                color = Muted, fontSize = 13.sp,
            )
            if (editing) Text("Preview", color = Muted, fontWeight = FontWeight.SemiBold)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) { MarkupText(preview, Modifier.padding(16.dp)) }
        }
    }
}
