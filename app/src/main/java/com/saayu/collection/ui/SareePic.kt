package com.saayu.collection.ui

import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.OrderPic
import com.saayu.collection.domain.ItemPic
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** A saree's thumbnail, with a neutral block when it has no photo. [count] above 1 is shown on it. */
@Composable
fun SareeThumb(path: String?, count: Int = 1, width: Int = 56) {
    Box {
        val shape = Modifier.size(width.dp, (width * 9 / 7).dp).clip(RoundedCornerShape(8.dp))
        val blank: @Composable () -> Unit = {
            Box(shape.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Text("No photo", color = Muted, fontSize = 9.sp, textAlign = TextAlign.Center)
            }
        }
        if (path == null) blank() else PhotoImage(path, shape, maxSide = 240, onMissing = blank)
        if (count > 1) {
            Text(
                "\u00D7$count", color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd).background(PlumFill, RoundedCornerShape(8.dp)).padding(horizontal = 5.dp),
            )
        }
    }
}

@Composable
fun MainPhotoNote(mainOnly: Boolean) {
    if (mainOnly) Text(ItemPic.MAIN_ONLY_NOTE, color = Muted, fontSize = 11.sp)
}

/** The sarees of one order, for rows and dialogs that only know its number. */
@Composable
fun orderPics(orderId: Long): List<OrderPic> {
    val app = LocalContext.current.applicationContext as SaayuApp
    val pics by produceState(emptyList<OrderPic>(), orderId) { value = app.container.orderService.orderPics(orderId) }
    return pics
}

/** One thumbnail for a whole order: its first saree, with the number of sarees on it. */
@Composable
fun OrderPicThumb(orderId: Long, width: Int = 48) {
    val pics = orderPics(orderId)
    SareeThumb(pics.firstOrNull()?.pic?.path, pics.sumOf { it.quantity }, width)
}
