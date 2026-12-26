package com.saayu.collection.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Customer
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.Ledger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OwedRow(val order: SareeOrder, val customer: Customer?, val saree: Saree?, val owed: Int, val state: com.saayu.collection.domain.PayState)

class LedgerViewModel(private val c: AppContainer, private val wholesalerId: Long) : ViewModel() {
    val wholesaler: StateFlow<Wholesaler?> = c.wholesalers.observe(wholesalerId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Orders sent to this wholesaler that are not fully paid for. */
    val owing: StateFlow<List<OwedRow>> = combine(
        c.orders.observeAll(), c.customers.observeAll(), c.sarees.observe(wholesalerId), c.payments.observeAll(), c.holds.observeAll(),
    ) { orders, customers, sarees, payments, _ ->
        val paid = payments.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        orders.mapNotNull { o ->
            val saree = sarees.firstOrNull { it.id == o.sareeId } ?: return@mapNotNull null
            val owed = Ledger.owed(o, paid[o.id] ?: 0)
            if (owed > 0) OwedRow(o, customers.firstOrNull { it.id == o.customerId }, saree, owed, c.orderService.supplierState(o, paid[o.id] ?: 0)) else null
        }.sortedBy { it.order.sentToWholesalerAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _skipped = MutableStateFlow<Set<Long>>(emptySet())
    private val _method = MutableStateFlow(PayMethod.UPI)
    val method: StateFlow<PayMethod> = _method.asStateFlow()
    fun setMethod(m: PayMethod) { _method.value = m }

    /** Order ids the user has ticked off. All are ticked until the user unticks one. */
    val selected: StateFlow<Set<Long>> = combine(owing, _skipped) { rows, skipped ->
        rows.filter { it.state.payable > 0 }.map { it.order.id }.toSet() - skipped
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggle(orderId: Long) {
        _credit.value = emptyMap()
        _skipped.value = if (orderId in _skipped.value) _skipped.value - orderId else _skipped.value + orderId
    }

    val totalOwed: StateFlow<Int> = owing.combine(_method) { rows, _ -> rows.sumOf { it.owed } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val selectedTotal: StateFlow<Int> = combine(owing, selected) { rows, sel -> rows.filter { it.order.id in sel }.sumOf { it.state.payable } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** History, this month and credit come from the service the laptop uses too. */
    private val ledger: StateFlow<com.saayu.collection.data.WholesalerLedger?> = combine(c.orders.observeAll(), c.payments.observeAll()) { _, _ ->
        c.wholesalerService.ledger(wholesalerId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val history: StateFlow<List<com.saayu.collection.data.PaidRow>> = ledger.map { it?.history.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val paidThisMonth: StateFlow<Int> = ledger.map { it?.paidThisMonth ?: 0 }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Credit this wholesaler holds, offered but not used until chosen. */
    val sources: StateFlow<List<com.saayu.collection.data.MoneySource>> = combine(c.orders.observeAll(), c.payments.observeAll()) { _, _ ->
        c.orderService.money.creditSources(wholesalerId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _credit = MutableStateFlow(emptyMap<Long, Int>())
    val credit: StateFlow<Map<Long, Int>> = _credit.asStateFlow()
    fun setCredit(v: Map<Long, Int>) { _credit.value = v }

    /** Records one payment to the wholesaler for each ticked order: the chosen credit first, cash for the rest. */
    fun markPaid(onDone: () -> Unit) {
        val rows = owing.value.filter { it.order.id in selected.value }
        if (rows.isEmpty()) return
        val use = c.wholesalerService.spread(rows.map { it.order.id to it.state.payable }, _credit.value)
        viewModelScope.launch {
            if (c.wholesalerService.markPaid(wholesalerId, rows.map { it.order.id }, _method.value, use) != null) {
                _credit.value = emptyMap()
                onDone()
            }
        }
    }
}

/** What the page shows while a backup is made and after it. */
sealed interface BackupRun {
    data class Working(val step: com.saayu.collection.data.BackupManager.Step, val done: Int, val total: Int) : BackupRun
    data class Saved(val fileName: String) : BackupRun
    data class Failed(val step: com.saayu.collection.data.BackupManager.Step, val reason: String, val protect: Boolean) : BackupRun
}

/** The delete sheet for one listed file: what was found, and the passwords typed for it (never stored). */
data class Deleting(
    val record: com.saayu.collection.data.BackupRecord,
    val plan: com.saayu.collection.data.DeletePlan? = null,
    val otherPassword: String? = null,
    val password: String? = null,
    val error: String? = null,
)

/** The Backup & restore page: back up now, restore, and the last backups. */
class BackupViewModel(private val c: AppContainer) : ViewModel() {
    val history: StateFlow<List<com.saayu.collection.data.BackupRecord>> = c.settings.backupHistory
    val lastBackup: StateFlow<Long> = c.settings.lastBackupAt
    val laptopDownload: StateFlow<Long> = c.settings.lastLaptopDownload
    val folder: StateFlow<String> = c.settings.backupFolder
    val includeVideos: StateFlow<Boolean> = c.settings.backupIncludeVideos
    fun setIncludeVideos(on: Boolean) = c.settings.setBackupIncludeVideos(on)
    val reminderDays: StateFlow<Int> = c.settings.backupReminderDays
    fun setReminderDays(days: Int) = c.settings.setBackupReminderDays(days)

    var run by androidx.compose.runtime.mutableStateOf<BackupRun?>(null)
    var deleting by androidx.compose.runtime.mutableStateOf<Deleting?>(null)
        private set
    /** Null until looked at; false when a chosen folder cannot be reached. */
    var folderReachable by androidx.compose.runtime.mutableStateOf<Boolean?>(null)
        private set
    var videosHere by androidx.compose.runtime.mutableStateOf(0)
        private set

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun say(text: String) { _message.value = text }
    fun messageShown() { _message.value = null }

    fun refresh() {
        viewModelScope.launch {
            videosHere = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { c.videos.file(com.saayu.collection.data.VideoStore.DIR).listFiles()?.size ?: 0 }
            lookAtFolder()
            if (run !is BackupRun.Working) c.backupLibrary.refresh()
        }
    }

    private suspend fun lookAtFolder() {
        val chosen = folder.value
        folderReachable = if (chosen.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { c.backupFiles.folderReachable(chosen) }
    }

    fun folderName(): String = c.backupFiles.folderName(folder.value)

    fun chooseFolder(uri: Uri) {
        val problem = c.backupFiles.keepFolder(uri)
        if (problem != null) _message.value = problem else c.settings.setBackupFolder(uri.toString())
        viewModelScope.launch { lookAtFolder() }
    }

    fun canDelete(r: com.saayu.collection.data.BackupRecord) = c.backupLibrary.canDelete(r)
    fun removeFromList(uri: String) = c.backupLibrary.removeFromList(uri)

    /** Checks a chosen file; the restore screen shows what comes of it. */
    fun inspect(source: Uri) {
        viewModelScope.launch { c.restore.inspect(fromLaptop = false) { c.restoreSource(source) } }
    }

    /** Held only between choosing the password and choosing where the file goes; never stored. */
    var pendingPassword: String? = null

    /** Makes a new file in the chosen folder. A folder that cannot be used is said so; nowhere else is picked. */
    fun backupToFolder(name: String, mime: String, protect: Boolean) {
        viewModelScope.launch {
            val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { c.backupFiles.create(folder.value, name, mime) }
            if (uri == null) {
                pendingPassword = null
                lookAtFolder()
                run = BackupRun.Failed(com.saayu.collection.data.BackupManager.Step.WRITING, "The backup folder is not available.", protect)
            } else backup(Uri.parse(uri), protect)
        }
    }

    fun backup(target: Uri, protect: Boolean = false) {
        val password = pendingPassword
        pendingPassword = null
        // If the app was rebuilt in between, the password is gone: an unprotected file is never written in its place.
        if (protect && password == null) {
            _message.value = "Enter the password again, then choose the file."
            return
        }
        if (_busy.value) return
        _busy.value = true
        run = BackupRun.Working(com.saayu.collection.data.BackupManager.Step.WRITING, 0, 0)
        viewModelScope.launch {
            val result = c.backup.backup(target, if (protect) password else null) { step, done, total -> run = BackupRun.Working(step, done, total) }
            result.record?.let { c.backupLibrary.add(it) }
            run = result.error?.let { BackupRun.Failed(result.step ?: com.saayu.collection.data.BackupManager.Step.WRITING, it, protect) }
                ?: BackupRun.Saved(result.record!!.fileName)
            _busy.value = false
        }
    }

    fun check(record: com.saayu.collection.data.BackupRecord, password: String? = null) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = c.backupLibrary.check(record.uri, password) ?: "Checked: ${record.fileName} reads back correctly."
            _busy.value = false
        }
    }

    // ----- deleting -----

    fun askDelete(record: com.saayu.collection.data.BackupRecord) = plan(Deleting(record))
    fun otherPassword(password: String) { deleting?.let { plan(it.copy(otherPassword = password, plan = null)) } }
    fun ownPassword(password: String) { deleting?.let { plan(it.copy(password = password, plan = null)) } }
    fun closeDelete() { if (!_busy.value) deleting = null }

    private fun plan(state: Deleting) {
        deleting = state
        _busy.value = true
        viewModelScope.launch {
            val plan = c.backupLibrary.plan(state.record.uri, state.otherPassword, state.password)
            if (deleting != null) deleting = state.copy(plan = plan)
            _busy.value = false
        }
    }

    fun delete() {
        val state = deleting ?: return
        val accepted = state.plan as? com.saayu.collection.data.DeletePlan.Ready ?: return
        _busy.value = true
        viewModelScope.launch {
            val kept = c.backupLibrary.delete(state.record.uri, accepted, state.otherPassword, state.password)
            if (kept == null) {
                deleting = null
                _message.value = "Deleted ${state.record.fileName}"
            } else deleting = state.copy(error = kept)
            _busy.value = false
        }
    }

    /** Checks that a file from the history is still there before asking to restore it. */
    fun checkFile(record: com.saayu.collection.data.BackupRecord, onFound: (Uri) -> Unit) {
        viewModelScope.launch {
            val uri = Uri.parse(record.uri)
            if (c.backup.canRead(uri)) onFound(uri) else _message.value = "File not found. It may have been moved or deleted."
        }
    }
}

class StorageViewModel(private val c: AppContainer) : ViewModel() {
    val wholesalers: StateFlow<List<com.saayu.collection.data.WholesalerOverview>> = combine(
        c.wholesalers.observeActive(), c.sarees.observe(0), c.orders.observeAll(), c.payments.observeAll(), c.holds.observeAll(),
    ) { _, _, _, _, _ -> c.wholesalerService.manageList() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentId: StateFlow<Long> = c.settings.currentWholesalerId
    val lastBackup: StateFlow<Long> = c.settings.lastBackupAt

    data class Storage(val bytes: Long = 0, val photos: Int = 0, val trashBytes: Long = 0, val videos: Int = 0, val videoBytes: Long = 0, val labelBytes: Long = 0)
    private val _storage = MutableStateFlow(Storage())
    val storage: StateFlow<Storage> = _storage.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val all = c.sareePhotos.getAll()
            val bytes = all.sumOf { c.photos.file(it.filePath).let { f -> if (f.exists()) f.length() else 0L } }
            val videos = c.videos.file(com.saayu.collection.data.VideoStore.DIR).listFiles().orEmpty()
            val videoBytes = videos.sumOf { it.length() }
            val labelBytes = c.photos.file(com.saayu.collection.data.ParcelStore.DIR).listFiles()?.sumOf { it.length() } ?: 0L
            val trash = c.mediaCleaner.trashBytes()
            _storage.value = Storage(bytes + videoBytes + labelBytes + trash, all.size, trash, videos.size, videoBytes, labelBytes)
        }
    }

    val ownerMobile: StateFlow<String> = c.settings.ownerMobile
    fun setOwnerMobile(v: String) = c.settingsService.setOwnerMobile(v)

    fun messageShown() { _message.value = null }
}
