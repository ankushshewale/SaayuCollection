package com.saayu.collection.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.saayu.collection.ui.theme.Plum

/** A form in a sheet from the bottom: title, scrolling fields, and one button that stays in view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormSheet(title: String, button: String, onButton: () -> Unit, onDismiss: () -> Unit, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    // The sheet brings its own shade, so the navigation dialog that hosts it must not add a second one.
    (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier.fillMaxHeight(0.95f).navigationBarsPadding().imePadding().padding(horizontal = 20.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Column(
                Modifier.weight(1f).nestedScroll(rememberStillSheetScroll()).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
            Button(onClick = onButton, enabled = enabled, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(button, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** A short question or notice in a sheet. Without [confirm] it only has OK. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(title: String, text: String, onDismiss: () -> Unit, confirm: String? = null, onConfirm: () -> Unit = {}) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(text)
            Button(onClick = { if (confirm != null) onConfirm() else onDismiss() }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(confirm ?: "OK", fontWeight = FontWeight.SemiBold)
            }
            if (confirm != null) TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }
    }
}

/** A heading between the groups of fields in a form. */
@Composable
fun SectionTitle(text: String) = Text(text, color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp)

/** Fill a customer's details from the phone's contacts or from the message they sent, side by side. */
@Composable
fun FillFromRow(
    onContact: (com.saayu.collection.domain.ContactInfo, String) -> Unit,
    onPaste: ((com.saayu.collection.domain.PastedCustomer) -> Unit)?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ContactImportButton(Modifier.weight(1f), label = "Import contact", onImported = onContact)
        if (onPaste != null) com.saayu.collection.ui.customers.PasteDetailsButton(Modifier.weight(1f), label = "Paste details", onPasted = onPaste)
    }
}
