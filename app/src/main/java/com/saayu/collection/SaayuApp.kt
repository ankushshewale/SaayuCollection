package com.saayu.collection

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.BackupManager
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SettingsStore
import com.saayu.collection.data.VideoStore
import com.saayu.collection.domain.ParsedSaree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database = Room.databaseBuilder(context, AppDatabase::class.java, "saayu.db")
        .addMigrations(*AppDatabase.ALL_MIGRATIONS)
        .build()
    val settings = SettingsStore(context)
    val wholesalers = database.wholesalerDao()
    val sarees = database.sareeDao()
    val sareePhotos = database.sareePhotoDao()
    val sareeVideos = database.sareeVideoDao()
    val sareeColors = database.sareeColorDao()
    val templates = database.messageTemplateDao()
    val appTexts = database.appTextDao()
    val customers = database.customerDao()
    val addresses = database.addressDao()
    val orders = database.orderDao()
    val orderItems = database.orderItemDao()
    val cart = com.saayu.collection.data.CartStore(database.cartDao(), sarees)

    /** The Orders filter Home asks for; the Orders tab applies it once when it opens. */
    var pendingOrderFilter: com.saayu.collection.ui.orders.OrderFilter? = null

    /** A customer chosen before the cart (from the customer screen); checkout starts with them. */
    var cartCustomerId: Long = 0L

    val catalogueHandoff = com.saayu.collection.domain.CatalogueHandoff()
    val payments = database.paymentDao()
    val holds = database.holdDao()
    val photos = PhotoStore(context)
    val videos = VideoStore(context)
    val backup = BackupManager(context, database, settings)
    val restore: com.saayu.collection.data.RestoreManager =
        com.saayu.collection.data.RestoreManager(context, database, onSafetyCopy = { backupLibrary.add(it) })
    val backupFiles = com.saayu.collection.data.DocumentBackupFiles(context.applicationContext)
    val backupLibrary: com.saayu.collection.data.BackupLibrary by lazy {
        val app = context.applicationContext
        com.saayu.collection.data.BackupLibrary(
            backupFiles, { settings.backupHistory.value }, settings::setBackups, settings::setLastBackup, { settings.backupFolder.value },
            app.filesDir, java.io.File(app.cacheDir, "verify"),
            restoreBusy = { restore.frozen || com.saayu.collection.data.RestoreStartup.swap(app).journal() != null },
            safetyNeeded = { java.io.File(app.filesDir, com.saayu.collection.data.RestoreStartup.KEPT).listFiles()?.isNotEmpty() == true },
        )
    }
    private val resolver = context.applicationContext.contentResolver
    fun restoreSource(uri: android.net.Uri) = resolver.openInputStream(uri)
    /** The one place that saves and deletes sarees; the phone screens and the laptop view both use it. */
    val orderService = com.saayu.collection.data.OrderService(database, cart) { settings.ownerMobile.value }
    val composeService = com.saayu.collection.data.ComposeService(database, orderService) { settings.ownerMobile.value }
    val wholesalerService = com.saayu.collection.data.WholesalerService(database)
    val settingsService = com.saayu.collection.data.SettingsService(database, settings, photos, videos)
    val mediaCleaner by lazy { com.saayu.collection.data.MediaCleaner(context, database, { shareIntake.busy.value.isNotEmpty() }) }
    val homeService = com.saayu.collection.data.HomeService(database)
    val customerService = com.saayu.collection.data.CustomerService(database)
    val sareeService = com.saayu.collection.data.SareeService(database, photos, videos, com.saayu.collection.data.WebUploads(context))
    val inbox = com.saayu.collection.data.InboxService(database, photos, videos, sareeService)
    val shareIntake by lazy { com.saayu.collection.data.ShareIntake(context.applicationContext, inbox) }

    val shipping = com.saayu.collection.data.ShippingService(
        database, orderService, com.saayu.collection.data.ParcelStore(context), inbox, com.saayu.collection.data.MlKitLabelReader(com.saayu.collection.data.ParcelStore(context)),
        { settings.ownerMobile.value },
    )

    /** Hands the parsed WhatsApp message from the paste screen to the add-saree screen. */
    var pendingDraft: ParsedSaree? = null

    /** Set by the Catalogue's + button: the wholesaler the next new saree starts with. 0 means the app-wide one. */
    var addSareeWholesaler: Long = 0L

    /** "Add saree now" from a saved share: copies of its files, already in the app, for the add-saree screen. */
    var pendingStagedShare: com.saayu.collection.data.StagedForSaree? = null
}

class SaayuApp : Application() {
    lateinit var container: AppContainer
        private set
    /** A failed restore whose previous data could not be put back: the app shows only that. */
    var restoreBroken = false
        private set

    override fun onCreate() {
        super.onCreate()
        // Android remembers an app's night mode, so a choice saved earlier has to be overridden, not just ignored.
        if (com.saayu.collection.data.Appearance.LIGHT_ONLY) com.saayu.collection.data.Appearance.LIGHT.apply(this)
        // Before anything opens the database: carry out a prepared restore, or put the previous data back.
        restoreBroken = com.saayu.collection.data.RestoreStartup.run(this) == com.saayu.collection.data.RestoreStartup.Outcome.BROKEN
        container = AppContainer(this)
        container.settings.appearance.value.apply(this)
        // Nothing may open or change the data while the previous copy still has to be put back.
        if (restoreBroken) return
        if (BuildConfig.DEMO) kotlinx.coroutines.runBlocking(Dispatchers.IO) { DemoData.seedIfNeeded(this@SaayuApp, container) }
        DelayedOrderWorker.schedule(this)
        CoroutineScope(Dispatchers.IO).launch {
            // Settles which suppliers count as old, before anything new is added.
            container.database.withTransaction { com.saayu.collection.data.SupplierLock.check(container.database) }
            com.saayu.collection.data.RestoreStartup.finish(this@SaayuApp)
            container.shipping.sweepShares()
            container.shipping.readPending()
        }
    }
}
