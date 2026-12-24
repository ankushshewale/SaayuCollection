package com.saayu.collection.ui.sarees

import com.saayu.collection.ui.stayAboveKeyboard
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.domain.WhatsAppMarkup
import com.saayu.collection.domain.WhatsAppMarkup.Kind
import com.saayu.collection.domain.WhatsAppMarkup.LinePrefix
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** The saree details box with a WhatsApp style toolbar and a preview of how it will look. */
@Composable
fun NotesEditor(notes: String, label: String = "Details", minLines: Int = 5, onChange: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(notes)) }
    // What this editor itself reported. It comes back a moment later, by when more may have been typed.
    val typed = remember { LinkedHashSet<String>() }
    // The saree loads after the screen opens, so pick up text that arrives from outside.
    LaunchedEffect(notes) {
        if (notes != value.text && notes !in typed) {
            value = TextFieldValue(notes, TextRange(notes.length))
            typed.clear()
        }
    }
    fun report(text: String) {
        typed.add(text)
        if (typed.size > 200) typed.remove(typed.first())
        onChange(text)
    }
    fun apply(edit: WhatsAppMarkup.Edit) {
        value = TextFieldValue(edit.text, TextRange(edit.selStart, edit.selEnd))
        report(edit.text)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) Text(label, fontWeight = FontWeight.SemiBold)
        FormatToolbar(value) { apply(it) }
        OutlinedTextField(
            value = value,
            onValueChange = {
                value = it
                if (it.text != notes) report(it.text)
            },
            modifier = Modifier.fillMaxWidth().stayAboveKeyboard(),
            minLines = minLines,
            shape = RoundedCornerShape(12.dp),
            supportingText = { Text("Select text, then tap a style. Shared exactly like this on WhatsApp.") },
        )
        if (WhatsAppMarkup.parse(value.text).spans.isNotEmpty() || value.text.lines().any { it.startsWith("- ") || it.startsWith("> ") }) {
            Text("Preview", color = Muted, fontSize = 12.sp)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) { MarkupText(value.text, Modifier.padding(12.dp)) }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label, tint = Plum) }
}

/** Shows text with WhatsApp styles applied. List and quote starts are shown as typed. */
@Composable
fun MarkupText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    /** Told whether the text was cut off at [maxLines]. */
    onOverflow: (Boolean) -> Unit = {},
) {
    val styled = remember(text) { toAnnotated(text) }
    Text(styled, modifier = modifier, color = MaterialTheme.colorScheme.onSurface, maxLines = maxLines, onTextLayout = { onOverflow(it.hasVisualOverflow) }, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

private fun toAnnotated(text: String): AnnotatedString {
    val parsed = WhatsAppMarkup.parse(text)
    return buildAnnotatedString {
        append(parsed.text)
        parsed.spans.forEach { span ->
            val style = when (span.kind) {
                Kind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                Kind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                Kind.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                Kind.MONO -> SpanStyle(fontFamily = FontFamily.Monospace)
            }
            addStyle(style, span.start, span.end)
        }
    }
}

/** The row of WhatsApp style buttons. [onEdit] gets the new text and selection. */
@Composable
fun FormatToolbar(value: TextFieldValue, onEdit: (WhatsAppMarkup.Edit) -> Unit) {
    fun inline(marker: String) = onEdit(WhatsAppMarkup.toggleInline(value.text, value.selection.min, value.selection.max, marker))
    fun lines(kind: LinePrefix) = onEdit(WhatsAppMarkup.toggleLinePrefix(value.text, value.selection.min, value.selection.max, kind))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        ToolButton(Icons.Filled.FormatBold, "Bold") { inline(WhatsAppMarkup.BOLD) }
        ToolButton(Icons.Filled.FormatItalic, "Italic") { inline(WhatsAppMarkup.ITALIC) }
        ToolButton(Icons.Filled.StrikethroughS, "Strikethrough") { inline(WhatsAppMarkup.STRIKE) }
        ToolButton(Icons.Filled.Code, "Monospace") { inline(WhatsAppMarkup.MONO) }
        ToolButton(Icons.Filled.FormatListBulleted, "Bulleted list") { lines(LinePrefix.BULLET) }
        ToolButton(Icons.Filled.FormatListNumbered, "Numbered list") { lines(LinePrefix.NUMBER) }
        ToolButton(Icons.Filled.FormatQuote, "Quote") { lines(LinePrefix.QUOTE) }
    }
}
