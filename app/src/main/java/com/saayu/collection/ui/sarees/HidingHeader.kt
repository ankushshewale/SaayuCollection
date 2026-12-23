package com.saayu.collection.ui.sarees

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A header over a grid or list: its [fold] part slides away on scrolling down and returns on scrolling up, while its
 * [bar] part stays. The grid keeps a top padding of the whole [height], so nothing under it ever jumps.
 */
class HidingHeaderState(private val first: () -> Pair<Int, Int>, private val density: Density, private val hidden: State<Float>, awayState: MutableState<Boolean>) {
    var away by awayState
        private set
    private var foldPx by mutableIntStateOf(0)
    private var barPx by mutableIntStateOf(0)
    var held = false
    private var travelled = 0f
    private val threshold = with(density) { 24.dp.toPx() }

    /** The room the whole header takes; the grid's top padding. */
    val height: Dp get() = with(density) { (foldPx + barPx).toDp() }
    val slide: Modifier = Modifier.offset { IntOffset(0, -(foldPx * hidden.value).roundToInt()) }
    val fold: Modifier = Modifier.onSizeChanged { foldPx = it.height }.graphicsLayer { alpha = 1f - hidden.value }
    val bar: Modifier = Modifier.onSizeChanged { barPx = it.height }

    /** For a list whose headings stick to its top: the same slide, giving the room back instead of covering it. */
    val collapse: Modifier = Modifier.clipToBounds().layout { measurable, constraints ->
        val content = measurable.measure(constraints)
        foldPx = content.height
        val shown = (content.height * (1f - hidden.value)).roundToInt()
        layout(content.width, shown) { content.placeWithLayer(0, shown - content.height) { alpha = 1f - hidden.value } }
    }

    fun show() {
        travelled = 0f
        away = false
    }

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val step = consumed.y
            if (step == 0f) return Offset.Zero
            travelled = if ((step < 0) == (travelled < 0)) travelled + step else step
            if (travelled < -threshold && !held && first().let { (item, offset) -> item > 0 || offset > foldPx }) away = true
            else if (travelled > threshold) away = false
            return Offset.Zero
        }
    }
}

/** [hold] keeps the header open: while typing, choosing a filter or selecting. */
@Composable
fun rememberHidingHeader(grid: LazyGridState, hold: Boolean): HidingHeaderState =
    rememberHidingHeader(grid, hold) { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }

@Composable
fun rememberHidingHeader(list: LazyListState, hold: Boolean): HidingHeaderState =
    rememberHidingHeader(list, hold) { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }

@Composable
private fun rememberHidingHeader(scroll: Any, hold: Boolean, first: () -> Pair<Int, Int>): HidingHeaderState {
    val density = LocalDensity.current
    val away = remember { mutableStateOf(false) }
    // Follows the phone's animation setting: with animations off it jumps straight there.
    val hidden = animateFloatAsState(if (away.value) 1f else 0f, tween(240), label = "header")
    val state = remember(scroll, density) { HidingHeaderState(first, density, hidden, away) }
    state.held = hold
    LaunchedEffect(state, hold) { if (hold) state.show() }
    LaunchedEffect(state) {
        snapshotFlow { first() == (0 to 0) }.collect { if (it) state.show() }
    }
    return state
}
