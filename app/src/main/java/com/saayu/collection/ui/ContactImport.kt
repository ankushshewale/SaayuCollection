package com.saayu.collection.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.saayu.collection.domain.ContactInfo
import com.saayu.collection.domain.ContactParsing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads the contact the person picked: name, mobile numbers and address. Needs the contacts
 * permission; without it only the phone-number picker below can be used.
 */
private suspend fun readContact(context: Context, contactUri: Uri): ContactInfo? = withContext(Dispatchers.IO) {
    try {
        val resolver = context.contentResolver
        val name = resolver.query(contactUri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0).orEmpty() else ""
        }.orEmpty()
        val phones = mutableListOf<Pair<String, Int>>()
        var street = ""
        var city = ""
        var pincode = ""
        var formatted = ""
        val labels = linkedMapOf<String, String>()
        val contactId = ContentUris.parseId(contactUri)
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA4, ContactsContract.Data.DATA7, ContactsContract.Data.DATA9,
                ContactsContract.Data.DATA3, ContactsContract.Data.IS_PRIMARY,
            ),
            "${ContactsContract.Data.CONTACT_ID} = ?", arrayOf(contactId.toString()), null,
        )?.use { c ->
            while (c.moveToNext()) {
                when (c.getString(0)) {
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE ->
                    {
                        phones += (c.getString(1).orEmpty() to c.getInt(2))
                        val key = ContactParsing.normalizeMobile(c.getString(1).orEmpty())
                        var label = ContactParsing.typeName(c.getInt(2), c.getString(6).orEmpty())
                        if (c.getInt(7) != 0) label += ", primary"
                        labels[key] = labels[key] ?: label
                    }
                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> if (formatted.isEmpty() && street.isEmpty()) {
                        formatted = c.getString(1).orEmpty()
                        street = c.getString(3).orEmpty()
                        city = c.getString(4).orEmpty()
                        pincode = c.getString(5).orEmpty()
                    }
                }
            }
        }
        // Without a separate street, keep the whole formatted address.
        val address = street.ifBlank { formatted.replace("\n", ", ") }
        ContactInfo(name, ContactParsing.orderPhones(phones), address.trim(), city.trim(), pincode.filter { it.isDigit() }, labels)
    } catch (e: Exception) {
        Log.w("ContactImport", "Could not read contact", e)
        null
    }
}

/** Name and number from a row of the phone-number picker, which needs no permission. */
private suspend fun readPickedNumber(context: Context, row: Uri): ContactInfo? = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.query(
            row,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null,
        )?.use {
            if (!it.moveToFirst()) return@use null
            ContactInfo(it.getString(0).orEmpty(), ContactParsing.orderPhones(listOf(it.getString(1).orEmpty() to ContactParsing.MOBILE_TYPE)))
        }
    } catch (e: Exception) {
        Log.w("ContactImport", "Could not read picked number", e)
        null
    }
}

/**
 * "Import from contacts" button. Opens the phone's contact picker, then returns the name, mobile
 * and address of the chosen contact. If the contact has several numbers, asks which one to use.
 */
@Composable
fun ContactImportButton(modifier: Modifier = Modifier, label: String = "Import from contacts", onImported: (ContactInfo, mobile: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf<ContactInfo?>(null) }
    var failed by remember { mutableStateOf(false) }

    fun handle(info: ContactInfo?) {
        when {
            info == null || info.name.isBlank() -> failed = true
            info.phones.size > 1 -> choosing = info
            else -> onImported(info, info.phones.firstOrNull().orEmpty())
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch { handle(readContact(context, uri)) }
    }
    // Without the contacts permission, pick one phone number instead (name and number only).
    val numberPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.let { row -> scope.launch { handle(readPickedNumber(context, row)) } }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) picker.launch(null)
        else numberPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
    }

    OutlinedButton(
        onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) picker.launch(null)
            else askPermission.launch(Manifest.permission.READ_CONTACTS)
        }, modifier = modifier.fillMaxWidth().height(48.dp),
    ) {
        Text(label, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
    }

    choosing?.let { info -> NumberSheet(info, onDismiss = { choosing = null }) { choosing = null; onImported(info, it) } }
    if (failed) {
        AlertDialog(
            onDismissRequest = { failed = false },
            title = { Text("Could not read that contact") },
            text = { Text("Pick another contact, or type the details yourself.") },
            confirmButton = { TextButton(onClick = { failed = false }) { Text("OK") } },
        )
    }
}

/** "Which number?" as a sheet: tick one, then use it. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NumberSheet(info: ContactInfo, onDismiss: () -> Unit, onUse: (String) -> Unit) {
    var chosen by remember(info) { mutableStateOf(info.phones.first()) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Which number for ${info.name}?", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 18.sp)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                info.phones.forEach { number ->
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().selectable(selected = chosen == number) { chosen = number }.padding(vertical = 6.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = chosen == number, onClick = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(number, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            Text(info.labels[number].orEmpty(), fontSize = 12.sp, color = com.saayu.collection.ui.theme.Muted)
                        }
                    }
                }
            }
            com.saayu.collection.ui.theme.Button(onClick = { onUse(chosen) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Use this number") }
        }
    }
}
