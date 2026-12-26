package com.saayu.collection.ui.sarees

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import com.saayu.collection.data.AppText
import com.saayu.collection.data.MessageTemplate
import com.saayu.collection.domain.CatalogueFilter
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
import java.time.LocalDate
import java.time.ZoneId

enum class SareeSort(val label: String) {
    NEWEST("Newest first"),
    PRICE_LOW("Price: low to high"),
    PRICE_HIGH("Price: high to low"),
    NAME("Name A to Z"),
}

/** The Catalogue list. Its filters are its own and last while the app is running; nothing is saved. */
class SareesViewModel(private val c: AppContainer) : ViewModel() {
    val wholesalers: StateFlow<List<Wholesaler>> = c.wholesalers.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Every saree with its color names, newest first. */
    val items: StateFlow<List<CatalogueFilter.Item>> =
        combine(c.sarees.observeListed(0L), c.sareeColors.observeAll()) { sarees, colors ->
            val names = colors.groupBy { it.sareeId }
            sarees.map { s -> CatalogueFilter.Item(s, names[s.id].orEmpty().map { it.colorName }.distinct()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Cover photo path for each saree that has photos, keyed by saree id. */
    val covers: StateFlow<Map<Long, String>> = c.sareePhotos.observeAll()
        .map { photos -> photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _filters = MutableStateFlow(CatalogueFilter.Filters())
    val filters: StateFlow<CatalogueFilter.Filters> = _filters.asStateFlow()
    private val _sort = MutableStateFlow(SareeSort.NEWEST)
    val sort: StateFlow<SareeSort> = _sort.asStateFlow()

    val sarees: StateFlow<List<Saree>> = combine(items, _filters, _sort) { list, f, sort ->
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val matches = list.filter { CatalogueFilter.matches(it, f, today, zone) }.map { it.saree }
        when (sort) {
            SareeSort.NEWEST -> matches
            SareeSort.PRICE_LOW -> matches.sortedBy { it.sellingPrice }
            SareeSort.PRICE_HIGH -> matches.sortedByDescending { it.sellingPrice }
            SareeSort.NAME -> matches.sortedBy { it.name.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Called as the Catalogue comes on screen: after Home, start on the wholesaler chosen there. */
    fun followHome() {
        _filters.value = c.catalogueHandoff.apply(_filters.value, c.settings.currentWholesalerId.value)
    }

    fun setFilters(value: CatalogueFilter.Filters) {
        _filters.value = value
    }

    fun clearFilters() {
        _filters.value = CatalogueFilter.Filters()
    }

    /** A saree added from the Catalogue starts with the wholesaler being looked at, if one is chosen. */
    fun prepareAdd() {
        c.addSareeWholesaler = _filters.value.wholesalerId
    }

    fun setSort(value: SareeSort) {
        _sort.value = value
    }

    /** Marks the chosen sarees sold out. */
    fun markSold(ids: Set<Long>) {
        viewModelScope.launch { c.sareeService.markSold(ids) }
    }

    /** The chosen sarees that have a photo, each with its photo files, in list order. */
    fun statusShare(ids: Set<Long>, onReady: (List<Pair<com.saayu.collection.data.Saree, List<java.io.File>>>) -> Unit) {
        viewModelScope.launch {
            val chosen = sarees.value.filter { it.id in ids }
            onReady(chosen.mapNotNull { s ->
                val files = c.sareePhotos.observe(s.id).first().map { c.photos.file(it.filePath) }.filter { it.exists() }
                if (files.isEmpty()) null else s to files
            })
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

    /** The name of the supplier a saree with orders belongs to; null while the supplier can be changed. */
    private val _lockedTo = MutableStateFlow<String?>(null)
    val lockedTo: StateFlow<String?> = _lockedTo.asStateFlow()
    private var stagedShareId = 0L

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (sareeId != 0L) {
            val s = c.sarees.get(sareeId) ?: return
            createdAt = s.createdAt
            if (c.sareeService.inOrders(sareeId)) _lockedTo.value = c.wholesalers.get(s.wholesalerId)?.name.orEmpty()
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
            val wholesaler = list.firstOrNull { it.id == c.addSareeWholesaler }
                ?: list.firstOrNull { it.id == current } ?: list.firstOrNull()
            c.addSareeWholesaler = 0
            val staged = c.pendingStagedShare
            c.pendingStagedShare = null
            val draft = staged?.text?.takeIf { it.isNotBlank() }?.let { WhatsAppParser.parse(it) } ?: c.pendingDraft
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
            // Photos and videos shared from WhatsApp: the form gets its own copies, and the saved share
            // stays until the saree is saved, so nothing is lost if the form is closed or the app is killed.
            if (staged != null) {
                stagedShareId = staged.draftId
                _videos.value = staged.videos.map { VideoItem(0, it.path, it.thumbPath, it.durationMs, it.sizeBytes) }
                _photos.value = staged.photoPaths.map { PhotoItem(0, it) }
                staged.photoPaths.forEach { addDetected(it, c.photos.colorShares(it)) }
            }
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
        found.take(2).forEachIndexed { i, f -> if (com.saayu.collection.domain.ColorChoice.startsChosen(i, f.share)) addColor(items[i]) }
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

    /** A picked picture waiting for "Replace" or "Cancel". */
    data class Replacement(val old: PhotoItem, val path: String, val inOrders: Boolean)

    private val _replacement = MutableStateFlow<Replacement?>(null)
    val replacement: StateFlow<Replacement?> = _replacement.asStateFlow()

    /** Copies the picked picture and offers it beside the old one. Nothing on the form changes yet. */
    fun pickReplacement(old: PhotoItem, uri: Uri) {
        viewModelScope.launch {
            _importing.value = true
            val path = c.photos.import(uri)
            val inOrders = sareeId != 0L && old.id != 0L && c.orderItems.usesSaree(sareeId)
            _importing.value = false
            if (path == null) _error.value = "That photo could not be read"
            else {
                cancelReplacement()
                _replacement.value = Replacement(old, path, inOrders)
            }
        }
    }

    fun cancelReplacement() {
        _replacement.value?.let { c.photos.delete(it.path) }
        _replacement.value = null
    }

    /** The new picture takes the old one's place and color labels. The old file goes only when the save succeeds. */
    fun confirmReplacement() {
        val r = _replacement.value ?: return
        _replacement.value = null
        val at = _photos.value.indexOf(r.old)
        if (at < 0) {
            c.photos.delete(r.path)
            return
        }
        _photos.value = _photos.value.toMutableList().also { it[at] = PhotoItem(0, r.path) }
        // A second swap in the same edit still starts from the saved photo.
        val from = replaced.entries.firstOrNull { it.value == r.old.path }?.key ?: r.old.path
        replaced[from] = r.path
        _colors.value = _colors.value.map { if (it.photoPath == r.old.path) it.copy(photoPath = r.path) else it }
        _detected.value = _detected.value.filter { it.photoPath != r.old.path }
        _error.value = null
        if (r.old.id == 0L) c.photos.delete(r.old.path) else removedPhotos += r.old
        // Colors in the new picture are only offered: the labels stay as they were.
        viewModelScope.launch {
            val found = c.photos.colorShares(r.path)
            _detected.value = _detected.value.filter { it.photoPath != r.path } +
                found.map { ColorItem(it.color.name, SareeColors.hexString(it.color.hex), ColorSource.SUGGESTED, r.path) }
        }
    }

    private val replaced = mutableMapOf<String, String>()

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
        _replacement.value?.let { c.photos.delete(it.path) }
        if (!saved) {
            _photos.value.filter { it.id == 0L }.forEach { c.photos.delete(it.path) }
            _videos.value.filter { it.id == 0L }.forEach { c.videos.delete(it.path, it.thumbPath) }
        }
    }

    fun save(onDone: (Long) -> Unit) {
        val f = _form.value
        viewModelScope.launch {
            val draft = com.saayu.collection.data.SareeDraft(
                id = sareeId,
                wholesalerId = f.wholesalerId,
                name = f.name,
                code = f.code,
                price = f.price.toIntOrNull(),
                margin = f.margin.toIntOrNull() ?: 0,
                status = f.status,
                notes = f.notes,
                photoPaths = _photos.value.map { it.path },
                colors = _colors.value.map { com.saayu.collection.data.ColorDraft(it.name, it.hex, it.source, it.photoPath) },
                replaced = replaced.toMap(),
                videos = _videos.value.map { com.saayu.collection.data.VideoDraft(it.path, it.thumbPath, it.durationMs, it.sizeBytes) },
            )
            when (val r = c.sareeService.save(draft)) {
                is com.saayu.collection.data.SaveResult.Invalid -> _error.value = r.message
                com.saayu.collection.data.SaveResult.Conflict -> _error.value = "This saree was changed. Close and open it again."
                is com.saayu.collection.data.SaveResult.Saved -> {
                    removedPhotos.clear()
                    removedVideos.clear()
                    saved = true
                    if (stagedShareId != 0L) c.inbox.delete(stagedShareId)
                    onDone(r.id)
                }
            }
        }
    }
}

class SareeDetailViewModel(private val c: AppContainer, private val sareeId: Long) : ViewModel() {
    val saree: StateFlow<Saree?> = c.sarees.observeOne(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val wholesalerNumber = MutableStateFlow("")
    val wholesalerName = MutableStateFlow("")

    /** Null until known. An archived wholesaler's saree can be looked at, not shared or sold. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val archived: StateFlow<Boolean?> = saree.filterNotNull().flatMapLatest { c.wholesalers.observe(it.wholesalerId) }
        .map { it?.isArchived == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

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
            c.appTexts.observe(AppText.TERMS),
        ) { colors, template, terms ->
            CustomerMessage.render(
                CustomerMessage.normalize(template?.value),
                s.name, s.code, s.sellingPrice, colors.map { it.colorName }.distinct(), terms?.value.orEmpty(), CustomerMessage.detailsOf(s.notes),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val colors: StateFlow<List<SareeColor>> = c.sareeColors.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val photos: StateFlow<List<SareePhoto>> = c.sareePhotos.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videos: StateFlow<List<SareeVideo>> = c.sareeVideos.observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    /** When this saree was posted to Status, newest first. */
    val posts: StateFlow<List<com.saayu.collection.data.StatusPost>> = c.database.statusPostDao().observe(sareeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun markPosted() {
        viewModelScope.launch { c.sareeService.logPosted(setOf(sareeId)) }
    }

    fun removePost(postId: Long) {
        viewModelScope.launch { c.sareeService.removePost(sareeId, postId) }
    }

    fun delete(onDone: () -> Unit) {
        val s = saree.value ?: return
        viewModelScope.launch {
            c.sareeService.delete(s.id)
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
            savedText = CustomerMessage.normalize(c.appTexts.get(AppText.TEMPLATE)?.value)
            _value.value = TextFieldValue(savedText)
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
        _preview.value = CustomerMessage.render(_value.value.text, s.name, s.code, s.sellingPrice, colors, terms, CustomerMessage.detailsOf(s.notes))
    }

    fun change(v: TextFieldValue) {
        _value.value = v
        unsaved.value = v.text != savedText
        refresh()
    }

    val termsLines = MutableStateFlow(0)

    fun termsCount(): Int = terms.lines().count { it.isNotBlank() }

    /** Whether the words differ from what is saved. */
    val unsaved = MutableStateFlow(false)
    private var savedText = CustomerMessage.DEFAULT_TEMPLATE

    /** Why the last save was refused. */
    val problem = MutableStateFlow<String?>(null)

    fun reset() {
        change(TextFieldValue(CustomerMessage.DEFAULT_TEMPLATE))
        save { }
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            val words = _value.value.text
            problem.value = c.settingsService.saveTemplate(words)
            if (problem.value == null) {
                savedText = words
                unsaved.value = _value.value.text != words
                onDone()
            }
        }
    }
}
