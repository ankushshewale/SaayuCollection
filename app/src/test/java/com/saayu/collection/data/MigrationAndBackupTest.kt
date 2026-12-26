package com.saayu.collection.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/** Version 11 tables are built from the schema Room exported before the inbox, then opened by today's app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationAndBackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: AppDatabase? = null

    @After fun close() { db?.close() }

    private fun createVersion11(file: File) = createVersion(11, file)

    private fun createVersion(version: Int, file: File) {
        file.parentFile?.mkdirs()
        val schema = JSONObject(File("schemas/com.saayu.collection.data.AppDatabase/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { sql ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                sql.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = e.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) sql.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) sql.execSQL(setup.getString(i))
            sql.execSQL("INSERT INTO wholesaler (id, name, whatsappNumber, deliveryDays, defaultMargin, freeShipping, termsText, isArchived) VALUES (1, 'Mauli', '', 6, 200, 1, '', 0)")
            sql.execSQL("INSERT INTO saree (id, wholesalerId, name, code, wholesalePrice, margin, status, notes, createdAt) VALUES (7, 1, 'Old saree', 'VK1', 799, 200, 'AVAILABLE', '', 1)")
            sql.execSQL("INSERT INTO saree_photo (sareeId, filePath, originalUri, isCompressed, sortOrder) VALUES (7, 'photos/old.jpg', '', 1, 0)")
            sql.version = version
        }
    }

    private fun openApp(): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, BackupManager.DB_NAME)
        .addMigrations(*AppDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build().also { db = it }

    @Test fun version11DataSurvivesAndTheInboxWorks() = runBlocking {
        createVersion11(context.getDatabasePath(BackupManager.DB_NAME))
        val db = openApp()
        assertEquals("Old saree", db.sareeDao().get(7)?.name)
        assertEquals("photos/old.jpg", db.sareePhotoDao().get(7).single().filePath)
        val id = db.inboxDao().insert(InboxDraft())
        assertNull(db.inboxDao().draft(id)?.wholesalePrice)
    }

    @Test fun aBackupFromBeforeTheInboxRestoresAndMigrates() = runBlocking {
        val old = File(context.cacheDir, "old/saayu.db")
        createVersion11(old)
        val oldPhotos = File(context.cacheDir, "old/photos").apply { mkdirs() }
        File(oldPhotos, "old.jpg").writeBytes(byteArrayOf(1))
        val zip = File(context.cacheDir, "old.zip")
        zip.outputStream().use { BackupZip.write(it, old, oldPhotos) }

        restoreNow(context, openApp()) { zip.inputStream() }
        val after = openApp()
        assertEquals("Old saree", after.sareeDao().get(7)?.name)
        assertEquals(0, after.inboxDao().drafts().size)
        assertTrue(File(context.filesDir, "photos/old.jpg").isFile)
    }

    @Test fun aSavedShareIsStillThereAfterTheAppIsKilled() = runBlocking {
        val first = openApp()
        val id = first.inboxDao().insert(InboxDraft(missingCount = 2))
        first.inboxDao().insert(InboxItem(draftId = id, type = InboxItemType.TEXT, text = "New price 799"))
        first.close()
        val again = openApp()
        assertEquals(InboxState.UNSORTED, again.inboxDao().draft(id)?.state)
        assertEquals("New price 799", again.inboxDao().items(id).single().text)
    }

    @Test fun version12DataSurvivesAndTheShippingInboxWorks() = runBlocking {
        createVersion(12, context.getDatabasePath(BackupManager.DB_NAME))
        val db = openApp()
        assertEquals("Old saree", db.sareeDao().get(7)?.name)
        assertEquals(0, db.shippingDao().parcels().size)
        val id = db.shippingDao().insert(Parcel(docket = "0012345678"))
        assertEquals("0012345678", db.shippingDao().parcel(id)?.docket)
    }

    @Test fun aVersion12BackupRestoresMigratesAndClearsNewerParcels() = runBlocking {
        val old = File(context.cacheDir, "old12/saayu.db")
        createVersion(12, old)
        val zip = File(context.cacheDir, "old12.zip")
        zip.outputStream().use { BackupZip.write(it, old, File(context.cacheDir, "old12/photos").apply { mkdirs() }) }
        // A parcel newer than the backup, with its photo, and a file nothing names.
        val newer = File(context.filesDir, "parcels/newer.jpg").apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(1)) }
        val stray = File(context.filesDir, "parcels/stray.jpg").apply { writeBytes(byteArrayOf(2)) }
        val now = openApp()
        val parcel = now.shippingDao().insert(Parcel(docket = "0099999999"))
        now.shippingDao().insert(ParcelPhoto(parcelId = parcel, filePath = "parcels/newer.jpg", hash = "n"))

        restoreNow(context, now) { zip.inputStream() }
        assertEquals("Old saree", openApp().sareeDao().get(7)?.name)
        // The newer parcel and its photo are gone (they are in the safety backup); the unused file stays on the phone.
        assertEquals(0, openApp().shippingDao().parcels().size)
        assertTrue(!newer.exists())
        assertTrue(stray.exists())
    }

    /** A version 13 file with one cancelled order, its item and a payment. */
    private fun createVersion13WithACancelledOrder(file: File) {
        createVersion(13, file)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { sql ->
            fun insert(table: String, vararg given: Pair<String, Any>) {
                val values = android.content.ContentValues()
                // Columns not named here get an empty value of their type.
                sql.rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
                    while (c.moveToNext()) if (c.getInt(3) == 1 && c.getInt(5) == 0) {
                        if (c.getString(2) == "INTEGER") values.put(c.getString(1), 0) else values.put(c.getString(1), "")
                    }
                }
                given.forEach { (k, v) -> if (v is Int) values.put(k, v) else values.put(k, v.toString()) }
                sql.insertOrThrow(table, null, values)
            }
            insert("customer", "id" to 1, "name" to "Demo Customer")
            insert("orders", "id" to 3, "customerId" to 1, "sareeId" to 7, "status" to "CANCELLED", "sellingPrice" to 600)
            insert("order_item", "orderId" to 3, "sareeId" to 7, "quantity" to 2)
            insert("payment", "orderId" to 3, "direction" to "IN", "amount" to 100, "method" to "UPI")
        }
    }

    @Test fun aVersion13OrderArrivesUnarchivedAndStaysWholeWhenArchived() = runBlocking {
        createVersion13WithACancelledOrder(context.getDatabasePath(BackupManager.DB_NAME))
        val db = openApp()
        val old = db.orderDao().get(3)!!
        assertNull(old.archivedAt)
        val service = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        // Its payment has not been reviewed, so it cannot be put away yet.
        assertTrue(service.setArchived(3, true) is OrderResult.Invalid)
        assertEquals(OrderResult.Ok(), service.money.review(3, ReviewAnswer.Refunded(100, PayMethod.CASH), null))
        val before = db.orderDao().get(3)!!
        assertTrue(service.setArchived(3, true) is OrderResult.Ok)
        val archived = db.orderDao().get(3)!!
        assertEquals(before, archived.copy(archivedAt = null))
        assertEquals(2, db.orderItemDao().getForOrder(3).single().quantity)
        assertEquals(0, db.paymentDao().totalReceived(3))
        assertEquals(2, db.paymentDao().forOrder(3).size)
        assertTrue(service.setArchived(3, false) is OrderResult.Ok)
        assertEquals(before, db.orderDao().get(3))
    }

    @Test fun aVersion13BackupRestoresWithNothingArchivedAndANewBackupKeepsIt() = runBlocking {
        val old = File(context.cacheDir, "old13/saayu.db")
        createVersion13WithACancelledOrder(old)
        val zip = File(context.cacheDir, "old13.zip")
        zip.outputStream().use { BackupZip.write(it, old, File(context.cacheDir, "old13/photos").apply { mkdirs() }) }
        restoreNow(context, openApp()) { zip.inputStream() }
        val restored = openApp()
        assertNull(restored.orderDao().get(3)?.archivedAt)
        restored.orderDao().update(restored.orderDao().get(3)!!.copy(archivedAt = 5L))
        restored.close()

        val newer = File(context.cacheDir, "new14.zip")
        newer.outputStream().use { BackupZip.write(it, context.getDatabasePath(BackupManager.DB_NAME), File(context.cacheDir, "old13/photos")) }
        restoreNow(context, openApp()) { newer.inputStream() }
        assertEquals(5L, openApp().orderDao().get(3)?.archivedAt)
    }

    @Test fun aBackupKeepsParcelsAndTheirPhotos() = runBlocking {
        val first = openApp()
        val path = "parcels/${UUID.randomUUID()}.jpg"
        val photo = File(context.filesDir, path).apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(9)) }
        val id = first.shippingDao().insert(Parcel(docket = "0012345678", courier = "India Post"))
        first.shippingDao().insert(ParcelPhoto(parcelId = id, filePath = path, hash = "h"))
        val manager = BackupManager(context, first, SettingsStore(context))
        val zip = File(context.cacheDir, "parcel.zip")
        assertNull(manager.backupToFile(zip))
        photo.delete()

        restoreNow(context, first) { zip.inputStream() }
        val after = openApp()
        assertEquals("0012345678", after.shippingDao().parcel(id)?.docket)
        assertEquals(path, after.shippingDao().photosOf(id).single().filePath)
        assertTrue(photo.isFile)
    }

    @Test fun aBackupKeepsDraftsAndTheirPhotos() = runBlocking {
        val first = openApp()
        val path = "photos/${UUID.randomUUID()}.jpg"
        val photo = File(context.filesDir, path).apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(9)) }
        val id = first.inboxDao().insert(InboxDraft(state = InboxState.READY, name = "Kept", wholesalePrice = 500))
        first.inboxDao().insert(InboxItem(draftId = id, type = InboxItemType.PHOTO, filePath = path, label = "Red"))
        val manager = BackupManager(context, first, SettingsStore(context))
        val zip = File(context.cacheDir, "new.zip")
        assertNull(manager.backupToFile(zip))
        photo.delete()

        restoreNow(context, first) { zip.inputStream() }
        val after = openApp()
        assertEquals("Kept", after.inboxDao().draft(id)?.name)
        assertEquals("Red", after.inboxDao().items(id).single().label)
        assertTrue(photo.isFile)
    }

    @Test fun aBackupKeepsAnAddedDraftLinkedToItsSaree() = runBlocking {
        val first = openApp()
        val path = "photos/${UUID.randomUUID()}.jpg"
        val photo = File(context.filesDir, path).apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(9)) }
        val wholesaler = first.wholesalerDao().insert(Wholesaler(name = "Mauli"))
        val saree = first.sareeDao().insert(Saree(wholesalerId = wholesaler, name = "Added", wholesalePrice = 500, margin = 0))
        first.sareePhotoDao().insert(SareePhoto(sareeId = saree, filePath = path))
        val id = first.inboxDao().insert(InboxDraft(state = InboxState.ADDED, sareeId = saree))
        first.inboxDao().insert(InboxItem(draftId = id, type = InboxItemType.PHOTO))
        val manager = BackupManager(context, first, SettingsStore(context))
        val zip = File(context.cacheDir, "added.zip")
        assertNull(manager.backupToFile(zip))
        photo.delete()

        restoreNow(context, first) { zip.inputStream() }
        val after = openApp()
        val draft = after.inboxDao().draft(id)!!
        assertEquals(AddedPhotos(path, 1, false), AddedPhotos.of(draft.sareeId, after.sareePhotoDao().get(saree)))
        assertTrue(photo.isFile)
    }

    // ----- money on cancelled orders (database 15) -----

    private fun counts(file: File): Map<String, Int> = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { sql ->
        listOf("orders", "order_item", "payment", "customer").associateWith { t -> sql.rawQuery("SELECT COUNT(*) FROM $t", null).use { it.moveToFirst(); it.getInt(0) } }
    }

    @Test fun aVersion14DatabaseKeepsEveryRowAndItsCancelledMoneyWaitsForReview() = runBlocking {
        val file = context.getDatabasePath(BackupManager.DB_NAME)
        createVersion(14, file)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { sql ->
            sql.execSQL("INSERT INTO customer (id, name, mobile, address, city, pincode, notes, taluka, district, state) VALUES (1, 'Demo', '', '', '', '', '', '', '', '')")
            sql.execSQL("INSERT INTO orders (id, customerId, sareeId, colorName, sellingPrice, wholesalePrice, status, addressId, shipLabel, shipName, shipMobile, shipAddress, shipStreet, shipTaluka, shipDistrict, shipState, shipPincode, courier, trackingNumber, orderedAt, issueNote) VALUES (3, 1, 7, '', 999, 799, 'CANCELLED', 0, '', '', '', '', '', '', '', '', '', '', '', 1, '')")
            sql.execSQL("INSERT INTO order_item (orderId, sareeId, colorName, quantity, unitPrice, unitWholesalePrice) VALUES (3, 7, '', 1, 999, 799)")
            sql.execSQL("INSERT INTO payment (orderId, direction, amount, method, paidAt, note) VALUES (3, 'IN', 999, 'UPI', 1, ''), (3, 'OUT', 799, 'UPI', 2, '')")
        }
        val before = counts(file)
        val db = openApp()
        val order = db.orderDao().get(3)!!
        assertNull(order.moneyReviewedAt)
        assertNull(order.cancelledAt)
        assertEquals("", order.cancelReason)
        assertTrue(db.paymentDao().forOrder(3).all { it.kind == PaymentKind.CASH && it.linkedOrderId == 0L })
        val money = MoneyService(db).toSettle()
        assertEquals(0, money.advanceTotal)
        assertEquals(0, money.creditTotal)
        assertEquals(listOf(3L), money.toReview.map { it.id })
        db.close()
        assertEquals(before, counts(file))
    }

    @Test fun aVersion15OrderKeepsItsTotalAndArrivesWithNoDiscountOrHeldMoney() = runBlocking {
        val file = context.getDatabasePath(BackupManager.DB_NAME)
        createVersion(15, file)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { sql ->
            fun insert(table: String, vararg given: Pair<String, Any>) {
                val values = android.content.ContentValues()
                sql.rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
                    while (c.moveToNext()) if (c.getInt(3) == 1 && c.getInt(5) == 0) {
                        if (c.getString(2) == "INTEGER") values.put(c.getString(1), 0) else values.put(c.getString(1), "")
                    }
                }
                given.forEach { (k, v) -> if (v is Int) values.put(k, v) else values.put(k, v.toString()) }
                sql.insertOrThrow(table, null, values)
            }
            insert("customer", "id" to 1, "name" to "Demo Customer")
            insert("orders", "id" to 3, "customerId" to 1, "sareeId" to 7, "status" to "CONFIRMED", "sellingPrice" to 1998)
            insert("order_item", "orderId" to 3, "sareeId" to 7, "quantity" to 2, "unitPrice" to 999, "unitWholesalePrice" to 799)
            insert("payment", "orderId" to 3, "direction" to "IN", "kind" to "CASH", "amount" to 1998, "method" to "UPI")
        }
        val before = counts(file)
        val db = openApp()
        val service = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        val full = service.full(3)!!
        assertEquals(1998, full.order.sellingPrice)
        assertEquals(0, full.order.discountPercent)
        assertEquals(0, full.items.single().item.discount)
        assertEquals(0, full.held)
        assertEquals(0, service.money.overpaid(3))
        assertEquals(1998, service.money.applied(3))
        db.close()
        assertEquals(before, counts(file).filterKeys { it != "advance_hold" })
    }

    private fun row(sql: SQLiteDatabase, table: String, vararg given: Pair<String, Any>) {
        val values = android.content.ContentValues()
        sql.rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
            while (c.moveToNext()) if (c.getInt(3) == 1 && c.getInt(5) == 0 && c.isNull(4)) {
                if (c.getString(2) == "INTEGER") values.put(c.getString(1), 0) else values.put(c.getString(1), "")
            }
        }
        given.forEach { (k, v) -> if (v is Int) values.put(k, v) else values.put(k, v.toString()) }
        sql.insertOrThrow(table, null, values)
    }

    /** Every value of every table, so an upgrade can be shown to change nothing but what it says. */
    @Test fun ordersAlreadyShippedWithMoneyOwedAreListedOnce() = runBlocking {
        val file = context.getDatabasePath(BackupManager.DB_NAME)
        createVersion(17, file)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { sql ->
            fun order(id: Int, status: String, sent: Long?) = row(sql, "orders", "id" to id, "status" to status, "paymentMode" to "FULL", "wholesalePrice" to 500, *listOfNotNull(sent?.let { "sentToWholesalerAt" to it }).toTypedArray())
            order(1, "SHIPPED", 5); order(2, "DELIVERED", 5); order(3, "SHIPPED", 5); order(4, "CONFIRMED", 5); order(5, "SHIPPED", null)
            row(sql, "payment", "id" to 1, "orderId" to 2, "direction" to "OUT", "amount" to 200)
            row(sql, "payment", "id" to 2, "orderId" to 3, "direction" to "OUT", "amount" to 500)
        }
        val before = contents(file, emptySet())
        openApp().let { it.openHelper.writableDatabase; it.close() }
        val db = openApp()
        assertEquals(mapOf(1L to 500, 2L to 300), com.saayu.collection.domain.SupplierPay.legacy(db.appTextDao().get("supplier_legacy")?.value))
        db.close()
        assertEquals(before["payment"]!!.size, contents(file, emptySet())["payment"]!!.size)
    }

    private fun contents(file: File, without: Set<String>): Map<String, List<String>> = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { sql ->
        val tables = sql.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table')", null)
            .use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList() }
        tables.associateWith { t ->
            sql.rawQuery("SELECT * FROM `$t` ORDER BY rowid", null).use { c ->
                generateSequence { if (c.moveToNext()) c.columnNames.indices.filter { c.columnNames[it] !in without }.joinToString("|") { "${c.columnNames[it]}=${c.getString(it)}" } else null }.toList()
            }
        }
    }

    @Test fun version17LinesKeepThePhotoOfAnUnambiguousColorOnly() = runBlocking {
        val file = context.getDatabasePath(BackupManager.DB_NAME)
        createVersion(17, file)
        val oldDefault = com.saayu.collection.domain.CustomerMessage.OLD_DEFAULT_TEMPLATE
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { sql ->
            row(sql, "customer", "id" to 1, "name" to "Demo Customer")
            row(sql, "orders", "id" to 3, "customerId" to 1, "sareeId" to 7, "status" to "CONFIRMED", "paymentMode" to "FULL")
            fun color(name: String, photo: String) = row(sql, "saree_color", "sareeId" to 7, "colorName" to name, "photoPath" to photo, "source" to "MANUAL")
            color("Maroon", "photos/a.jpg")
            color("Green", "photos/b.jpg")
            color("Green", "photos/c.jpg")
            color("Blue", "")
            color("Teal", "photos/d.jpg")
            color("Teal", "photos/d.jpg")
            listOf("Maroon", "Green", "Blue", "maroon", "", "Gone", "Teal").forEachIndexed { i, c ->
                row(sql, "order_item", "id" to i + 1, "orderId" to 3, "sareeId" to 7, "colorName" to c, "quantity" to 1, "unitPrice" to 999)
            }
            row(sql, "cart_item", "id" to 1, "sareeId" to 7, "colorName" to "Maroon", "quantity" to 2, "unitPrice" to 999)
            sql.execSQL("INSERT INTO app_text (key, value) VALUES ('template', ?)", arrayOf<Any>(oldDefault))
            sql.execSQL("INSERT INTO app_text (key, value) VALUES ('terms', 'No returns')")
        }
        val before = contents(file, setOf("photoPath"))
        val db = openApp()
        assertEquals(listOf("photos/a.jpg", "", "", "", "", "", "photos/d.jpg"), db.orderItemDao().getForOrder(3).map { it.photoPath })
        assertEquals("photos/a.jpg", db.cartDao().getAll().single().photoPath)
        db.close()
        val after = contents(file, setOf("photoPath"))
        // Only the old built-in message is cleared; it was already read as the app's own.
        assertEquals(before - "app_text", after - "app_text")
        assertEquals(listOf("key=supplier_legacy|value=", "key=template|value=", "key=terms|value=No returns").sorted(), after.getValue("app_text").sorted())
    }
}
