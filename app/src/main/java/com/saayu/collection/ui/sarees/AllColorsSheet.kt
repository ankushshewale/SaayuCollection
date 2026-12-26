package com.saayu.collection.ui.sarees

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.ColorPhotoGrid
import com.saayu.collection.ui.ColorTile
import com.saayu.collection.ui.ColorViewer
import com.saayu.collection.ui.ColumnSwitch
import com.saayu.collection.ui.rememberStillSheetScroll
import com.saayu.collection.ui.theme.Muted

/** "See all colors" on the saree detail: tap a photo to show it on the saree screen, or its cart button to add that color. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllColorsSheet(tiles: List<ColorTile>, current: String, onShow: (ColorTile) -> Unit, onAdd: ((ColorTile) -> Unit)?, onDismiss: () -> Unit) {
    val settings = (LocalContext.current.applicationContext as SaayuApp).container.settings
    var columns by remember { mutableStateOf(settings.colorColumns) }
    var viewing by remember { mutableStateOf<ColorTile?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("All colors", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (current.isBlank()) "${tiles.size} colors" else "Showing: $current", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                ColumnSwitch(columns) { columns = it; settings.colorColumns = it }
            }
            ColorPhotoGrid(
                tiles, columns, picked = { it == current }, ticks = false, onTap = onShow, onExpand = { viewing = it },
                modifier = Modifier.weight(1f, fill = false).nestedScroll(rememberStillSheetScroll()), onAdd = onAdd,
            )
        }
    }
    viewing?.let { start ->
        ColorViewer(
            tiles, start, buttonText = { "Show on saree screen" }, picked = { false },
            onPick = { viewing = null; onShow(it) }, onClose = { viewing = null },
            onAdd = onAdd?.let { add -> { tile: ColorTile -> viewing = null; add(tile) } },
        )
    }
}
