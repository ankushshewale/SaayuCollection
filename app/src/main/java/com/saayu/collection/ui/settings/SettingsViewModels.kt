package com.saayu.collection.ui.settings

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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class OwedRow(val order: SareeOrder, val customer: Customer?, val saree: Saree?, val owed: Int)
data class HistoryRow(val payment: Payment, val saree: Saree?, val customer: Customer?)

class LedgerViewModel(private val c: AppContainer, private val wholesalerId: Long) : ViewModel() {
    val wholesaler: StateFlow<Wholesaler?> = c.wholesalers.observe(wholesalerId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Orders sent to this wholesaler that are not fully paid for. */
    val owing: StateFlow<List<OwedRow>> = combine(
        c.orders.observeAll(), c.customers.observeAll(), c.sarees.observe(wholesalerId), c.payments.observeAll(),
    ) { orders, customers, sarees, payments ->
        val paid = payments.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        orders.mapNotNull { o ->
            val saree = sarees.firstOrNull { it.id == o.sareeId } ?: return@mapNotNull null
            val owed = Ledger.owed(o, paid[o.id] ?: 0)
            if (owed > 0) OwedRow(o, customers.firstOrNull { it.id == o.customerId }, saree, owed) else null
        }.sortedBy { it.order.sentToWholesalerAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _skipped = MutableStateFlow<Set<Long>>(emptySet())
    private val _method = MutableStateFlow(PayMethod.UPI)
    val method: StateFlow<PayMethod> = _method.asStateFlow()
    fun setMethod(m: PayMethod) { _method.value = m }

    /** Order ids the user has ticked off. All are ticked until the user unticks one. */
    val selected: StateFlow<Set<Long>> = combine(owing, _skipped) { rows, skipped ->
        rows.map { it.order.id }.toSet() - skipped
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggle(orderId: Long) {
        _skipped.value = if (orderId in _skipped.value) _skipped.value - orderId else _skipped.value + orderId
    }

    val totalOwed: StateFlow<Int> = owing.combine(_method) { rows, _ -> rows.sumOf { it.owed } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val selectedTotal: StateFlow<Int> = combine(owing, selected) { rows, sel -> rows.filter { it.order.id in sel }.sumOf { it.owed } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val history: StateFlow<List<HistoryRow>> = combine(
        c.orders.observeAll(), c.sarees.observe(wholesalerId), c.customers.observeAll(), c.payments.observeAll(),
    ) { orders, sarees, customers, payments ->
        val mine = orders.filter { o -> sarees.any { it.id == o.sareeId } }.associateBy { it.id }
        payments.filter { it.direction == PaymentDirection.OUT && it.orderId in mine }.sortedByDescending { it.paidAt }.map { p ->
            val o = mine.getValue(p.orderId)
            HistoryRow(p, sarees.firstOrNull { it.id == o.sareeId }, customers.firstOrNull { it.id == o.customerId })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val paidThisMonth: StateFlow<Int> = history.combine(_method) { rows, _ ->
        val start = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        rows.filter { it.payment.paidAt >= start }.sumOf { it.payment.amount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Records one payment to the wholesaler for each ticked order, for what is still owed on it. */
    fun markPaid(onDone: () -> Unit) {
        val rows = owing.value.filter { it.order.id in selected.value }
        if (rows.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            rows.forEach { c.payments.insert(Payment(orderId = it.order.id, direction = PaymentDirection.OUT, amount = it.owed, method = _method.value, paidAt = now)) }
            onDone()
        }
    }
}

data class WholesalerOwed(val wholesaler: Wholesaler, val sareeCount: Int, val owed: Int)

/** The Backup & restore page: back up now, restore, and the last backups. */
class BackupViewModel(private val c: AppContainer) : ViewModel() {
    val history: StateFlow<List<com.saayu.collection.data.BackupRecord>> = c.settings.backupHistory
    val lastBackup: StateFlow<Long> = c.settings.lastBackupAt
    val includeVideos: StateFlow<Boolean> = c.settings.backupIncludeVideos
    fun setIncludeVideos(on: Boolean) = c.settings.setBackupIncludeVideos(on)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun backup(target: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = c.backup.backup(target)
            result.record?.let { c.settings.addBackup(it); c.settings.setLastBackup(it.time) }
            _message.value = result.error ?: "Backup saved"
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

    fun restore(source: Uri, onRestored: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val error = c.backup.restore(source)
            _busy.value = false
            if (error == null) {
                c.settings.setCurrentWholesaler(0L)
                onRestored()
            } else {
                _message.value = error
            }
        }
    }

    fun messageShown() { _message.value = null }
}

class StorageViewModel(private val c: AppContainer) : ViewModel() {
    val wholesalers: StateFlow<List<WholesalerOwed>> = combine(
        c.wholesalers.observeActive(), c.sarees.observe(0), c.orders.observeAll(), c.payments.observeAll(),
    ) { list, sarees, orders, payments ->
        val paid = payments.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        list.map { w ->
            val mine = sarees.filter { it.wholesalerId == w.id }
            val ids = mine.map { it.id }.toSet()
            WholesalerOwed(w, mine.size, orders.filter { it.sareeId in ids }.sumOf { Ledger.owed(it, paid[it.id] ?: 0) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentId: StateFlow<Long> = c.settings.currentWholesalerId
    val autoClean: StateFlow<Boolean> = c.settings.autoCleanSoldOut
    val lastBackup: StateFlow<Long> = c.settings.lastBackupAt

    data class Storage(val bytes: Long = 0, val photos: Int = 0, val cleanableSarees: Int = 0)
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
            val videoBytes = c.videos.file(com.saayu.collection.data.VideoStore.DIR).listFiles()?.sumOf { it.length() } ?: 0L
            _storage.value = Storage(bytes + videoBytes, all.size, c.cleanableSarees().size)
        }
    }

    fun setAutoClean(on: Boolean) = c.settings.setAutoClean(on)

    val ownerMobile: StateFlow<String> = c.settings.ownerMobile
    fun setOwnerMobile(v: String) = c.settings.setOwnerMobile(v.filter { it.isDigit() || it == '+' || it == ' ' }.take(16))

    fun cleanNow() {
        viewModelScope.launch {
            val n = c.cleanOldPhotos()
            _message.value = if (n == 0) "Nothing to clean" else "Removed photos of $n sold-out ${if (n == 1) "saree" else "sarees"}"
            refresh()
        }
    }

    fun backup(target: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = c.backup.backup(target)
            result.record?.let { c.settings.addBackup(it); c.settings.setLastBackup(it.time) }
            _message.value = result.error ?: "Backup saved"
            _busy.value = false
        }
    }

    /** Replaces all data from the backup. Calls [onRestored] when the app must restart. */
    fun restore(source: Uri, onRestored: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val error = c.backup.restore(source)
            _busy.value = false
            if (error == null) {
                c.settings.setCurrentWholesaler(0L)
                onRestored()
            } else {
                _message.value = error
            }
        }
    }

    fun messageShown() { _message.value = null }
}
