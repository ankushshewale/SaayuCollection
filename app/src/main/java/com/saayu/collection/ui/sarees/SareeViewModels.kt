package com.saayu.collection.ui.sarees

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.ParsedSaree
import com.saayu.collection.domain.WhatsAppParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SareeFilter(val label: String) {
    ALL("All"),
    AVAILABLE("Available"),
    SOLD_OUT("Sold out"),
    NOT_POSTED("Not posted yet"),
}

@OptIn(ExperimentalCoroutinesApi::class)
class SareesViewModel(private val c: AppContainer) : ViewModel() {
    val currentId: StateFlow<Long> = c.settings.currentWholesalerId

    val wholesalerName: StateFlow<String> = combine(currentId, c.wholesalers.observeActive()) { id, list ->
        list.firstOrNull { it.id == id }?.name ?: "All wholesalers"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "All wholesalers")

    private val allSarees: StateFlow<List<Saree>> = currentId
        .flatMapLatest { c.sarees.observe(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Cover photo path for each saree that has photos, keyed by saree id. */
    val covers: StateFlow<Map<Long, String>> = c.sareePhotos.observeAll()
        .map { photos -> photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _filter = MutableStateFlow(SareeFilter.ALL)
    val filter: StateFlow<SareeFilter> = _filter.asStateFlow()

    val totalCount: StateFlow<Int> = allSarees.combine(_query) { list, _ -> list.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val availableCount: StateFlow<Int> = allSarees.combine(_query) { list, _ ->
        list.count { it.status == SareeStatus.AVAILABLE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val sarees: StateFlow<List<Saree>> = combine(allSarees, _query, _filter) { list, q, f ->
        list.filter { s ->
            val matchesFilter = when (f) {
                SareeFilter.ALL -> true
                SareeFilter.AVAILABLE -> s.status == SareeStatus.AVAILABLE
                SareeFilter.SOLD_OUT -> s.status == SareeStatus.SOLD_OUT
                SareeFilter.NOT_POSTED -> s.status == SareeStatus.NOT_POSTED
            }
            val text = q.trim()
            val matchesQuery = text.isEmpty() ||
                s.name.contains(text, ignoreCase = true) ||
                s.code.contains(text, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setFilter(value: SareeFilter) {
        _filter.value = value
    }
}

class PasteMessageViewModel(private val c: AppContainer) : ViewModel() {
    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text.asStateFlow()

    fun change(value: String) {
        _text.value = value
    }

    /** Reads the message and keeps the result for the add-saree screen. */
    fun readMessage(): ParsedSaree {
        val parsed = WhatsAppParser.parse(_text.value)
        c.pendingDraft = parsed
        return parsed
    }

    fun skip() {
        c.pendingDraft = null
    }
}

class AddSareeViewModel(private val c: AppContainer, private val sareeId: Long) : ViewModel() {
    data class Form(
        val name: String = "",
        val code: String = "",
        val price: String = "",
        val margin: String = "",
        val notes: String = "",
        val status: SareeStatus = SareeStatus.NOT_POSTED,
        val wholesalerId: Long = 0,
    ) {
        val sellingPrice: Int? get() {
            val p = price.toIntOrNull() ?: return null
            return p + (margin.toIntOrNull() ?: 0)
        }
    }

    /** A photo on the form. id is 0 until it has been saved to the database. */
    data class PhotoItem(val id: Long, val path: String)

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _photos = MutableStateFlow<List<PhotoItem>>(emptyList())
    val photos: StateFlow<List<PhotoItem>> = _photos.asStateFlow()
    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()
    private val removedPhotos = mutableListOf<PhotoItem>()
    private var saved = false
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _readFromMessage = MutableStateFlow(false)
    val readFromMessage: StateFlow<Boolean> = _readFromMessage.asStateFlow()

    val wholesalers: StateFlow<List<Wholesaler>> = c.wholesalers.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var createdAt: Long = System.currentTimeMillis()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (sareeId != 0L) {
            val s = c.sarees.get(sareeId) ?: return
            createdAt = s.createdAt
            _photos.value = c.sareePhotos.get(sareeId).map { PhotoItem(it.id, it.filePath) }
            _form.value = Form(
                name = s.name,
                code = s.code,
                price = s.wholesalePrice.toString(),
                margin = s.margin.toString(),
                notes = s.notes,
                status = s.status,
                wholesalerId = s.wholesalerId,
            )
        } else {
            val list = c.wholesalers.getActive()
            val current = c.settings.currentWholesalerId.value
            val wholesaler = list.firstOrNull { it.id == current } ?: list.firstOrNull()
            val draft = c.pendingDraft
            c.pendingDraft = null
            _readFromMessage.value = draft != null
            _form.value = Form(
                name = draft?.name.orEmpty(),
                code = draft?.code.orEmpty(),
                price = draft?.price?.toString().orEmpty(),
                margin = (wholesaler?.defaultMargin ?: 200).toString(),
                notes = draft?.notes.orEmpty(),
                status = if (draft?.inStock == false) SareeStatus.SOLD_OUT else SareeStatus.NOT_POSTED,
                wholesalerId = wholesaler?.id ?: 0,
            )
        }
    }

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    /** Compresses and copies the picked photos into the app folder, then adds them to the form. */
    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _importing.value = true
            var failed = 0
            for (uri in uris) {
                val path = c.photos.import(uri)
                if (path == null) failed++ else _photos.value = _photos.value + PhotoItem(0, path)
            }
            _importing.value = false
            if (failed > 0) _error.value = "$failed photo(s) could not be read"
        }
    }

    fun removePhoto(item: PhotoItem) {
        _photos.value = _photos.value - item
        if (item.id == 0L) c.photos.delete(item.path) else removedPhotos += item
    }

    fun makeCover(item: PhotoItem) {
        _photos.value = listOf(item) + (_photos.value - item)
    }

    override fun onCleared() {
        // Leaving without saving: forget the photos copied during this visit.
        if (!saved) _photos.value.filter { it.id == 0L }.forEach { c.photos.delete(it.path) }
    }

    fun save(onDone: (Long) -> Unit) {
        val f = _form.value
        val price = f.price.toIntOrNull()
        when {
            f.wholesalerId == 0L -> _error.value = "Choose a wholesaler"
            f.name.isBlank() -> _error.value = "Enter the saree name"
            price == null -> _error.value = "Enter the wholesale price"
            else -> viewModelScope.launch {
                val code = f.code.trim()
                if (code.isNotEmpty() && c.sarees.countSameCode(f.wholesalerId, code, sareeId) > 0) {
                    _error.value = "A saree with code $code already exists for this wholesaler"
                    return@launch
                }
                val saree = Saree(
                    id = sareeId,
                    wholesalerId = f.wholesalerId,
                    name = f.name.trim(),
                    code = code,
                    wholesalePrice = price,
                    margin = f.margin.toIntOrNull() ?: 0,
                    status = f.status,
                    notes = f.notes.trim(),
                    createdAt = createdAt,
                )
                val id = if (sareeId == 0L) c.sarees.insert(saree) else {
                    c.sarees.update(saree)
                    sareeId
                }
                removedPhotos.forEach {
                    c.sareePhotos.delete(it.id)
                    c.photos.delete(it.path)
                }
                removedPhotos.clear()
                _photos.value = _photos.value.mapIndexed { index, p ->
                    if (p.id == 0L) {
                        val newId = c.sareePhotos.insert(SareePhoto(sareeId = id, filePath = p.path, isCompressed = true, sortOrder = index))
                        p.copy(id = newId)
                    } else {
                        c.sareePhotos.setOrder(p.id, index)
                        p
                    }
                }
                saved = true
                onDone(id)
            }
        }
    }
}

class SareeDetailViewModel(private val c: AppContainer, private val sareeId: Long) : ViewModel() {
    val saree: StateFlow<Saree?> = c.sarees.observeOne(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val wholesalerName = MutableStateFlow("")

    val photos: StateFlow<List<SareePhoto>> = c.sareePhotos.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val s = c.sarees.get(sareeId) ?: return@launch
            wholesalerName.value = c.wholesalers.get(s.wholesalerId)?.name.orEmpty()
        }
    }

    fun setStatus(status: SareeStatus) {
        val s = saree.value ?: return
        viewModelScope.launch { c.sarees.update(s.copy(status = status)) }
    }

    fun delete(onDone: () -> Unit) {
        val s = saree.value ?: return
        viewModelScope.launch {
            // Rows go with the saree (cascade); the files need removing by hand.
            c.sareePhotos.get(s.id).forEach { c.photos.delete(it.filePath) }
            c.sarees.delete(s)
            onDone()
        }
    }
}
