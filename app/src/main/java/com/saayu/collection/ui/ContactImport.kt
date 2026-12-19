package com.saayu.collection.ui

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import com.saayu.collection.domain.ContactInfo
import com.saayu.collection.domain.ContactParsing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads the contact the person picked. The system contact picker gives this app access to that
 * one contact only, so no contacts permission is needed.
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
        val dataUri = Uri.withAppendedPath(contactUri, ContactsContract.Contacts.Data.CONTENT_DIRECTORY)
        resolver.query(
            dataUri,
            arrayOf(
                ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA4, ContactsContract.Data.DATA7, ContactsContract.Data.DATA9,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                when (c.getString(0)) {
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE ->
                        phones += (c.getString(1).orEmpty() to c.getInt(2))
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
        ContactInfo(name, ContactParsing.orderPhones(phones), address.trim(), city.trim(), pincode.filter { it.isDigit() })
    } catch (e: Exception) {
        null
    }
}

/**
 * "Import from contacts" button. Opens the phone's contact picker, then returns the name, mobile
 * and address of the chosen contact. If the contact has several numbers, asks which one to use.
 */
@Composable
fun ContactImportButton(modifier: Modifier = Modifier, onImported: (ContactInfo, mobile: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf<ContactInfo?>(null) }
    var failed by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch {
            val info = readContact(context, uri)
            when {
                info == null || info.name.isBlank() -> failed = true
                info.phones.size > 1 -> choosing = info
                else -> onImported(info, info.phones.firstOrNull().orEmpty())
            }
        }
    }

    OutlinedButton(onClick = { picker.launch(null) }, modifier = modifier.fillMaxWidth().height(48.dp)) {
        Icon(Icons.Filled.Contacts, contentDescription = null)
        Text("  Import from contacts")
    }

    choosing?.let { info ->
        AlertDialog(
            onDismissRequest = { choosing = null },
            title = { Text("Which number for ${info.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    info.phones.forEach { number ->
                        TextButton(onClick = { choosing = null; onImported(info, number) }, modifier = Modifier.fillMaxWidth()) { Text(number) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = null }) { Text("Cancel") } },
        )
    }
    if (failed) {
        AlertDialog(
            onDismissRequest = { failed = false },
            title = { Text("Could not read that contact") },
            text = { Text("Pick another contact, or type the details yourself.") },
            confirmButton = { TextButton(onClick = { failed = false }) { Text("OK") } },
        )
    }
}
