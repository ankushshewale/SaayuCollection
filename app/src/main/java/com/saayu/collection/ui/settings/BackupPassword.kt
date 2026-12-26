package com.saayu.collection.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.sp
import com.saayu.collection.data.BackupCrypto
import com.saayu.collection.ui.FormSheet
import com.saayu.collection.ui.stayAboveKeyboard
import com.saayu.collection.ui.theme.Muted

/** A password, masked unless [shown]. It is never saved, so it is not kept across a rebuild of the screen. */
@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, shown: Boolean = false, onShow: (() -> Unit)? = null) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().stayAboveKeyboard(), label = { Text(label) }, singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = onShow?.let {
            {
                IconButton(onClick = it) {
                    Icon(if (shown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (shown) "Hide password" else "Show password")
                }
            }
        },
    )
}

@Composable
internal fun NewPasswordSheet(onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var understood by remember { mutableStateOf(false) }
    val ready = first.length >= BackupCrypto.MIN_PASSWORD && first == again && understood
    FormSheet("Protect this backup", "Create protected backup", onButton = { onDone(first) }, onDismiss = onDismiss, enabled = ready) {
        Text("If you lose this password, this backup cannot be opened. There is no reset and no recovery, by anyone.", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
        PasswordField("New password (8 characters or more)", first, { first = it })
        PasswordField("Type it again", again, { again = it }, shown) { shown = !shown }
        if (again.isNotEmpty() && again != first) Text("The two passwords are not the same yet.", color = Muted, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().clickable { understood = !understood }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(understood, { understood = it })
            Text("I understand a lost password cannot be recovered")
        }
    }
}

@Composable
internal fun OpenPasswordSheet(error: String?, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    FormSheet("Open protected backup", "Open", onButton = { onOpen(password) }, onDismiss = onDismiss, enabled = password.isNotEmpty()) {
        PasswordField("Backup password", password, { password = it })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    }
}
