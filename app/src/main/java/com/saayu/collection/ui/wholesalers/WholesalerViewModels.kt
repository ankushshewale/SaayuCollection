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
import kotlinx.coroutines.flow.mapLatest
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

/** The Manage list: each wholesaler with the credit they hold and what is owed. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class WholesalerManageViewModel(private val c: AppContainer) : ViewModel() {
    val items = combine(c.wholesalers.observeAll(), c.sarees.observeCounts(), c.orders.observeAll(), c.payments.observeAll()) { _, _, _, _ -> }
        .mapLatest { c.wholesalerService.manageList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val currentId: StateFlow<Long> = c.settings.currentWholesalerId
}

class EditWholesalerViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    data class Form(
        val name: String = "",
        val whatsapp: String = "",
        val deliveryDays: String = "6",
        val margin: String = "200",
        val freeShipping: Boolean = true,
    )

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var loaded: Wholesaler? = null

    private val _nameArchived = MutableStateFlow<com.saayu.collection.data.WholesalerResult.NameArchived?>(null)
    /** Set when the name typed belongs to an archived wholesaler, to offer reactivating it. */
    val nameArchived: StateFlow<com.saayu.collection.data.WholesalerResult.NameArchived?> = _nameArchived.asStateFlow()

    fun useAnotherName() {
        _nameArchived.value = null
    }

    fun reactivateNamed(onDone: (Long) -> Unit) {
        val other = _nameArchived.value ?: return
        _nameArchived.value = null
        viewModelScope.launch {
            when (val r = c.wholesalerService.reactivate(other.id)) {
                is com.saayu.collection.data.WholesalerResult.Saved -> onDone(r.id)
                is com.saayu.collection.data.WholesalerResult.Invalid -> _error.value = r.message
                else -> _error.value = "A supplier with this name already exists"
            }
        }
    }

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
            _error.value = "Enter the supplier name"
            return
        }
        viewModelScope.launch {
            val draft = com.saayu.collection.data.WholesalerDraft(
                id = loaded?.id ?: 0L, name = f.name, whatsapp = f.whatsapp, deliveryDays = f.deliveryDays.toIntOrNull() ?: 6,
                margin = f.margin.toIntOrNull() ?: 0, freeShipping = f.freeShipping,
            )
            when (val r = c.wholesalerService.save(draft)) {
                is com.saayu.collection.data.WholesalerResult.Invalid -> _error.value = r.message
                is com.saayu.collection.data.WholesalerResult.NameArchived -> _nameArchived.value = r
                is com.saayu.collection.data.WholesalerResult.NameTaken -> _error.value = "A supplier called ${r.name} already exists"
                is com.saayu.collection.data.WholesalerResult.Saved -> {
                    if (draft.id == 0L && c.settings.currentWholesalerId.value == 0L && c.wholesalers.getActive().size == 1) c.settings.setCurrentWholesaler(r.id)
                    onDone(r.id)
                }
            }
        }
    }

    /** Money this wholesaler still holds, to warn before archiving. */
    suspend fun creditHeld(): Int = loaded?.id?.let { c.wholesalerService.ledger(it)?.credit } ?: 0

    fun archive(onDone: () -> Unit) {
        val id0 = loaded?.id ?: return
        viewModelScope.launch {
            if (c.wholesalerService.archive(id0)) {
                if (c.settings.currentWholesalerId.value == id0) c.settings.setCurrentWholesaler(0L)
                onDone()
            }
        }
    }
}

/** The terms and conditions, one text for the whole app. */
class TermsViewModel(private val c: AppContainer, @Suppress("unused") private val id: Long) : ViewModel() {
    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text.asStateFlow()

    /** Whether the words differ from what is saved. */
    val unsaved = MutableStateFlow(false)
    private var savedText = ""

    init {
        viewModelScope.launch {
            savedText = c.appTexts.get(com.saayu.collection.data.AppText.TERMS)?.value.orEmpty()
            _text.value = savedText
        }
    }

    fun change(value: String) {
        _text.value = value
        unsaved.value = value.trim() != savedText.trim()
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            c.settingsService.saveTerms(_text.value)
            savedText = _text.value
            unsaved.value = false
            onDone()
        }
    }
}
