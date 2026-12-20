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
        SareeVideo::class,
        Customer::class,
        SareeOrder::class,
        CartItem::class,
        OrderItem::class,
        Payment::class,
        MessageTemplate::class,
        AppText::class,
    ],
    version = 8,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wholesalerDao(): WholesalerDao
    abstract fun sareeDao(): SareeDao
    abstract fun sareePhotoDao(): SareePhotoDao
    abstract fun sareeVideoDao(): SareeVideoDao
    abstract fun sareeColorDao(): SareeColorDao
    abstract fun messageTemplateDao(): MessageTemplateDao
    abstract fun customerDao(): CustomerDao
    abstract fun orderDao(): OrderDao
    abstract fun cartDao(): CartDao
    abstract fun orderItemDao(): OrderItemDao
    abstract fun paymentDao(): PaymentDao
    abstract fun appTextDao(): AppTextDao

    companion object {
        /** The cart is kept on the phone. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cart_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sareeId` INTEGER NOT NULL, " +
                        "`colorName` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `unitPrice` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`sareeId`) REFERENCES `saree`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cart_item_sareeId` ON `cart_item` (`sareeId`)")
            }
        }

        /** Orders can hold several sarees. Every existing order becomes an order with one item. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `order_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `orderId` INTEGER NOT NULL, " +
                        "`sareeId` INTEGER NOT NULL, `colorName` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `unitPrice` INTEGER NOT NULL, " +
                        "`unitWholesalePrice` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`orderId`) REFERENCES `orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`sareeId`) REFERENCES `saree`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_order_item_orderId` ON `order_item` (`orderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_order_item_sareeId` ON `order_item` (`sareeId`)")
                db.execSQL(
                    "INSERT INTO order_item (orderId, sareeId, colorName, quantity, unitPrice, unitWholesalePrice) " +
                        "SELECT id, sareeId, colorName, 1, sellingPrice, wholesalePrice FROM orders",
                )
            }
        }

        /** Customers gain taluka, district and state. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE customer ADD COLUMN taluka TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customer ADD COLUMN district TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customer ADD COLUMN state TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Sarees can have videos. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saree_video` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sareeId` INTEGER NOT NULL, " +
                        "`filePath` TEXT NOT NULL, `thumbPath` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, FOREIGN KEY(`sareeId`) REFERENCES `saree`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saree_video_sareeId` ON `saree_video` (`sareeId`)")
            }
        }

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
