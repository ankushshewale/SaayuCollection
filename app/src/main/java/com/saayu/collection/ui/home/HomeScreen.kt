package com.saayu.collection.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.ui.appViewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.ui.sarees.WholesalerChip
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeState(
    val wholesalerName: String = "All wholesalers",
    val totalSarees: Int = 0,
    val available: Int = 0,
    val notPosted: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(c: AppContainer) : ViewModel() {
    private val sarees = c.settings.currentWholesalerId.flatMapLatest { c.sarees.observe(it) }

    val state: StateFlow<HomeState> = combine(
        c.settings.currentWholesalerId,
        c.wholesalers.observeActive(),
        sarees,
    ) { id, wholesalers, list ->
        HomeState(
            wholesalerName = wholesalers.firstOrNull { it.id == id }?.name ?: "All wholesalers",
            totalSarees = list.size,
            available = list.count { it.status == SareeStatus.AVAILABLE },
            notPosted = list.count { it.status == SareeStatus.NOT_POSTED },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())
}

@Composable
fun HomeScreen(onSwitchWholesaler: () -> Unit, onAddSaree: () -> Unit, onOpenSarees: () -> Unit, onOpenSettings: () -> Unit) {
    val vm = appViewModel { HomeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val today = SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(Date())

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(today, color = Muted, fontSize = 13.sp)
                Text("Hello", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            WholesalerChip(state.wholesalerName, onSwitchWholesaler)
            androidx.compose.material3.IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Wholesalers and storage")
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Plum, RoundedCornerShape(20.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Saree collection", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Text("${state.totalSarees}", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Text(
                "sarees saved for ${state.wholesalerName}",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Available", state.available, Modifier.weight(1f), onOpenSarees)
            StatCard("Not posted yet", state.notPosted, Modifier.weight(1f), onOpenSarees)
        }

        Button(
            onClick = onAddSaree,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.padding(4.dp))
            Text("Add saree from WhatsApp message", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("$value", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Muted, fontSize = 13.sp)
        }
    }
}
