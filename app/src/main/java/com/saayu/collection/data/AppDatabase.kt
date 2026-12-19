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
        AppText::class,
    ],
    version = 4,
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
    abstract fun appTextDao(): AppTextDao

    companion object {
        /** Each color can belong to one photo. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saree_color ADD COLUMN photoPath TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Terms and the customer message become one setting for the whole app; keep what was saved. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `app_text` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
                db.execSQL("INSERT INTO app_text (`key`, `value`) SELECT 'terms', termsText FROM wholesaler WHERE termsText != '' ORDER BY id LIMIT 1")
                db.execSQL("INSERT INTO app_text (`key`, `value`) SELECT 'template', body FROM message_template ORDER BY id LIMIT 1")
            }
        }

        /** Orders gain an expected delivery date and an issue note. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE orders ADD COLUMN expectedAt INTEGER")
                db.execSQL("ALTER TABLE orders ADD COLUMN issueNote TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
