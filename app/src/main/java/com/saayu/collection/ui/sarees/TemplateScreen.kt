package com.saayu.collection.ui.sarees

import com.saayu.collection.ui.stayAboveKeyboard
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** Edit the customer message template, the same for every wholesaler, with a live preview. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplateScreen(sareeId: Long, onBack: () -> Unit, onEditTerms: (Long) -> Unit) {
    val vm = appViewModel(key = "template-$sareeId") { TemplateViewModel(it, sareeId) }
    val value by vm.value.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    // The message opens as a preview; Edit switches to the template editor.
    var editing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { BackTopBar("Customer message", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(
                    onClick = { if (editing) vm.save { editing = false } else editing = true },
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
            if (editing) FormatToolbar(value) { e -> vm.change(TextFieldValue(e.text, TextRange(e.selStart, e.selEnd))) }
            if (editing) OutlinedTextField(
                value = value,
                onValueChange = vm::change,
                modifier = Modifier.fillMaxWidth().stayAboveKeyboard(),
                minLines = 5,
            )
            if (editing) Text("Tap to add at the cursor", color = Muted, fontSize = 12.sp)
            if (editing) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CustomerMessage.placeholders.forEach { key ->
                    AssistChip(onClick = { vm.insert(key) }, label = { Text("{$key}", color = Plum) })
                }
            }
            Text(
                "This is what you send when a customer asks about a saree. Terms & Conditions are separate: send them with this message once the customer decides to order.",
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
