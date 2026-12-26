package com.saayu.collection.ui.sarees

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.domain.share.MessageField
import com.saayu.collection.domain.share.MessageFields
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/**
 * The details that can be put into a message: a row of quick chips on the keyboard, and "All details" with
 * each one's name, example and when it shows. [insert] puts it at the cursor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldChips(fields: List<MessageField>, insert: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.padding(horizontal = 16.dp)) {
        // With large text the words need this room more than the hint does.
        if (LocalDensity.current.fontScale <= 1.3f) Text("Optional. Tap to add at the cursor.", color = Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { keyboard?.hide(); open = true }, label = { Text("All details", color = Plum, fontWeight = FontWeight.Bold) })
            fields.forEach { f -> AssistChip(onClick = { insert("{${f.token}}") }, label = { Text("{${f.token}}", color = Plum) }) }
        }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            Text("Add a detail", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Optional. Tap one to add it at the cursor. ${MessageFields.TICKS}", color = Muted, fontSize = 13.sp)
            fields.forEach { f ->
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Insert") { open = false; insert("{${f.token}}") }.padding(vertical = 10.dp)) {
                    Text(f.name, fontWeight = FontWeight.SemiBold)
                    Text("{${f.token}} \u00B7 e.g. ${f.example}", color = Muted, fontSize = 13.sp)
                    if (f.condition.isNotEmpty()) Text(f.condition, color = Plum, fontSize = 13.sp)
                }
                HorizontalDivider()
            }
            Text(MessageFields.HELP, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
}
