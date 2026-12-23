package com.saayu.collection

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.BackupManager
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SettingsStore
import com.saayu.collection.data.VideoStore
import com.saayu.collection.data.Saree
import com.saayu.collection.domain.Ledger
import com.saayu.collection.domain.ParsedSaree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database = Room.databaseBuilder(context, AppDatabase::class.java, "saayu.db")
        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10, AppDatabase.MIGRATION_10_11, AppDatabase.MIGRATION_11_12, AppDatabase.MIGRATION_12_13, AppDatabase.MIGRATION_13_14)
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
    val payments = database.paymentDao()
    val photos = PhotoStore(context)
    val videos = VideoStore(context)
    val backup = BackupManager(context, database, settings)
    /** The one place that saves and deletes sarees; the phone screens and the laptop view both use it. */
    val orderService = com.saayu.collection.data.OrderService(database, cart) { settings.ownerMobile.value }
    val wholesalerService = com.saayu.collection.data.WholesalerService(database)
    val settingsService = com.saayu.collection.data.SettingsService(database, settings, photos, videos, { cleanableSarees() }, { cleanOldPhotos() })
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

    /** Sold-out sarees (added over 30 days ago) that still have photos. */
    suspend fun cleanableSarees(now: Long = System.currentTimeMillis()): List<Saree> =
        sarees.soldOutBefore(Ledger.cleanCutoff(now)).filter { sareePhotos.get(it.id).isNotEmpty() || sareeVideos.get(it.id).isNotEmpty() }

    /** Deletes the photos and videos of those sarees; the sarees and their accounts are kept. Returns how many sarees were cleaned. */
    suspend fun cleanOldPhotos(): Int {
        val list = cleanableSarees()
        list.forEach { s ->
            sareePhotos.get(s.id).forEach { photos.delete(it.filePath) }
            sareePhotos.deleteForSaree(s.id)
            sareeVideos.get(s.id).forEach { videos.delete(it.filePath, it.thumbPath) }
            sareeVideos.deleteForSaree(s.id)
        }
        return list.size
    }
}

class SaayuApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (BuildConfig.DEMO) kotlinx.coroutines.runBlocking(Dispatchers.IO) { DemoData.seedIfNeeded(this@SaayuApp, container) }
        DelayedOrderWorker.schedule(this)
        CoroutineScope(Dispatchers.IO).launch {
            container.shipping.sweepShares()
            container.shipping.readPending()
        }
        CoroutineScope(Dispatchers.IO).launch {
            if (container.settings.autoCleanSoldOut.value) container.cleanOldPhotos()
        }
    }
}
