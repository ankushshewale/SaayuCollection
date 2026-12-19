package com.saayu.collection.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wholesalerDao(): WholesalerDao
    abstract fun sareeDao(): SareeDao
    abstract fun sareePhotoDao(): SareePhotoDao
    abstract fun sareeColorDao(): SareeColorDao
    abstract fun messageTemplateDao(): MessageTemplateDao
    abstract fun customerDao(): CustomerDao
    abstract fun orderDao(): OrderDao
    abstract fun paymentDao(): PaymentDao

    companion object {
        /** Orders gain an expected delivery date and an issue note. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE orders ADD COLUMN expectedAt INTEGER")
                db.execSQL("ALTER TABLE orders ADD COLUMN issueNote TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
