package com.saayu.collection.ui.sarees

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import com.saayu.collection.data.AppText
import com.saayu.collection.data.MessageTemplate
import com.saayu.collection.domain.CustomerMessage
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Saree
import com.saayu.collection.data.ColorSource
import com.saayu.collection.data.SareeColor
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.SareeVideo
import com.saayu.collection.data.VideoStore
import com.saayu.collection.domain.SareeColors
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SareeSort(val label: String) {
    NEWEST("Newest first"),
    PRICE_LOW("Price: low to high"),
    PRICE_HIGH("Price: high to low"),
    NAME("Name A to Z"),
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
    private val _sort = MutableStateFlow(SareeSort.NEWEST)
    val sort: StateFlow<SareeSort> = _sort.asStateFlow()

    val totalCount: StateFlow<Int> = allSarees.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val sarees: StateFlow<List<Saree>> = combine(allSarees, _query, _sort) { list, q, sort ->
        val text = q.trim()
        val matches = list.filter { s ->
            text.isEmpty() || s.name.contains(text, ignoreCase = true) || s.code.contains(text, ignoreCase = true)
        }
        when (sort) {
            SareeSort.NEWEST -> matches
            SareeSort.PRICE_LOW -> matches.sortedBy { it.sellingPrice }
            SareeSort.PRICE_HIGH -> matches.sortedByDescending { it.sellingPrice }
            SareeSort.NAME -> matches.sortedBy { it.name.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setSort(value: SareeSort) {
        _sort.value = value
    }

    /** Marks the chosen sarees sold out. */
    fun markSold(ids: Set<Long>) {
        viewModelScope.launch {
            allSarees.value.filter { it.id in ids }.forEach { c.sarees.update(it.copy(status = SareeStatus.SOLD_OUT)) }
        }
    }

    /**
     * Photos and Status caption for the chosen sarees, in list order. With several sarees the
     * captions are joined with a divider line. Never includes the price.
     */
    fun statusShare(ids: Set<Long>, onReady: (List<Pair<java.io.File, String>>) -> Unit) {
        viewModelScope.launch {
            val chosen = sarees.value.filter { it.id in ids }
            val items = mutableListOf<Pair<java.io.File, String>>()
            for (s in chosen) {
                val names = c.sareeColors.observe(s.id).first().map { it.colorName }.distinct()
                val caption = CustomerMessage.statusCaption(s.name, s.code, emptyList(), s.notes)
                val files = c.sareePhotos.observe(s.id).first().map { c.photos.file(it.filePath) } +
                    c.sareeVideos.observe(s.id).first().map { c.videos.file(it.filePath) }
                items += files.filter { it.exists() }.map { it to caption }
            }
            onReady(items)
        }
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

    /** A video on the form. id is 0 until it has been saved to the database. */
    data class VideoItem(val id: Long, val path: String, val thumbPath: String, val durationMs: Long, val sizeBytes: Long)

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos: StateFlow<List<VideoItem>> = _videos.asStateFlow()
    private val removedVideos = mutableListOf<VideoItem>()

    /** A color chip on the form. hex is "#RRGGBB" or empty for a name the user typed. */
    data class ColorItem(val name: String, val hex: String, val source: ColorSource, val photoPath: String = "")

    private val _colors = MutableStateFlow<List<ColorItem>>(emptyList())
    val colors: StateFlow<List<ColorItem>> = _colors.asStateFlow()
    private val _detected = MutableStateFlow<List<ColorItem>>(emptyList())

    /** Colors found in the photos that are not chosen yet, each with the photo it came from. */
    val suggestions: StateFlow<List<ColorItem>> = combine(_detected, _colors) { d, chosen ->
        d.filter { s -> chosen.none { it.name.equals(s.name, ignoreCase = true) && it.photoPath == s.photoPath } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var hadSavedColors = false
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
            _videos.value = c.sareeVideos.get(sareeId).map { VideoItem(it.id, it.filePath, it.thumbPath, it.durationMs, it.sizeBytes) }
            _colors.value = c.sareeColors.get(sareeId).map { ColorItem(it.colorName, it.colorHex, it.source, it.photoPath) }
            hadSavedColors = _colors.value.isNotEmpty()
            // Colors detected before they were tied to photos are worked out again, photo by photo.
            _colors.value = _colors.value.filterNot { it.photoPath.isEmpty() && it.source == ColorSource.SUGGESTED }
            val photoList = _photos.value
            viewModelScope.launch {
                photoList.filter { p -> _colors.value.none { it.photoPath == p.path } }
                    .forEach { addDetected(it.path, c.photos.colorShares(it.path)) }
            }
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
            // Photos and videos shared from WhatsApp are copied in like picked ones.
            val sharedPhotos = c.pendingSharedPhotos
            val sharedVideos = c.pendingSharedVideos
            c.pendingSharedPhotos = emptyList()
            c.pendingSharedVideos = emptyList()
            addPhotos(sharedPhotos)
            addVideos(sharedVideos)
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
                if (path == null) failed++ else {
                    _photos.value = _photos.value + PhotoItem(0, path)
                    addDetected(path, c.photos.colorShares(path))
                }
            }
            _importing.value = false
            if (failed > 0) _error.value = "$failed photo(s) could not be read"
        }
    }

    /** Copies the picked videos as they are (no compression) into the app folder and adds them to the form. */
    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _importing.value = true
            var failed = 0
            for (uri in uris) {
                val v = c.videos.import(uri)
                if (v == null) failed++ else _videos.value = _videos.value + VideoItem(0, v.path, v.thumbPath, v.durationMs, v.sizeBytes)
            }
            _importing.value = false
            if (failed > 0) _error.value = "$failed video(s) could not be read"
        }
    }

    fun removeVideo(item: VideoItem) {
        _videos.value = _videos.value - item
        if (item.id == 0L) c.videos.delete(item.path, item.thumbPath) else removedVideos += item
    }

    private fun addDetected(path: String, found: List<com.saayu.collection.data.PhotoStore.ColorShare>) {
        val items = found.map { ColorItem(it.color.name, SareeColors.hexString(it.color.hex), ColorSource.SUGGESTED, path) }
        _detected.value = _detected.value.filter { it.photoPath != path } + items
        // The main color of the photo starts out chosen, and a second one when it is also large.
        found.take(2).forEachIndexed { i, f -> if (i == 0 || f.share >= 0.25f) addColor(items[i]) }
    }

    fun addColor(item: ColorItem) {
        if (_colors.value.none { it.name.equals(item.name, ignoreCase = true) && it.photoPath == item.photoPath }) _colors.value = _colors.value + item
    }

    /** Adds a color to a photo by name; known names get their swatch, other names are kept as typed. */
    fun addColorByName(name: String, photoPath: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val known = SareeColors.byName(clean)
        addColor(
            if (known != null) ColorItem(known.name, SareeColors.hexString(known.hex), ColorSource.TYPED, photoPath)
            else ColorItem(clean, "", ColorSource.TYPED, photoPath),
        )
    }

    fun removeColor(item: ColorItem) {
        _colors.value = _colors.value - item
    }

    fun removePhoto(item: PhotoItem) {
        _photos.value = _photos.value - item
        _colors.value = _colors.value.filter { it.photoPath != item.path }
        _detected.value = _detected.value.filter { it.photoPath != item.path }
        if (item.id == 0L) c.photos.delete(item.path) else removedPhotos += item
    }

    fun makeCover(item: PhotoItem) {
        _photos.value = listOf(item) + (_photos.value - item)
    }

    override fun onCleared() {
        // Leaving without saving: forget the photos copied during this visit.
        if (!saved) {
            _photos.value.filter { it.id == 0L }.forEach { c.photos.delete(it.path) }
            _videos.value.filter { it.id == 0L }.forEach { c.videos.delete(it.path, it.thumbPath) }
        }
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
                removedVideos.forEach {
                    c.sareeVideos.delete(it.id)
                    c.videos.delete(it.path, it.thumbPath)
                }
                removedVideos.clear()
                _videos.value = _videos.value.mapIndexed { index, v ->
                    if (v.id == 0L) {
                        val newId = c.sareeVideos.insert(SareeVideo(sareeId = id, filePath = v.path, thumbPath = v.thumbPath, durationMs = v.durationMs, sizeBytes = v.sizeBytes, sortOrder = index))
                        v.copy(id = newId)
                    } else {
                        c.sareeVideos.setOrder(v.id, index)
                        v
                    }
                }
                c.sareeColors.deleteForSaree(id)
                _colors.value.forEach {
                    c.sareeColors.insert(SareeColor(sareeId = id, colorName = it.name, colorHex = it.hex, source = it.source, photoPath = it.photoPath))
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

    val wholesalerNumber = MutableStateFlow("")
    val wholesalerName = MutableStateFlow("")

    /** The wholesaler's terms and conditions, shared separately from the price message. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val terms: StateFlow<String> = c.appTexts.observe(AppText.TERMS)
        .map { it?.value.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** The customer message for this saree, from the wholesaler's template. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val message: StateFlow<String> = saree.filterNotNull().flatMapLatest { s ->
        combine(
            c.sareeColors.observe(s.id),
            c.appTexts.observe(AppText.TEMPLATE),
        ) { colors, template ->
            CustomerMessage.render(
                CustomerMessage.normalize(template?.value),
                s.name, s.code, s.sellingPrice, colors.map { it.colorName }.distinct(), "", CustomerMessage.detailsOf(s.notes),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** Full paths of the photos, for sharing. */
    fun photoFiles(): List<java.io.File> = photos.value.map { c.photos.file(it.filePath) }.filter { it.exists() }

    /** Photos to share for the chosen colors: those colors' photos, or all photos if a typed (photo-less) color is chosen. */
    fun photoFilesFor(chosen: List<SareeColor>): List<java.io.File> {
        if (chosen.isEmpty() || chosen.any { it.photoPath.isBlank() }) return photoFiles()
        val paths = chosen.map { it.photoPath }.toSet()
        return photos.value.filter { it.filePath in paths }.map { c.photos.file(it.filePath) }.filter { it.exists() }
    }

    val colors: StateFlow<List<SareeColor>> = c.sareeColors.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val photos: StateFlow<List<SareePhoto>> = c.sareePhotos.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videos: StateFlow<List<SareeVideo>> = c.sareeVideos.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Full paths of the videos that are on the phone, for sharing. */
    fun videoFiles(): List<java.io.File> = videos.value.map { c.videos.file(it.filePath) }.filter { it.exists() }

    fun videoFile(v: SareeVideo): java.io.File = c.videos.file(v.filePath)

    fun photoFile(path: String): java.io.File = c.photos.file(path)

    init {
        viewModelScope.launch {
            val s = c.sarees.get(sareeId) ?: return@launch
            val w = c.wholesalers.get(s.wholesalerId)
            wholesalerName.value = w?.name.orEmpty()
            wholesalerNumber.value = w?.whatsappNumber.orEmpty()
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
            c.sareeVideos.get(s.id).forEach { c.videos.delete(it.filePath, it.thumbPath) }
            c.sarees.delete(s)
            onDone()
        }
    }
}

class TemplateViewModel(private val c: AppContainer, private val sareeId: Long) : ViewModel() {
    private val _value = MutableStateFlow(TextFieldValue(CustomerMessage.DEFAULT_TEMPLATE))
    val value: StateFlow<TextFieldValue> = _value.asStateFlow()
    private val _preview = MutableStateFlow("")
    val preview: StateFlow<String> = _preview.asStateFlow()
    val wholesalerId = MutableStateFlow(0L)
    val wholesalerName = MutableStateFlow("")

    private var saree: Saree? = null
    private var colors: List<String> = emptyList()
    private var terms = ""
    private var existingId = 0L

    init {
        viewModelScope.launch {
            // The sample saree is used for the preview when this is opened from Settings.
            val s = c.sarees.get(sareeId)
                ?: Saree(wholesalerId = 0, name = "Soft Georgette saree", code = "AB1234", wholesalePrice = 800, margin = 150)
            saree = s
            colors = if (s.id != 0L) c.sareeColors.get(s.id).map { it.colorName }.distinct() else listOf("Navy Blue")
            _value.value = TextFieldValue(CustomerMessage.normalize(c.appTexts.get(AppText.TEMPLATE)?.value))
            // Pick up terms edited on the Terms screen while this screen stays open.
            launch {
                c.appTexts.observe(AppText.TERMS).collect {
                    terms = it?.value.orEmpty()
                    termsLines.value = termsCount()
                    refresh()
                }
            }
            refresh()
        }
    }

    private fun refresh() {
        val s = saree ?: return
        _preview.value = CustomerMessage.render(_value.value.text, s.name, s.code, s.sellingPrice, colors, "", CustomerMessage.detailsOf(s.notes))
    }

    fun change(v: TextFieldValue) {
        _value.value = v
        refresh()
    }

    /** Puts {key} where the cursor is, replacing any selected text. */
    fun insert(key: String) {
        val v = _value.value
        val token = "{$key}"
        val start = v.selection.min
        _value.value = TextFieldValue(v.text.replaceRange(start, v.selection.max, token), TextRange(start + token.length))
        refresh()
    }

    val termsLines = MutableStateFlow(0)

    fun termsCount(): Int = terms.lines().count { it.isNotBlank() }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            c.appTexts.put(AppText(AppText.TEMPLATE, _value.value.text))
            onDone()
        }
    }
}
