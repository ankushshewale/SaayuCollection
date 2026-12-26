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
        StatusPost::class,
        Customer::class,
        SareeOrder::class,
        CartItem::class,
        CustomerAddress::class,
        OrderItem::class,
        Payment::class,
        MessageTemplate::class,
        AppText::class,
        InboxDraft::class,
        InboxItem::class,
        Parcel::class,
        ParcelPhoto::class,
        ParcelOrder::class,
        ShipmentEvent::class,
        AdvanceHold::class,
    ],
    version = 18,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wholesalerDao(): WholesalerDao
    abstract fun sareeDao(): SareeDao
    abstract fun sareePhotoDao(): SareePhotoDao
    abstract fun sareeVideoDao(): SareeVideoDao
    abstract fun statusPostDao(): StatusPostDao
    abstract fun sareeColorDao(): SareeColorDao
    abstract fun messageTemplateDao(): MessageTemplateDao
    abstract fun customerDao(): CustomerDao
    abstract fun orderDao(): OrderDao
    abstract fun cartDao(): CartDao
    abstract fun addressDao(): AddressDao
    abstract fun orderItemDao(): OrderItemDao
    abstract fun paymentDao(): PaymentDao
    abstract fun appTextDao(): AppTextDao
    abstract fun inboxDao(): InboxDao
    abstract fun shippingDao(): ShippingDao
    abstract fun holdDao(): HoldDao

    companion object {
        /** Every step from the first version to today's. */
        val ALL_MIGRATIONS by lazy { arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18) }

        /** Part payment. Every order there already is was taken as full advance. */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            /**
             * Order and cart lines keep the photo of their color. A line is filled only when exactly one photo of
             * that saree carries exactly the saved color name, which is what the app shows today.
             */
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("order_item", "cart_item").forEach { t ->
                    db.execSQL("ALTER TABLE $t ADD COLUMN photoPath TEXT NOT NULL DEFAULT ''")
                    val match = "FROM saree_color c WHERE c.sareeId = $t.sareeId AND c.colorName = $t.colorName AND c.photoPath != ''"
                    db.execSQL(
                        "UPDATE $t SET photoPath = (SELECT MIN(c.photoPath) $match) " +
                            "WHERE colorName != '' AND (SELECT COUNT(DISTINCT c.photoPath) $match) = 1",
                    )
                }
                // Orders already sent out with the supplier still owed stay payable. Written once, never added to.
                db.execSQL(
                    "INSERT OR IGNORE INTO app_text (key, value) SELECT '${com.saayu.collection.domain.SupplierPay.LEGACY_KEY}', " +
                        "IFNULL(GROUP_CONCAT(id || ':' || due), '') FROM (SELECT o.id AS id, o.wholesalePrice - " +
                        "IFNULL((SELECT SUM(p.amount) FROM payment p WHERE p.orderId = o.id AND p.direction = 'OUT'), 0) AS due " +
                        "FROM orders o WHERE o.status IN ('SHIPPED', 'DELIVERED') AND o.sentToWholesalerAt IS NOT NULL) WHERE due > 0",
                )
                // The price message as it was before terms were split off has read as the app's own ever since.
                db.execSQL(
                    "UPDATE app_text SET value = '' WHERE key = 'template' AND value = ?",
                    arrayOf<Any>(com.saayu.collection.domain.CustomerMessage.OLD_DEFAULT_TEMPLATE),
                )
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE orders ADD COLUMN paymentMode TEXT NOT NULL DEFAULT 'FULL'")
                db.execSQL("ALTER TABLE orders ADD COLUMN advanceRequired INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Order discounts and held advance. New columns (0 on every order) and one new table. */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE order_item ADD COLUMN discount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE orders ADD COLUMN discountPercent INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `advance_hold` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `orderId` INTEGER NOT NULL, " +
                        "`amount` INTEGER NOT NULL, `kind` TEXT NOT NULL, `at` INTEGER NOT NULL, `oldTotal` INTEGER NOT NULL, `newTotal` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`orderId`) REFERENCES `orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_advance_hold_orderId` ON `advance_hold` (`orderId`)")
            }
        }

        /** Money on cancelled orders can be tracked. Only new columns: every existing row stays as it is. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE payment ADD COLUMN kind TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE payment ADD COLUMN linkedOrderId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE orders ADD COLUMN cancelReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE orders ADD COLUMN cancelledAt INTEGER")
                db.execSQL("ALTER TABLE orders ADD COLUMN splitFromOrderId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE orders ADD COLUMN undoneAt INTEGER")
                db.execSQL("ALTER TABLE orders ADD COLUMN moneyReviewedAt INTEGER")
            }
        }

        /** Cancelled orders can be archived. Every existing order stays unarchived. */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE orders ADD COLUMN archivedAt INTEGER")
            }
        }

        /** The Shipping Inbox: four new tables. Nothing that already exists is touched. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `parcel` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `state` TEXT NOT NULL, `courier` TEXT NOT NULL, `docket` TEXT NOT NULL, `barcodeValue` TEXT NOT NULL, `textValue` TEXT NOT NULL, `labelText` TEXT NOT NULL, `typed` INTEGER NOT NULL, `isRead` INTEGER NOT NULL, `keptSeparate` INTEGER NOT NULL, `rev` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `parcel_photo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `parcelId` INTEGER NOT NULL, `filePath` TEXT NOT NULL, `hash` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, FOREIGN KEY(`parcelId`) REFERENCES `parcel`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parcel_photo_parcelId` ON `parcel_photo` (`parcelId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parcel_photo_hash` ON `parcel_photo` (`hash`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `parcel_order` (`orderId` INTEGER NOT NULL, `parcelId` INTEGER NOT NULL, PRIMARY KEY(`orderId`), FOREIGN KEY(`parcelId`) REFERENCES `parcel`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`orderId`) REFERENCES `orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parcel_order_parcelId` ON `parcel_order` (`parcelId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `shipment_event` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `orderId` INTEGER NOT NULL, `at` INTEGER NOT NULL, `actor` TEXT NOT NULL, `action` TEXT NOT NULL, `oldValue` TEXT NOT NULL, `newValue` TEXT NOT NULL, `reason` TEXT NOT NULL, FOREIGN KEY(`orderId`) REFERENCES `orders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_shipment_event_orderId` ON `shipment_event` (`orderId`)")
            }
        }

        /** The Saree Inbox: two new tables. Nothing that already exists is touched. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `inbox_draft` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `state` TEXT NOT NULL, " +
                        "`wholesalerId` INTEGER NOT NULL, `name` TEXT NOT NULL, `code` TEXT NOT NULL, `notes` TEXT NOT NULL, `wholesalePrice` INTEGER, " +
                        "`margin` INTEGER, `rev` INTEGER NOT NULL, `missingCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`sareeId` INTEGER, FOREIGN KEY(`sareeId`) REFERENCES `saree`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inbox_draft_sareeId` ON `inbox_draft` (`sareeId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `inbox_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `draftId` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, `text` TEXT NOT NULL, `filePath` TEXT NOT NULL, `thumbPath` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, " +
                        "`sizeBytes` INTEGER NOT NULL, `hash` TEXT NOT NULL, `label` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`draftId`) REFERENCES `inbox_draft`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inbox_item_draftId` ON `inbox_item` (`draftId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inbox_item_hash` ON `inbox_item` (`hash`)")
            }
        }

        /** Orders keep the delivery address in parts too, so cards can label each part. */
        /** A log of when each saree was posted to WhatsApp Status. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `status_post` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sareeId` INTEGER NOT NULL, " +
                        "`postedAt` INTEGER NOT NULL, FOREIGN KEY(`sareeId`) REFERENCES `saree`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_status_post_sareeId` ON `status_post` (`sareeId`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (col in listOf("shipStreet", "shipTaluka", "shipDistrict", "shipState", "shipPincode")) {
                    db.execSQL("ALTER TABLE orders ADD COLUMN $col TEXT NOT NULL DEFAULT ''")
                }
                // Orders placed to a saved address take its parts. Others keep the whole address as one line.
                db.execSQL(
                    "UPDATE orders SET " +
                        "shipStreet = (SELECT TRIM(address || CASE WHEN city != '' THEN CASE WHEN address != '' THEN ', ' ELSE '' END || city ELSE '' END) FROM customer_address WHERE customer_address.id = orders.addressId), " +
                        "shipTaluka = (SELECT taluka FROM customer_address WHERE customer_address.id = orders.addressId), " +
                        "shipDistrict = (SELECT district FROM customer_address WHERE customer_address.id = orders.addressId), " +
                        "shipState = (SELECT state FROM customer_address WHERE customer_address.id = orders.addressId), " +
                        "shipPincode = (SELECT pincode FROM customer_address WHERE customer_address.id = orders.addressId) " +
                        "WHERE addressId != 0",
                )
            }
        }

        /**
         * A customer can have several delivery addresses, and each order is for one of them. Every customer's
         * saved address becomes their first (default) address, and their orders point to it.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `customer_address` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `customerId` INTEGER NOT NULL, " +
                        "`label` TEXT NOT NULL, `receiverName` TEXT NOT NULL, `receiverMobile` TEXT NOT NULL, `address` TEXT NOT NULL, `city` TEXT NOT NULL, " +
                        "`pincode` TEXT NOT NULL, `taluka` TEXT NOT NULL, `district` TEXT NOT NULL, `state` TEXT NOT NULL, `isDefault` INTEGER NOT NULL, " +
                        "`hidden` INTEGER NOT NULL, FOREIGN KEY(`customerId`) REFERENCES `customer`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_address_customerId` ON `customer_address` (`customerId`)")
                db.execSQL("ALTER TABLE orders ADD COLUMN addressId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE orders ADD COLUMN shipLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE orders ADD COLUMN shipName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE orders ADD COLUMN shipMobile TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE orders ADD COLUMN shipAddress TEXT NOT NULL DEFAULT ''")
                val customers = mutableListOf<Array<String>>()
                db.query("SELECT id, name, mobile, address, city, pincode, taluka, district, state FROM customer").use { c ->
                    while (c.moveToNext()) customers += Array(9) { c.getString(it) ?: "" }
                }
                for (r in customers) {
                    val id = r[0]; val name = r[1]; val mobile = r[2]; val address = r[3]; val city = r[4]
                    val pincode = r[5]; val taluka = r[6]; val district = r[7]; val state = r[8]
                    val text = com.saayu.collection.domain.OrderRules.address(address, city, pincode, taluka, district, state)
                    var addressId = 0L
                    if (text.isNotBlank()) {
                        val v = android.content.ContentValues().apply {
                            put("customerId", id.toLong()); put("label", "Home"); put("receiverName", name); put("receiverMobile", mobile)
                            put("address", address); put("city", city); put("pincode", pincode); put("taluka", taluka); put("district", district)
                            put("state", state); put("isDefault", 1); put("hidden", 0)
                        }
                        addressId = db.insert("customer_address", android.database.sqlite.SQLiteDatabase.CONFLICT_NONE, v)
                    }
                    val o = android.content.ContentValues().apply {
                        put("addressId", addressId); put("shipLabel", if (addressId != 0L) "Home" else ""); put("shipName", name)
                        put("shipMobile", mobile); put("shipAddress", text)
                    }
                    db.update("orders", android.database.sqlite.SQLiteDatabase.CONFLICT_NONE, o, "customerId = ?", arrayOf(id))
                }
            }
        }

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
