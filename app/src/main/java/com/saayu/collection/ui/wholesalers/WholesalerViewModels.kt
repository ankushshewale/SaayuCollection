package com.saayu.collection.ui.wholesalers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Wholesaler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WholesalerItem(val wholesaler: Wholesaler, val sareeCount: Int)

class WholesalerListViewModel(private val c: AppContainer) : ViewModel() {
    val items: StateFlow<List<WholesalerItem>> = combine(
        c.wholesalers.observeActive(),
        c.sarees.observeCounts(),
    ) { list, counts ->
        list.map { w -> WholesalerItem(w, counts.firstOrNull { it.wholesalerId == w.id }?.count ?: 0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentId: StateFlow<Long> = c.settings.currentWholesalerId

    val totalSarees: StateFlow<Int> = c.sarees.observeCounts()
        .let { flow -> combine(flow, c.wholesalers.observeActive()) { counts, list ->
            val ids = list.map { it.id }.toSet()
            counts.filter { it.wholesalerId in ids }.sumOf { it.count }
        } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun select(id: Long) = c.settings.setCurrentWholesaler(id)
}

class EditWholesalerViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    data class Form(
        val name: String = "",
        val whatsapp: String = "",
        val deliveryDays: String = "8",
        val margin: String = "200",
        val freeShipping: Boolean = true,
    )

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var loaded: Wholesaler? = null

    init {
        if (id != 0L) {
            viewModelScope.launch {
                val w = c.wholesalers.get(id) ?: return@launch
                loaded = w
                _form.value = Form(w.name, w.whatsappNumber, w.deliveryDays.toString(), w.defaultMargin.toString(), w.freeShipping)
            }
        }
    }

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    /** Saves and returns the wholesaler id through [onDone]. */
    fun save(onDone: (Long) -> Unit) {
        val f = _form.value
        if (f.name.isBlank()) {
            _error.value = "Enter the wholesaler name"
            return
        }
        viewModelScope.launch {
            val days = f.deliveryDays.toIntOrNull() ?: 8
            val margin = f.margin.toIntOrNull() ?: 0
            // Re-read so terms saved on the Terms screen are not overwritten by this form's old copy.
            val existing = loaded?.let { c.wholesalers.get(it.id) }
            val savedId = if (existing == null) {
                val newId = c.wholesalers.insert(
                    Wholesaler(
                        name = f.name.trim(),
                        whatsappNumber = f.whatsapp.trim(),
                        deliveryDays = days,
                        defaultMargin = margin,
                        freeShipping = f.freeShipping,
                    ),
                )
                if (c.settings.currentWholesalerId.value == 0L && c.wholesalers.getActive().size == 1) {
                    c.settings.setCurrentWholesaler(newId)
                }
                newId
            } else {
                c.wholesalers.update(
                    existing.copy(
                        name = f.name.trim(),
                        whatsappNumber = f.whatsapp.trim(),
                        deliveryDays = days,
                        defaultMargin = margin,
                        freeShipping = f.freeShipping,
                    ),
                )
                existing.id
            }
            onDone(savedId)
        }
    }

    fun archive(onDone: () -> Unit) {
        val id0 = loaded?.id ?: return
        viewModelScope.launch {
            val w = c.wholesalers.get(id0) ?: return@launch
            c.wholesalers.update(w.copy(isArchived = true))
            if (c.settings.currentWholesalerId.value == w.id) c.settings.setCurrentWholesaler(0L)
            onDone()
        }
    }
}

class TermsViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text.asStateFlow()
    val name = MutableStateFlow("")
    private var loaded: Wholesaler? = null

    init {
        viewModelScope.launch {
            val w = c.wholesalers.get(id) ?: return@launch
            loaded = w
            name.value = w.name
            _text.value = w.termsText
        }
    }

    fun change(value: String) {
        _text.value = value
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            val w = loaded?.let { c.wholesalers.get(it.id) }
            if (w != null) c.wholesalers.update(w.copy(termsText = _text.value.trim()))
            onDone()
        }
    }
}
