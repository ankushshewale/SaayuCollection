package com.saayu.collection.ui

import androidx.compose.ui.composed
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.saayu.collection.AppContainer
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.theme.Amber
import com.saayu.collection.ui.theme.AmberSoft
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.GreenSoft
import com.saayu.collection.ui.theme.Grey
import com.saayu.collection.ui.theme.GreySoft

/** Creates a ViewModel that can reach the app's database and settings. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val app = LocalContext.current.applicationContext as SaayuApp
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app.container) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    TopAppBar(
        // The bar keeps one height, so the title stops growing at large text and wraps to two lines at most.
        title = {
            val grow = minOf(1f, 1.15f / androidx.compose.ui.platform.LocalDensity.current.fontScale)
            Text(title, fontWeight = FontWeight.Bold, fontSize = (22 * grow).sp, lineHeight = (26 * grow).sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        },
        actions = actions,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/**
 * Keeps the input being typed in above the keyboard: it is scrolled into view when it gets the cursor and
 * again when the keyboard opens. Every text and number input has this (see CLAUDE.md).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun Modifier.stayAboveKeyboard(): Modifier = composed {
    val into = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var focused by remember { androidx.compose.runtime.mutableStateOf(false) }
    val keyboard = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    androidx.compose.runtime.LaunchedEffect(focused, keyboard) { if (focused && keyboard > 0) into.bringIntoView() }
    bringIntoViewRequester(into).onFocusChanged { focused = it.hasFocus }
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    prefix: String? = null,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth().stayAboveKeyboard(),
        singleLine = singleLine,
        minLines = minLines,
        prefix = prefix?.let { { Text(it) } },
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(12.dp),
    )
}

/** Keeps digits only, for money and number fields. */
fun digitsOnly(text: String): String = text.filter { it.isDigit() }

@Composable
fun StatusPill(text: String, background: Color, content: Color, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(999.dp), color = background, modifier = modifier) {
        Text(
            text,
            color = content,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun SareeStatusPill(status: com.saayu.collection.data.SareeStatus) {
    when (status) {
        com.saayu.collection.data.SareeStatus.AVAILABLE -> StatusPill("Available", GreenSoft, Green)
        com.saayu.collection.data.SareeStatus.SOLD_OUT -> StatusPill("Sold out", GreySoft, Grey)
        com.saayu.collection.data.SareeStatus.NOT_POSTED -> StatusPill("Not posted yet", AmberSoft, Amber)
    }
}

@Composable
fun SectionColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}
