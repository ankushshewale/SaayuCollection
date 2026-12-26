package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** Archiving a wholesaler hides their sarees and nothing else; reactivating brings back exactly what was there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReactivateTest {
    private lateinit var db: AppDatabase
    private lateinit var cart: CartStore
    private lateinit var orders: OrderService
    private lateinit var wholesalers: WholesalerService
    private lateinit var sarees: SareeService
    private lateinit var inbox: InboxService
    private var a = 0L
    private var b = 0L
    private var asha = 0L
    private var address = 0L
    private var paithani = 0L
    private var soldOut = 0L
    private var other = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        cart = CartStore(db.cartDao(), db.sareeDao())
        orders = OrderService(db, cart)
        wholesalers = WholesalerService(db)
        val photos = PhotoStore(context)
        val videos = VideoStore(context)
        sarees = SareeService(db, photos, videos, WebUploads(context))
        inbox = InboxService(db, photos, videos, sarees)
        a = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles", defaultMargin = 250, deliveryDays = 9))
        b = db.wholesalerDao().insert(Wholesaler(name = "Other Traders"))
        asha = db.customerDao().insert(Customer(name = "Asha Demo"))
        address = db.addressDao().insert(CustomerAddress(customerId = asha, address = "Lane", isDefault = true))
        paithani = saree(a, "Paithani", SareeStatus.AVAILABLE)
        soldOut = saree(a, "Jari", SareeStatus.SOLD_OUT)
        other = saree(b, "Silk", SareeStatus.AVAILABLE)
    }

    @After fun tearDown() = db.close()

    private suspend fun saree(w: Long, name: String, status: SareeStatus) =
        db.sareeDao().insert(Saree(wholesalerId = w, name = name, wholesalePrice = 1000, margin = 200, status = status))

    private suspend fun order(sareeId: Long): Long {
        orders.addToCart(sareeId, "", 1)
        return (orders.place(PlaceRequest(asha, address, paidConfirmed = true, advance = emptyMap())) as OrderResult.Ok).ids.single()
    }

    /** Everything that archiving and reactivating must leave as it was. */
    private suspend fun everything() = listOf(
        db.wholesalerDao().getAll(), db.sareeDao().getAll(0), db.orderDao().getAll(), db.orderItemDao().getAll(), db.paymentDao().getAll(),
    )

    private suspend fun money() = wholesalers.manageList().associate { it.wholesaler.id to listOf(it.owed, it.credit, it.toReview, it.sareeCount) }

    private suspend fun listed() = db.sareeDao().getListed(0).map { it.id }.toSet()

    @Test fun archivingThenReactivatingChangesNothingElse() = runBlocking {
        val sent = order(paithani)
        orders.markSent(sent); orders.confirm(sent); orders.payWholesaler(sent, PayMethod.UPI, "")
        orders.cancel(sent, com.saayu.collection.domain.Money.OUT_OF_STOCK)
        orders.setArchived(sent, true)
        val unpaid = order(paithani)
        orders.markSent(unpaid); orders.confirm(unpaid)
        val before = everything()
        val moneyBefore = money()
        val listedBefore = listed()

        assertTrue(wholesalers.archive(a))
        assertEquals(setOf(other), listed())
        assertEquals("Archived ones stay listed, with the same balances", moneyBefore, money())
        assertEquals(before.drop(1), everything().drop(1))

        assertEquals(WholesalerResult.Saved(a), wholesalers.reactivate(a))
        assertEquals(before, everything())
        assertEquals(listedBefore, listed())
        assertEquals(SareeStatus.SOLD_OUT, db.sareeDao().get(soldOut)!!.status)
    }

    @Test fun anArchivedWholesalerWithNothingOwedIsStillListed() = runBlocking {
        wholesalers.archive(a)
        val row = wholesalers.manageList().single { it.wholesaler.id == a }
        assertTrue(row.wholesaler.isArchived)
        assertEquals(listOf(0, 0, 0, 2), listOf(row.owed, row.credit, row.toReview, row.sareeCount))
        assertTrue(wholesalers.overview().none { it.wholesaler.id == a })
    }

    @Test fun moneyListsAndTheOrderPageStillWorkWhileArchived() = runBlocking {
        val id = order(paithani)
        orders.markSent(id); orders.confirm(id)
        val cancelled = order(paithani)
        orders.cancel(cancelled, com.saayu.collection.domain.Money.OUT_OF_STOCK)
        wholesalers.archive(a)
        assertEquals("Mauli Textiles", orders.moneyLists(0).advances.single().wholesalerName)
        assertEquals("Mauli Textiles", orders.full(id)!!.wholesaler!!.name)
        assertEquals(OrderResult.Ok(), orders.payWholesaler(id, PayMethod.UPI, ""))
        assertEquals(1000, db.paymentDao().totalPaidOut(id))
    }

    @Test fun nothingOfAnArchivedWholesalerCanBeAddedOrOrdered() = runBlocking {
        orders.addToCart(paithani, "", 1)
        wholesalers.archive(a)

        assertEquals("The cart line stays, marked", true, orders.cartData().archived)
        assertEquals(1, orders.cartData().lines.size)
        val placed = orders.place(PlaceRequest(asha, address, paidConfirmed = true, advance = emptyMap()))
        assertTrue(placed is OrderResult.Invalid)
        assertTrue(db.orderDao().getAll().isEmpty())

        cart.clear()
        assertEquals(AddResult.ARCHIVED, orders.addToCart(paithani, "", 1))
        orders.addToCart(other, "", 1)
        assertEquals("A full cart is not thrown away for it", AddResult.ARCHIVED, orders.addToCart(paithani, "", 1, startNew = true))
        assertEquals(listOf(other), cart.items().map { it.sareeId })

        assertEquals(listOf(other), db.sareeDao().observeListed(0).first().map { it.id })
        assertTrue(sarees.cards(0).map { it.saree.id } == listOf(other))
        assertTrue(sarees.cards(a).isEmpty())
        assertNull(sarees.copyTo(other, a, "", 500, 100).first)
        assertTrue(sarees.save(SareeDraft(wholesalerId = a, name = "New", code = "", price = 500, margin = 100, status = SareeStatus.AVAILABLE, notes = "", photoPaths = emptyList(), colors = emptyList())) is SaveResult.Invalid)
        assertTrue("A saree already theirs can still be corrected", sarees.save(SareeDraft(id = paithani, wholesalerId = a, name = "Paithani silk", code = "", price = 1000, margin = 200, status = SareeStatus.AVAILABLE, notes = "", photoPaths = emptyList(), colors = emptyList())) is SaveResult.Saved)
        assertTrue(sarees.save(SareeDraft(id = other, wholesalerId = a, name = "Silk", code = "", price = 1000, margin = 200, status = SareeStatus.AVAILABLE, notes = "", photoPaths = emptyList(), colors = emptyList())) is SaveResult.Invalid)

        assertEquals(0, sarees.logPosted(setOf(paithani)))
        assertTrue(sarees.posts(paithani).isEmpty())

        val compose = ComposeService(db, orders) { "" }
        assertTrue(compose.sarees(listOf(paithani)).input.sarees.isEmpty())
        assertEquals(listOf("Silk"), compose.sarees(listOf(paithani, other)).input.sarees.map { it.name })

        wholesalers.reactivate(a)
        assertEquals(setOf(paithani, soldOut, other), listed())
        assertEquals(1, compose.sarees(listOf(paithani)).input.sarees.size)
    }

    @Test fun twoActiveWholesalersNeverTakeTheSameName() = runBlocking {
        val count = { runBlocking { db.wholesalerDao().getAll().size } }
        assertTrue(wholesalers.save(WholesalerDraft(name = "  mauli   TEXTILES ")) is WholesalerResult.Invalid)
        assertTrue(wholesalers.save(WholesalerDraft(id = b, name = "Mauli Textiles")) is WholesalerResult.Invalid)
        assertEquals(2, count())

        wholesalers.archive(a)
        assertEquals(WholesalerResult.NameArchived(a, "Mauli Textiles", 2), wholesalers.save(WholesalerDraft(name = "mauli textiles")))
        assertEquals(2, count())

        // An older install may already hold two with one name: reactivating then asks for another.
        val twin = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        assertEquals(WholesalerResult.NameTaken("Mauli Textiles"), wholesalers.reactivate(a))
        assertTrue(db.wholesalerDao().get(a)!!.isArchived)
        assertEquals(WholesalerResult.NameTaken("Other Traders"), wholesalers.reactivate(a, "other traders"))
        assertTrue(wholesalers.reactivate(a, "  ") is WholesalerResult.Invalid)
        assertEquals(WholesalerResult.Saved(a), wholesalers.reactivate(a, "Mauli (old)"))
        assertEquals("Mauli (old)", db.wholesalerDao().get(a)!!.name)
        assertEquals("Mauli Textiles", db.wholesalerDao().get(twin)!!.name)
        assertEquals(9, db.wholesalerDao().get(a)!!.deliveryDays)
        assertEquals(listOf(paithani, soldOut).sorted(), db.sareeDao().getListed(a).map { it.id }.sorted())
    }

    @Test fun wholesalersThatAlreadyShareANameCanStillBeEdited() = runBlocking {
        val twin = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        assertEquals(WholesalerResult.Saved(twin), wholesalers.save(WholesalerDraft(id = twin, name = "Mauli Textiles", margin = 50)))
    }

    @Test fun onlyAnArchivedWholesalerCanBeReactivated() = runBlocking {
        assertTrue(wholesalers.reactivate(a) is WholesalerResult.Invalid)
        assertTrue(wholesalers.reactivate(999) is WholesalerResult.Invalid)
        assertFalse(db.wholesalerDao().get(a)!!.isArchived)
    }

    @Test fun anInboxDraftOfAnArchivedWholesalerCanBeAddedAfterReactivating() = runBlocking {
        val id = inbox.startShare(1)
        val bitmap = Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        inbox.addPhoto(id, ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())
        inbox.keepAsNewDraft(id)
        assertEquals(InboxResult.Ok(id), inbox.saveFields(id, InboxFields(a, "Georgette", "", "", 799, 200, emptyMap()), null, review = false))
        inbox.markReady(id, null)
        wholesalers.archive(a)
        assertTrue(inbox.convert(id, db.inboxDao().draft(id)!!.rev) is InboxResult.Invalid)
        wholesalers.reactivate(a)
        assertTrue(inbox.convert(id, db.inboxDao().draft(id)!!.rev) is InboxResult.Ok)
    }
}
