package com.saayu.collection.ui.share

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.ui.ConfirmSheet
import com.saayu.collection.ui.rememberStillSheetScroll
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted

/** The question asked before typed words are thrown away. */
@Composable
fun DiscardQuestion(onKeep: () -> Unit, onDiscard: () -> Unit) = ConfirmSheet(
    "Discard your changes?", "The message you typed has not been copied or shared.",
    onDismiss = onKeep, confirm = "Discard", onConfirm = onDiscard, dismiss = "Keep editing",
)

/**
 * The composer as a sheet from the bottom. Every way of closing it (the cross, a tap outside, a swipe down,
 * Back) asks first while typed words have not been copied or shared.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerDialog(
    state: ComposerState, spec: ComposerSpec, onDismiss: () -> Unit,
    /** Set when there is something to choose first; the composer is then the second step. */
    pick: ComposerPick? = null,
    extra: @Composable () -> Unit = {},
) {
    var asking by remember { mutableStateOf(false) }
    fun close() { if (state.unsent) asking = true else onDismiss() }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { to ->
        // A swipe or an outside tap is turned back, and the question asked instead.
        if (to == SheetValue.Hidden && state.unsent) {
            asking = true
            false
        } else true
    })
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.background,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        val picking = pick != null && state.step == 0
        // Back from the second step returns to the pictures; ticks and typed words stay.
        BackHandler { if (pick != null && !picking) state.step = 0 else close() }
        val result = composerResult(state, spec)
        Column(Modifier.fillMaxHeight(0.95f).navigationBarsPadding().imePadding().padding(horizontal = 20.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // On a short screen or with large text, the title scrolls away with the rest.
            val tight = isShortScreen()
            val header: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pick != null && !picking) {
                        IconButton(onClick = { state.step = 0 }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the pictures") }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (picking) pick!!.title else spec.title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        val under = if (picking) spec.title else spec.to
                        // On a short screen the first step keeps its room for the pictures.
                        if (under.isNotBlank()) Text(under, color = Muted, fontSize = 13.sp, maxLines = if (picking && tight) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { close() }) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
            }
            if (picking) {
                // The title and Next stay; only the pictures scroll.
                header()
                pick!!.content(this)
                pick.blocker?.let { Text(it, color = Muted, fontSize = 12.sp) }
                Button(onClick = { state.step = 1 }, enabled = pick.blocker == null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (pick.blocker == null) "Next \u00B7 ${pick.chosen}" else "Next", fontWeight = FontWeight.SemiBold)
                }
            } else {
                if (!tight) header()
                Column(Modifier.weight(1f).nestedScroll(rememberStillSheetScroll()).verticalScroll(rememberScrollState())) {
                    if (tight) header()
                    ComposerBody(state, spec, result, extra)
                    if (tight) SendNote(state, spec)
                }
                ComposerFooter(state, spec, result, onShared = onDismiss)
            }
        }
        if (asking) DiscardQuestion(onKeep = { asking = false }, onDiscard = { asking = false; onDismiss() })
    }
}
