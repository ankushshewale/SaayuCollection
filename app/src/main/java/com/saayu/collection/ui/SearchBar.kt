package com.saayu.collection.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** The header's search icon; the box it opens is [SearchBox]. */
@Composable
fun SearchIcon(open: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.Search, contentDescription = if (open) "Close search" else "Search", tint = if (open) Plum else MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * The search box of a list screen: it slides open under the header and ✕ closes it.
 * With [focus] true it takes the keyboard once, then calls [onFocused].
 */
@Composable
fun SearchBox(
    visible: Boolean,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
    onClose: () -> Unit,
    focus: Boolean,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val requester = remember { FocusRequester() }
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(220)) + fadeIn(tween(220)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = modifier.fillMaxWidth().padding(top = 6.dp).stayAboveKeyboard().focusRequester(requester).onFocusChanged { onFocusChange(it.isFocused) },
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Muted) },
            trailingIcon = {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close search bar", tint = Muted) }
            },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
        )
        LaunchedEffect(Unit) {
            if (focus) {
                requester.requestFocus()
                onFocused()
            }
        }
    }
}
