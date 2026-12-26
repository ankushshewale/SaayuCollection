package com.saayu.collection.ui.sarees

import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.launch

/**
 * A formatted text as it sits on a page: a styled preview with Edit. Typing happens in [FocusedEditor],
 * so the box never grows under the keyboard and the style buttons cannot scroll away.
 *
 * [open] and [onOpenChange] let the screen open the editor itself; without them the field looks after it.
 */
@Composable
fun FormattedField(
    text: String,
    onChange: (String) -> Unit,
    title: String = "Details",
    label: String = title,
    open: Boolean? = null,
    onOpenChange: (Boolean) -> Unit = {},
    showPreview: Boolean = true,
    notice: @Composable (current: String, replace: (String) -> Unit) -> Unit = { _, _ -> },
) {
    var own by rememberSaveable { mutableStateOf(false) }
    val isOpen = open ?: own
    fun set(to: Boolean) { own = to; onOpenChange(to) }
    // Kept after the editor closes, so it reopens with the cursor where it was left.
    var last by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }

    if (showPreview) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { set(true) }) { Text("Edit") }
        }
        Surface(
            shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Edit") { set(true) },
        ) {
            if (text.isBlank()) Text("Tap to write", color = Muted, modifier = Modifier.padding(12.dp))
            else MarkupText(text, Modifier.padding(12.dp))
        }
    }
    if (isOpen) {
        // The cursor stays where it was unless the words were changed somewhere else since.
        val start = if (last.text == text) last else TextFieldValue(text, TextRange(text.length))
        FocusedEditor(
            title = title, initial = start, source = text,
            onChange = { value -> val typed = value.text != last.text; last = value; if (typed) onChange(value.text) },
            onDone = { set(false) },
            notice = notice,
        )
    }
}

/**
 * The full screen editor for any WhatsApp formatted text: a short bar, the text scrolling by itself,
 * and the style buttons resting on the keyboard. Back hides the keyboard first, then does the same as
 * Done. Nothing is ever discarded here; it only hands the words back through [onChange].
 *
 * [source] is the screen's own copy, taken up if it arrives before anything was typed (a slow load).
 * [notice] sits above the buttons and may replace the words; [extras] may put text in at the cursor.
 */
@Composable
fun FocusedEditor(
    title: String,
    initial: TextFieldValue,
    source: String,
    onChange: (TextFieldValue) -> Unit,
    onDone: () -> Unit,
    notice: @Composable (current: String, replace: (String) -> Unit) -> Unit = { _, _ -> },
    extras: @Composable (insert: (String) -> Unit) -> Unit = {},
) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        FullScreenWindow()
        // The words live here while the editor is open: a value passed in from outside can lag behind the typing.
        var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(initial) }
        var touched by remember { mutableStateOf(false) }
        var preview by rememberSaveable { mutableStateOf(false) }
        fun update(new: TextFieldValue) {
            if (new.text != value.text) touched = true
            value = new
            onChange(new)
        }
        LaunchedEffect(source) {
            if (!touched && source != value.text) value = TextFieldValue(source, TextRange(source.length))
        }

        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val window = LocalWindowInfo.current
        // Once when the editor (or Edit after Preview) appears and its window can take the keyboard.
        var ask by remember { mutableStateOf(true) }
        LaunchedEffect(window.isWindowFocused, preview) {
            if (ask && !preview && window.isWindowFocused) {
                focus.requestFocus()
                keyboard?.show()
                ask = false
            }
        }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                // The title stops growing before it pushes Done off a narrow screen; the words being typed do not.
                val cap = minOf(LocalDensity.current.fontScale, 1.3f) / LocalDensity.current.fontScale
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp * cap, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${value.text.length} characters", color = Muted, fontSize = 12.sp * cap, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = {
                        preview = !preview
                        if (preview) keyboard?.hide() else ask = true
                    }) {
                        Icon(if (preview) Icons.Filled.Edit else Icons.Filled.Visibility, contentDescription = if (preview) "Back to editing" else "Preview", tint = Plum)
                    }
                    TextButton(onClick = onDone) { Text("Done", fontWeight = FontWeight.Bold, fontSize = 15.sp * cap) }
                }
                HorizontalDivider()
                if (preview) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) { MarkupText(value.text) }
                } else {
                    BasicTextField(
                        value = value,
                        onValueChange = ::update,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 23.sp),
                        cursorBrush = SolidColor(Plum),
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                            .focusRequester(focus).semantics { contentDescription = title },
                    )
                }
                notice(value.text) { new ->
                    update(TextFieldValue(new, TextRange(value.selection.max.coerceAtMost(new.length))))
                }
                if (!preview) {
                    extras { token ->
                        val s = value.selection.min
                        update(TextFieldValue(value.text.replaceRange(s, value.selection.max, token), TextRange(s + token.length)))
                    }
                    HorizontalDivider()
                    FormatToolbar(value) { e -> update(TextFieldValue(e.text, TextRange(e.selStart, e.selEnd))) }
                }
            }
        }
    }
}

/**
 * Makes the window of the dialog it is called in cover the whole screen and never be resized, so that
 * insets (status and navigation bars, keyboard) apply to its content as they do on a page. Left alone, a
 * dialog is shrunk or pushed by the keyboard and its bottom row is lost.
 */
@Composable
fun FullScreenWindow() {
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    val bars = MaterialTheme.colorScheme.background.toArgb()
    SideEffect {
        dialogWindow?.run {
            @Suppress("DEPRECATION") // Android 14 still paints the bars with these.
            run { statusBarColor = bars; navigationBarColor = bars }
            addFlags(
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR or
                    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
            )
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { fitInsetsTypes = 0 }
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            WindowCompat.getInsetsController(this, view).run {
                isAppearanceLightStatusBars = true
                isAppearanceLightNavigationBars = true
            }
        }
    }
}
