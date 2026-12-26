package com.saayu.collection.ui.sarees

import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.data.Saree
import com.saayu.collection.data.StatusPost
import com.saayu.collection.domain.AddedDate
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** The white outlined card that the saree detail sections sit on. */
@Composable
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** A small text action, such as "Show more" or "Mark as posted now". */
@Composable
internal fun TextAction(text: String, modifier: Modifier = Modifier, color: Color = Plum, onClick: () -> Unit) {
    Text(
        text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
    )
}

/** Wholesale + margin = selling price, with the added date underneath. */
@Composable
internal fun PriceCard(saree: Saree) {
    SectionCard {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Amount("Supplier cost", saree.wholesalePrice, Modifier.weight(1f))
                Sign("+")
                Amount("Margin", saree.margin, Modifier.weight(1f))
                Sign("=")
                Column(
                    Modifier.weight(1.35f).clip(RoundedCornerShape(12.dp)).background(PlumFill).padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Selling price", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1)
                    Text(Pricing.rupees(saree.sellingPrice), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1)
                }
            }
            HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(AddedDate.label(saree.createdAt), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

@Composable
private fun Amount(label: String, rupees: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Muted, fontSize = 11.sp, maxLines = 1)
        Text(Pricing.rupees(rupees), fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
    }
}

@Composable
private fun Sign(sign: String) {
    Text(sign, color = Muted, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp))
}

/** The saree's details, folded to a few lines until "Show more". The copy icon copies all of them, without price lines. */
@Composable
/** [canCopy] is false for a saree that is not on offer. */
internal fun DetailsCard(sareeId: Long, notes: String, canCopy: Boolean) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var refused by remember { mutableStateOf<String?>(null) }
    refused?.let { com.saayu.collection.ui.ConfirmSheet("Not copied", it, onDismiss = { refused = null }) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by remember(notes) { mutableStateOf(false) }
    SectionCard {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Details", color = Plum, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                // Shifted so the icon itself lines up with the card's right margin.
                if (canCopy) IconButton(
                    onClick = {
                        val text = CustomerMessage.detailsOf(notes)
                        if (text.isBlank()) android.widget.Toast.makeText(context, "No details to copy", android.widget.Toast.LENGTH_SHORT).show()
                        else scope.launch {
                            // One tap, but checked like any message to a customer.
                            val container = (context.applicationContext as com.saayu.collection.SaayuApp).container
                            val sensitive = container.composeService.sarees(listOf(sareeId)).sensitive
                            val found = com.saayu.collection.domain.share.ShareCheck.check(listOf(text), com.saayu.collection.domain.share.Audience.CUSTOMER, sensitive)
                            val block = found.firstOrNull { it.block }
                            if (block != null) refused = "${block.why}\n\n\u201C${block.line}\u201D\n\nEdit the saree\u2019s details to fix this."
                            else copyMessage(context, text, found.firstOrNull()?.let { "Details copied. Check: ${it.why}" } ?: "Details copied")
                        }
                    },
                    modifier = Modifier.offset(x = 10.dp).size(40.dp),
                ) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy details", tint = Plum, modifier = Modifier.size(20.dp)) }
            }
            HorizontalDivider(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            MarkupText(
                notes, maxLines = if (expanded) Int.MAX_VALUE else 6,
                onOverflow = { if (!expanded) overflows = it },
            )
            if (overflows || expanded) TextAction(if (expanded) "Show less" else "Show more") { expanded = !expanded }
            else Box(Modifier.height(6.dp))
        }
    }
}

/** "Posted to Status": how often and when, with a way to add one by hand and to remove a wrong entry. */
@Composable
internal fun PostedLog(posts: List<StatusPost>, onMarkPosted: (() -> Unit)?, onRemove: (Long) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val fmt = remember { java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale.ENGLISH) }
    val history = open && posts.isNotEmpty()
    SectionCard {
        // Each history row is 44dp with its own space, so the card adds none below the last one.
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = if (history) 0.dp else 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Posted to Status", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (onMarkPosted != null) TextAction("Mark as posted now", onClick = onMarkPosted)
            }
            Text(
                if (posts.isEmpty()) "Not posted yet" else "${posts.size} time${if (posts.size > 1) "s" else ""} \u00B7 last ${fmt.format(java.util.Date(posts.first().postedAt))}",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp),
            )
            if (posts.isNotEmpty()) TextAction(if (open) "Hide history" else "Show history") { open = !open }
            if (history) posts.forEach { p ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(fmt.format(java.util.Date(p.postedAt)), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextAction("Remove", color = MaterialTheme.colorScheme.error) { onRemove(p.id) }
                }
            }
        }
    }
}

/** Edit, copy and delete as slim rows in one card. */
@Composable
internal fun SareeActionsCard(onEdit: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    SectionCard {
        ActionRow(Icons.Outlined.Edit, "Edit saree", Plum, onEdit)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ActionRow(Icons.Outlined.ContentCopy, "Copy to another supplier", Plum, onCopy)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ActionRow(Icons.Outlined.Delete, "Delete saree", MaterialTheme.colorScheme.error, onDelete)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).height(48.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
