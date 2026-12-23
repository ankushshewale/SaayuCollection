package com.saayu.collection.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.ui.sarees.GROUP_CARD_LINES
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** Separate cards or a group card, for an order of two or more lines. */
@Composable
fun CardLayoutChoice(lines: Int, grouped: Boolean, onChange: (Boolean) -> Unit) {
    val images = (lines + GROUP_CARD_LINES - 1) / GROUP_CARD_LINES
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("How to send the photos", fontWeight = FontWeight.Bold)
        Option("Separate cards", "$lines images, one per saree", !grouped) { onChange(false) }
        Option(
            "Group card",
            if (images == 1) "1 image with all $lines, address once" else "$images images, up to $GROUP_CARD_LINES sarees each, address on each",
            grouped,
        ) { onChange(true) }
    }
}

@Composable
private fun Option(title: String, note: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp), color = if (selected) Blush else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, if (selected) Plum else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 10.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(note, color = Muted, fontSize = 13.sp)
            }
        }
    }
}
