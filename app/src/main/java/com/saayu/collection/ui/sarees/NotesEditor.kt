package com.saayu.collection.ui.sarees

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.saayu.collection.domain.WhatsAppMarkup
import com.saayu.collection.domain.WhatsAppMarkup.Kind
import com.saayu.collection.domain.WhatsAppMarkup.LinePrefix
import com.saayu.collection.ui.theme.Plum

@Composable
private fun RowScope.ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    // Shares of the width, so they fit a 320 dp phone; icons do not grow with the text size.
    Box(Modifier.weight(1f).height(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = Plum)
    }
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

/** The row of WhatsApp style buttons, all seven always across the width. [onEdit] gets the new text and selection. */
@Composable
fun FormatToolbar(value: TextFieldValue, onEdit: (WhatsAppMarkup.Edit) -> Unit) {
    fun inline(marker: String) = onEdit(WhatsAppMarkup.toggleInline(value.text, value.selection.min, value.selection.max, marker))
    fun lines(kind: LinePrefix) = onEdit(WhatsAppMarkup.toggleLinePrefix(value.text, value.selection.min, value.selection.max, kind))
    Row(Modifier.fillMaxWidth()) {
        ToolButton(Icons.Filled.FormatBold, "Bold") { inline(WhatsAppMarkup.BOLD) }
        ToolButton(Icons.Filled.FormatItalic, "Italic") { inline(WhatsAppMarkup.ITALIC) }
        ToolButton(Icons.Filled.StrikethroughS, "Strikethrough") { inline(WhatsAppMarkup.STRIKE) }
        ToolButton(Icons.Filled.Code, "Monospace") { inline(WhatsAppMarkup.MONO) }
        ToolButton(Icons.Filled.FormatListBulleted, "Bulleted list") { lines(LinePrefix.BULLET) }
        ToolButton(Icons.Filled.FormatListNumbered, "Numbered list") { lines(LinePrefix.NUMBER) }
        ToolButton(Icons.Filled.FormatQuote, "Quote") { lines(LinePrefix.QUOTE) }
    }
}
