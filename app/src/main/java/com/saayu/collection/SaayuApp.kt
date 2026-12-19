package com.saayu.collection

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SettingsStore
import com.saayu.collection.domain.ParsedSaree

class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "saayu.db")
        .addMigrations(AppDatabase.MIGRATION_1_2)
        .build()
    val settings = SettingsStore(context)
    val wholesalers = db.wholesalerDao()
    val sarees = db.sareeDao()
    val sareePhotos = db.sareePhotoDao()
    val sareeColors = db.sareeColorDao()
    val templates = db.messageTemplateDao()
    val customers = db.customerDao()
    val orders = db.orderDao()
    val payments = db.paymentDao()
    val photos = PhotoStore(context)

    /** Hands the parsed WhatsApp message from the paste screen to the add-saree screen. */
    var pendingDraft: ParsedSaree? = null
}

class SaayuApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
