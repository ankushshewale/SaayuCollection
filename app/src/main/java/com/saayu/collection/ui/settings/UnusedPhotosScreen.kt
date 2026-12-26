package com.saayu.collection.ui.settings

import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInFull
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.MediaCleaner
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.ConfirmSheet
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class UnusedPhotosViewModel(private val c: AppContainer) : ViewModel() {
    data class State(
        val loading: Boolean = true,
        val unused: List<MediaCleaner.Item> = emptyList(),
        val recent: Int = 0,
        val blocked: String? = null,
        val trash: List<MediaCleaner.Item> = emptyList(),
        /** Nothing is picked until the person picks it. */
        val picked: Set<String> = emptySet(),
        val note: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    init { viewModelScope.launch { load() } }

    private suspend fun load(note: String? = null) {
        val scan = c.mediaCleaner.scan()
        val trash = c.mediaCleaner.trashed()
        _state.value = State(
            loading = false,
            unused = (scan as? MediaCleaner.Scan.Ok)?.unused.orEmpty(),
            recent = (scan as? MediaCleaner.Scan.Ok)?.recent ?: 0,
            blocked = (scan as? MediaCleaner.Scan.Blocked)?.message,
            trash = trash,
            note = note,
        )
    }

    fun toggle(path: String) = _state.update { it.copy(picked = if (path in it.picked) it.picked - path else it.picked + path) }
    fun pick(paths: Set<String>) = _state.update { it.copy(picked = paths) }

    private fun act(work: suspend () -> MediaCleaner.Outcome, say: (MediaCleaner.Outcome) -> String) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            val r = work()
            load(r.message ?: say(r))
        }
    }

    private fun count(n: Int) = if (n == 1) "1 photo" else "$n photos"
    private fun left(n: Int) = if (n > 0) " ${count(n)} left as before." else ""

    fun moveToTrash() {
        val paths = _state.value.picked
        act({ c.mediaCleaner.moveToTrash(paths) }) { "Moved ${count(it.done)} to Trash. No space is freed until Trash is emptied.${left(it.skipped)}" }
    }

    fun restore() {
        val paths = _state.value.picked
        act({ c.mediaCleaner.restore(paths) }) { "Restored ${count(it.done)}.${left(it.skipped)}" }
    }

    fun emptyTrash() {
        val paths = _state.value.trash.mapTo(mutableSetOf()) { it.path }
        act({ c.mediaCleaner.emptyTrash(paths) }) { "Deleted ${count(it.done)} and freed ${formatSize(it.bytes)}.${left(it.skipped)}" }
    }
}

/** The buttons under the photos. The app draws edge to edge, so this keeps itself above the navigation bar. */
@Composable
internal fun UnusedFooter(
    inTrash: Boolean, listed: Int, picked: Int, pickedBytes: Long, busy: Boolean,
    onPickAll: () -> Unit, onMove: () -> Unit, onRestore: () -> Unit, onEmpty: () -> Unit,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = onPickAll, modifier = Modifier.fillMaxWidth()) { Text(if (picked == listed) "Clear selection" else "Select all $listed") }
        if (inTrash) {
            val empty: @Composable (Modifier) -> Unit = { m ->
                OutlinedButton(onClick = onEmpty, enabled = !busy, modifier = m.heightIn(min = 48.dp)) { Text("Empty Trash") }
            }
            val restore: @Composable (Modifier) -> Unit = { m ->
                Button(onClick = onRestore, enabled = !busy && picked > 0, modifier = m.heightIn(min = 48.dp)) {
                    Text(if (picked == 0) "Restore" else "Restore $picked")
                }
            }
            // Side by side only when both labels fit on a line.
            if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 320f) {
                restore(Modifier.fillMaxWidth())
                empty(Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    empty(Modifier.weight(1f))
                    restore(Modifier.weight(1f))
                }
            }
        } else {
            Button(onClick = onMove, enabled = !busy && picked > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (picked == 0) "Move to Trash" else "Move $picked to Trash · ${formatSize(pickedBytes)}", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun UnusedPhotosScreen(onBack: () -> Unit) {
    val vm = appViewModel { UnusedPhotosViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()
    var inTrash by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<String?>(null) }
    var askMove by remember { mutableStateOf(false) }
    var askEmpty by remember { mutableStateOf(false) }
    val list = if (inTrash) s.trash else s.unused
    // The folder a listed path is in: Trash keeps the same names inside its own folder.
    fun shown(path: String) = if (inTrash) "${MediaCleaner.TRASH}/$path" else path
    val pickedBytes = list.filter { it.path in s.picked }.sumOf { it.bytes }

    Scaffold(
        topBar = { BackTopBar("Unused photos", onBack) },
        bottomBar = {
            if (list.isNotEmpty()) UnusedFooter(
                inTrash = inTrash, listed = list.size, picked = s.picked.size, pickedBytes = pickedBytes, busy = s.loading,
                onPickAll = { vm.pick(if (s.picked.size == list.size) emptySet() else list.mapTo(mutableSetOf()) { it.path }) },
                onMove = { askMove = true }, onRestore = vm::restore, onEmpty = { askEmpty = true },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !inTrash, onClick = { inTrash = false; vm.pick(emptySet()) }, label = { Text("Unused (${s.unused.size})") })
                FilterChip(selected = inTrash, onClick = { inTrash = true; vm.pick(emptySet()) }, label = { Text("Trash (${s.trash.size})") })
            }
            val total = formatSize(list.sumOf { it.bytes })
            Text(
                when {
                    s.loading -> "Checking the photos…"
                    inTrash && s.trash.isEmpty() -> "Trash is empty."
                    inTrash -> "$total in Trash. It still takes space on the phone until you empty Trash. Nothing is deleted by itself."
                    s.blocked != null -> s.blocked.orEmpty()
                    s.unused.isEmpty() -> "No unused photos to remove."
                    else -> "$total not used by any saree, draft, order or parcel. Tap to select."
                },
                color = Muted, fontSize = 13.sp,
            )
            if (!inTrash && !s.loading && s.recent > 0) {
                Text("${s.recent} newer than 7 days ${if (s.recent == 1) "is" else "are"} not listed.", color = Muted, fontSize = 13.sp)
            }
            s.note?.let { Text(it, color = Plum, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3), modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(list, key = { shown(it.path) }) { item ->
                    Tile(item, shown(item.path), item.path in s.picked, onToggle = { vm.toggle(item.path) }, onView = { viewing = shown(item.path) })
                }
            }
        }
    }

    viewing?.let { path ->
        Dialog(onDismissRequest = { viewing = null }) {
            PhotoImage(path, Modifier.fillMaxWidth().fillMaxHeight(0.8f).clickable { viewing = null }, maxSide = 1600, contentScale = ContentScale.Fit)
        }
    }
    if (askMove) {
        ConfirmSheet(
            title = "Move ${s.picked.size} to Trash?",
            text = "${formatSize(pickedBytes)} of photos will move to Trash. You can restore them. No space is freed until Trash is emptied.",
            confirm = "Move to Trash",
            onConfirm = { askMove = false; vm.moveToTrash() },
            onDismiss = { askMove = false },
        )
    }
    if (askEmpty) {
        ConfirmSheet(
            title = "Empty Trash?",
            text = "${if (s.trash.size == 1) "The 1 photo" else "All ${s.trash.size} photos"} in Trash (${formatSize(s.trash.sumOf { it.bytes })}) will be deleted from this phone. This cannot be undone.",
            confirm = "Delete for good",
            onConfirm = { askEmpty = false; vm.emptyTrash() },
            onDismiss = { askEmpty = false },
        )
    }
}

@Composable
private fun Tile(item: MediaCleaner.Item, path: String, picked: Boolean, onToggle: () -> Unit, onView: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.toggleable(value = picked, role = Role.Checkbox, onValueChange = { onToggle() })) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).then(if (picked) Modifier.border(3.dp, Plum, shape) else Modifier)) {
            PhotoImage(path, Modifier.fillMaxSize(), maxSide = 300)
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape)
                    .background(if (picked) PlumFill else Color.Black.copy(alpha = 0.35f)).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (picked) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(28.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onView),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.OpenInFull, contentDescription = "See photo", tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
        Text(
            listOfNotNull(if (item.isLabel) "Label" else "Saree", formatSize(item.bytes), "in use".takeIf { item.inUse }).joinToString(" · "),
            color = Muted, fontSize = 12.sp, maxLines = 1,
        )
    }
}
