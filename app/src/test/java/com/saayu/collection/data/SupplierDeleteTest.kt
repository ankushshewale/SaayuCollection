package com.saayu.collection.data

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A supplier is deleted only when nothing refers to it; saree rows cascade, so a wrong answer would lose records. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SupplierDeleteTest {
    private lateinit var db: AppDatabase
    private lateinit var suppliers: WholesalerService
    private lateinit var sareeService: SareeService
    private var old = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        suppliers = WholesalerService(db)
        sareeService = SareeService(db, PhotoStore(context), VideoStore(context), WebUploads(context))
        old = db.wholesalerDao().insert(Wholesaler(name = "Old"))
    }

    @After fun tearDown() = db.close()

    private suspend fun add(name: String) = (suppliers.save(WholesalerDraft(name = name)) as WholesalerResult.Saved).id
    private suspend fun saree(supplier: Long, code: String = "") = db.sareeDao().insert(Saree(wholesalerId = supplier, name = "Demo", code = code, wholesalePrice = 500, margin = 100))
    private suspend fun order(sareeId: Long, status: OrderStatus = OrderStatus.PLACED): Long {
        val customer = db.customerDao().insert(Customer(name = "Asha", mobile = "90000${System.nanoTime() % 100000}"))
        return db.withTransaction {
            SupplierLock.check(db)
            val id = db.orderDao().insert(SareeOrder(customerId = customer, sareeId = sareeId, sellingPrice = 600, wholesalePrice = 500, status = status))
            db.orderItemDao().insert(OrderItem(orderId = id, sareeId = sareeId, colorName = "Red", quantity = 1, unitPrice = 600, unitWholesalePrice = 500))
            SupplierLock.record(db)
            id
        }
    }

    private suspend fun ids() = db.wholesalerDao().getAll().map { it.id }.toSet()
    private suspend fun lockedSave(id: Long, supplier: Long) = sareeService.save(SareeDraft(id, supplier, "Demo", "", 500, 100, SareeStatus.AVAILABLE, "", emptyList(), emptyList()))

    @Test fun anUnusedSupplierIsDeletedAndNothingElseChanges() = runBlocking {
        val kept = saree(old)
        val unused = add("Unused")
        db.messageTemplateDao().upsert(MessageTemplate(wholesalerId = unused, body = "old words"))
        db.messageTemplateDao().upsert(MessageTemplate(wholesalerId = old, body = "keep"))
        assertEquals(DeleteCheck.Eligible("Unused", true), suppliers.deleteCheck(unused))
        assertTrue(suppliers.deletePermanently(unused) is DeleteCheck.Eligible)
        assertEquals(setOf(old), ids())
        assertNotNull(db.sareeDao().get(kept))
        assertEquals("keep", db.messageTemplateDao().get(old)!!.body)
        assertEquals(0, db.wholesalerDao().countOldTemplates(unused))
        // A second tap, and a form left open, change nothing and bring nothing back.
        assertEquals(DeleteCheck.Gone, suppliers.deletePermanently(unused))
        assertTrue(suppliers.save(WholesalerDraft(id = unused, name = "Unused")) is WholesalerResult.Invalid)
        assertTrue(suppliers.reactivate(unused) is WholesalerResult.Invalid)
        assertEquals(SaveResult.Invalid("Choose a supplier"), lockedSave(0, unused))
        assertEquals(setOf(old), ids())
        // Numbers are not used again.
        assertTrue(add("Next") > unused)
    }

    @Test fun aSareeADraftOrAnOrderBlocksWithItsCount() = runBlocking {
        val a = add("A")
        saree(a)
        val withSaree = suppliers.deletePermanently(a) as DeleteCheck.Linked
        assertEquals(1, withSaree.links.sarees)
        val b = add("B")
        for (state in InboxState.entries) db.inboxDao().insert(InboxDraft(state = state, wholesalerId = b))
        val withDrafts = suppliers.deletePermanently(b) as DeleteCheck.Linked
        assertEquals(InboxState.entries.size, withDrafts.links.drafts)
        assertEquals(1, withDrafts.links.addedDrafts)
        val c = add("C")
        val s = saree(c)
        db.wholesalerDao().update(db.wholesalerDao().get(c)!!.copy(isArchived = true))
        val off = order(s, OrderStatus.CANCELLED)
        db.orderDao().update(db.orderDao().get(off)!!.copy(archivedAt = 5L))
        order(s, OrderStatus.DELIVERED)
        db.paymentDao().insert(Payment(orderId = off, direction = PaymentDirection.OUT, amount = 500, method = PayMethod.UPI))
        val linked = suppliers.deletePermanently(c) as DeleteCheck.Linked
        assertEquals(listOf(1, 1, 2, 1, 1, 1), linked.links.run { listOf(sarees, hiddenSarees, orders, cancelled, delivered, payments) })
        assertTrue(linked.archived)
        assertEquals(setOf(old, a, b, c), ids())
    }

    @Test fun theStatementItselfRefusesALinkedOrOnlySupplier() = runBlocking {
        // The only one, counting archived ones.
        assertEquals(DeleteCheck.OnlySupplier("Old"), suppliers.deletePermanently(old))
        assertEquals(0, db.wholesalerDao().deleteUnused(old))
        val a = add("A")
        val s = saree(a)
        assertEquals(0, db.wholesalerDao().deleteUnused(a))
        assertNotNull(db.sareeDao().get(s))
        val b = add("B")
        db.inboxDao().insert(InboxDraft(wholesalerId = b))
        assertEquals(0, db.wholesalerDao().deleteUnused(b))
    }

    @Test fun suppliersFromBeforeTheLockStayWhileThereAreOrders() = runBlocking {
        val second = db.wholesalerDao().insert(Wholesaler(name = "Old two"))
        // No marker yet and no orders: nothing to protect.
        assertTrue(suppliers.deleteCheck(second) is DeleteCheck.Eligible)
        order(saree(old))
        assertEquals(DeleteCheck.BeforeLock("Old two", false), suppliers.deletePermanently(second))
        // One added after the lock can go.
        val new = add("New")
        assertTrue(suppliers.deletePermanently(new) is DeleteCheck.Eligible)
    }

    @Test fun aMissingOrDamagedMarkerMakesEveryPresentSupplierOld() = runBlocking {
        order(saree(old))
        val new = add("New")
        assertTrue(suppliers.deleteCheck(new) is DeleteCheck.Eligible)
        for (broken in listOf("", "{", """{"cutoff":0,"witness":{},"count":3}""")) {
            db.appTextDao().put(AppText(SupplierLock.KEY, broken))
            assertTrue(broken, suppliers.deleteCheck(new) is DeleteCheck.BeforeLock)
            // Once raised it stays raised.
            assertTrue(suppliers.deleteCheck(new) is DeleteCheck.BeforeLock)
        }
    }

    @Test fun workDoneByAnOlderAppRaisesTheCutoff() = runBlocking {
        val s = saree(old)
        order(s)
        val movedTo = add("New")
        val empty = add("Empty")
        assertTrue(suppliers.deleteCheck(empty) is DeleteCheck.Eligible)
        // An older app moved the saree without the lock.
        db.sareeDao().update(db.sareeDao().get(s)!!.copy(wholesalerId = movedTo))
        assertTrue(suppliers.deleteCheck(empty) is DeleteCheck.BeforeLock)
        // And one that ordered a saree without noting it.
        val later = add("Later")
        val spare = add("Spare")
        assertTrue(suppliers.deleteCheck(spare) is DeleteCheck.Eligible)
        val customer = db.customerDao().insert(Customer(name = "Meera", mobile = "9000000001"))
        db.orderDao().insert(SareeOrder(customerId = customer, sareeId = saree(later), sellingPrice = 600, wholesalePrice = 500))
        assertTrue(suppliers.deleteCheck(spare) is DeleteCheck.BeforeLock)
    }

    @Test fun aSareeWithOrderHistoryKeepsItsSupplier() = runBlocking {
        val other = add("Other")
        val unordered = saree(old)
        assertTrue(lockedSave(unordered, other) is SaveResult.Saved)
        for (status in listOf(OrderStatus.PLACED, OrderStatus.CANCELLED, OrderStatus.DELIVERED)) {
            val s = saree(old)
            order(s, status)
            assertEquals(SaveResult.Invalid(SUPPLIER_LOCKED), lockedSave(s, other))
            assertEquals(old, db.sareeDao().get(s)!!.wholesalerId)
            assertTrue(lockedSave(s, old) is SaveResult.Saved)
        }
    }

    @Test fun copyMakesASeparateSareeWithItsOwnNameAndCode() = runBlocking {
        val other = add("Other")
        val s = saree(old, "MT-1")
        saree(other, "MT-1")
        val refused = sareeService.copyTo(s, other, "MT-1", 500, 100, "Renamed")
        assertNull(refused.first)
        assertNull(sareeService.copyTo(s, other, "MT-2", 500, 100, "  ").first)
        val copy = sareeService.copyTo(s, other, "MT-2", 500, 100, "Renamed").first!!
        assertEquals("Renamed", db.sareeDao().get(copy)!!.name)
        assertEquals("Demo", db.sareeDao().get(s)!!.name)
    }
}
