package com.saayu.collection.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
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
import com.saayu.collection.ui.theme.Button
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
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FormSheet(
    title: String, button: String, onButton: () -> Unit, onDismiss: () -> Unit, enabled: Boolean = true,
    /** A second, outlined button before the main one. */
    secondary: Pair<String, () -> Unit>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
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
            val heading: @Composable () -> Unit = { Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
            // With the keyboard up on a short screen or with large text, a fixed title leaves no room for the
            // field being typed in, so the title scrolls with the fields then.
            val tight = WindowInsets.isImeVisible &&
                androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / androidx.compose.ui.platform.LocalDensity.current.fontScale < 600f
            if (!tight) heading()
            Column(
                Modifier.weight(1f).nestedScroll(rememberStillSheetScroll()).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tight) heading()
                content()
            }
            val main: @Composable (Modifier) -> Unit = { m ->
                Button(onClick = onButton, enabled = enabled, modifier = m.heightIn(min = 48.dp)) { Text(button, fontWeight = FontWeight.SemiBold) }
            }
            if (secondary == null) main(Modifier.fillMaxWidth()) else {
                val other: @Composable (Modifier) -> Unit = { m ->
                    androidx.compose.material3.OutlinedButton(onClick = secondary.second, enabled = enabled, modifier = m.heightIn(min = 48.dp)) {
                        Text(secondary.first, fontWeight = FontWeight.SemiBold)
                    }
                }
                // Side by side, unless the text is too large for that.
                val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / androidx.compose.ui.platform.LocalDensity.current.fontScale >= 300f
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { other(Modifier.weight(1f)); main(Modifier.weight(1f)) }
                else { other(Modifier.fillMaxWidth()); main(Modifier.fillMaxWidth()) }
            }
        }
    }
}

/** A short question or notice in a sheet. Without [confirm] it only has OK. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(title: String, text: String, onDismiss: () -> Unit, confirm: String? = null, onConfirm: () -> Unit = {}, dismiss: String = "Cancel", extra: @Composable () -> Unit = {}) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            if (text.isNotEmpty()) Text(text)
            extra()
            Button(onClick = { if (confirm != null) onConfirm() else onDismiss() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(confirm ?: "OK", fontWeight = FontWeight.SemiBold)
            }
            if (confirm != null && dismiss.isNotEmpty()) TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(dismiss) }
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
