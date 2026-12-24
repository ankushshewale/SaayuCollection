package com.saayu.collection.ui.share

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * For a composer that sits on a page: leaving the page with typed words asks first. Returns the back action
 * for the page's own back button.
 */
@Composable
fun leaveAfterAsking(state: ComposerState, onBack: () -> Unit): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    BackHandler(enabled = state.unsent && !asking) { asking = true }
    if (asking) DiscardQuestion(onKeep = { asking = false }, onDiscard = { asking = false; onBack() })
    return { if (state.unsent) asking = true else onBack() }
}
