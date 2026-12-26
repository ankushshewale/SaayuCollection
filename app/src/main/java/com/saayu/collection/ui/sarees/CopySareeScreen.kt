package com.saayu.collection.ui.sarees

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Muted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CopySareeViewModel(private val c: AppContainer, private val sareeId: Long) : ViewModel() {
    data class Form(val target: Wholesaler? = null, val name: String = "", val code: String = "", val wholesale: String = "", val margin: String = "")

    private val _saree = MutableStateFlow<Saree?>(null)
    val saree: StateFlow<Saree?> = _saree.asStateFlow()
    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _others = MutableStateFlow<List<Wholesaler>>(emptyList())
    /** The other wholesalers the saree can be copied to. */
    val others: StateFlow<List<Wholesaler>> = _others.asStateFlow()

    init {
        viewModelScope.launch {
            val s = c.sarees.get(sareeId) ?: return@launch
            _saree.value = s
            _others.value = c.wholesalers.getActive().filter { it.id != s.wholesalerId }
            _form.value = Form(name = s.name, code = s.code, margin = s.margin.toString())
        }
    }

    fun pick(w: Wholesaler) {
        // The new wholesaler has its own price, so it starts empty. The margin starts as the wholesaler's usual one.
        _form.value = _form.value.copy(target = w, margin = w.defaultMargin.toString())
        _error.value = null
    }

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    fun save(onDone: (Long) -> Unit) {
        val s = _saree.value ?: return
        val f = _form.value
        val wholesale = f.wholesale.toIntOrNull() ?: 0
        val margin = f.margin.toIntOrNull() ?: 0
        if (f.target == null) { _error.value = "Choose the supplier to copy to"; return }
        viewModelScope.launch {
            _busy.value = true
            val (newId, error) = c.sareeService.copyTo(s.id, f.target.id, f.code, wholesale, margin, f.name)
            _busy.value = false
            if (newId == null) _error.value = error else onDone(newId)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopySareeScreen(sareeId: Long, onBack: () -> Unit, onCopied: (Long) -> Unit) {
    val vm = appViewModel(key = "copy-saree-$sareeId") { CopySareeViewModel(it, sareeId) }
    val saree by vm.saree.collectAsStateWithLifecycle()
    val others by vm.others.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val selling = (form.wholesale.toIntOrNull() ?: 0) + (form.margin.toIntOrNull() ?: 0)

    Scaffold(
        topBar = { BackTopBar("Copy to another supplier", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(enabled = !busy && others.isNotEmpty(), onClick = { vm.save(onCopied) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (busy) "Copying..." else "Copy saree", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(saree?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("A new, separate saree with the same details, colors and photos. The original and its orders do not change.", color = Muted, fontSize = 13.sp)
            if (others.isEmpty()) {
                Text("There is no other supplier yet. Add one in Suppliers first.", color = MaterialTheme.colorScheme.error)
            } else {
                Text("Copy to", color = Muted, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { w -> FilterChip(form.target?.id == w.id, { vm.pick(w) }, { Text(w.name) }) }
                }
                Field("Saree name", form.name, { v -> vm.change { it.copy(name = v) } })
                Field("Code", form.code, { v -> vm.change { it.copy(code = v) } }, supportingText = "Change it if this supplier uses another code")
                Field("Supplier cost", form.wholesale, { v -> vm.change { it.copy(wholesale = digitsOnly(v)) } }, keyboardType = KeyboardType.Number, prefix = "\u20B9",
                    supportingText = "The price this supplier charges")
                Field("Margin", form.margin, { v -> vm.change { it.copy(margin = digitsOnly(v)) } }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
                if (selling > 0) Text("Selling price ${Pricing.rupees(selling)}", fontWeight = FontWeight.SemiBold)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }
}
