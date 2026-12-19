package com.saayu.collection.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        Wholesaler::class,
        Saree::class,
        SareePhoto::class,
        SareeColor::class,
        Customer::class,
        SareeOrder::class,
        Payment::class,
        MessageTemplate::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wholesalerDao(): WholesalerDao
    abstract fun sareeDao(): SareeDao
    abstract fun sareePhotoDao(): SareePhotoDao
    abstract fun sareeColorDao(): SareeColorDao
    abstract fun messageTemplateDao(): MessageTemplateDao
}
