package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.ParcelLabel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShippingServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var orders: OrderService
    private lateinit var inbox: InboxService
    private lateinit var store: ParcelStore
    private lateinit var shipping: ShippingService
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** What the fake reader "sees" in the next photos. */
    private var label = LabelRead(emptyList(), "")
    private var wholesaler = 0L
    private var saree = 0L
    private var customer = 0L
    private var address = 0L
    private var shade = 0

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        val photos = PhotoStore(context)
        val videos = VideoStore(context)
        orders = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        inbox = InboxService(db, photos, videos, SareeService(db, photos, videos))
        store = ParcelStore(context)
        shipping = ShippingService(db, orders, store, inbox, { label })
        wholesaler = db.wholesalerDao().insert(Wholesaler(name = "Demo Wholesaler", deliveryDays = 7))
        saree = db.sareeDao().insert(Saree(wholesalerId = wholesaler, name = "Demo Silk", wholesalePrice = 500, margin = 100))
        customer = db.customerDao().insert(Customer(name = "Meera Example", mobile = "9000000002"))
        address = db.addressDao().insert(CustomerAddress(customerId = customer, address = "4 Mock Road", pincode = "422999"))
        Unit
    }

    @After fun tearDown() = db.close()

    private suspend fun readyOrder(pincode: String = "422999", paidOut: Int = 500): Long {
        val id = db.orderDao().insert(
            SareeOrder(
                customerId = customer, sareeId = saree, sellingPrice = 600, wholesalePrice = 500, status = OrderStatus.CONFIRMED,
                addressId = address, shipName = "Meera Example", shipMobile = "9000000002", shipAddress = "4 Mock Road", shipPincode = pincode,
            ),
        )
        db.orderItemDao().insert(OrderItem(orderId = id, sareeId = saree, unitPrice = 600, unitWholesalePrice = 500))
        db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = 600))
        if (paidOut > 0) db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.OUT, amount = paidOut))
        return id
    }

    private fun picture(): ByteArray {
        val b = Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt() or (++shade * 40)) }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun meeraLabel(docket: String = "1000000017") =
        LabelRead(listOf(docket), "SHREE ANJANI COURIER\n$docket\nMeera Example\n4 Mock Road PIN 422999 Ph 90000 00002")

    private suspend fun parcel(read: LabelRead = meeraLabel()): Long {
        label = read
        val id = shipping.addPhoto(picture())!!
        shipping.readPending()
        return id
    }

    private suspend fun pick(vararg ids: Long) = shipping.readyOrders().filter { it.id in ids }.map { Pick(it.id, it.key) }

    private suspend fun confirm(parcelId: Long, picks: List<Pick>) = shipping.confirm(parcelId, db.shippingDao().parcel(parcelId)!!.rev, picks, "Phone")

    private fun refused(r: ShippingResult) = (r as ShippingResult.Refused).message

    @Test fun onlyOrdersPaidToTheWholesalerAreOfferedAndTheOriginalIsKeptUnchanged() = runBlocking {
        val ready = readyOrder()
        readyOrder(paidOut = 0)
        val bytes = picture()
        label = meeraLabel("0012345678")
        val id = shipping.addPhoto(bytes)!!
        shipping.readPending()
        val p = shipping.board().parcel(id)!!
        assertEquals(listOf(ready), p.candidates.map { it.orderId })
        assertEquals(ready, p.preselected)
        assertEquals("0012345678", p.parcel.docket)
        assertEquals("ok", p.confidence.level)
        assertArrayEquals(bytes, store.file(p.photos.single().filePath).readBytes())
    }

    @Test fun confirmShipsTheOrderAttachesThePhotoAndForgetsTheReadText() = runBlocking {
        val order = readyOrder()
        val id = parcel()
        assertEquals(ShippingResult.Ok(listOf(order)), confirm(id, pick(order)))
        val o = db.orderDao().get(order)!!
        assertEquals(OrderStatus.SHIPPED, o.status)
        assertEquals("1000000017", o.trackingNumber)
        assertEquals(ParcelLabel.ANJANI, o.courier)
        assertNotNull(o.expectedAt)
        assertEquals("", db.shippingDao().parcel(id)!!.labelText)
        val shipment = shipping.shipment(order)!!
        assertEquals(1, shipment.photos.size)
        assertTrue(shipment.message.contains("?awb=1000000017"))
        assertEquals(1, shipment.history.size)
        assertEquals(0, shipping.board().pending.size)
    }

    @Test fun aCombinedParcelNeedsTheSameDeliveryAndShipsAllOrNone() = runBlocking {
        val a = readyOrder()
        val b = readyOrder()
        val other = readyOrder(pincode = "411111")
        val id = parcel()
        assertNull(shipping.board().parcel(id)!!.preselected)
        assertTrue(refused(confirm(id, pick(a, other))).contains("same customer"))

        // The second order's address changes between review and confirm: neither ships.
        val seen = pick(a, b)
        db.orderDao().update(db.orderDao().get(b)!!.copy(shipAddress = "99 New Road"))
        assertTrue(refused(confirm(id, seen)).contains("changed"))
        assertEquals(OrderStatus.CONFIRMED, db.orderDao().get(a)!!.status)
        db.orderDao().update(db.orderDao().get(b)!!.copy(shipAddress = "4 Mock Road"))

        assertEquals(ShippingResult.Ok(listOf(a, b)), confirm(id, pick(a, b)))
        assertEquals(listOf(b), shipping.shipment(a)!!.sameParcel)
    }

    @Test fun confirmRefusesACancelledOrAlreadyShippedOrder() = runBlocking {
        val order = readyOrder()
        val id = parcel()
        val seen = pick(order)
        orders.cancel(order)
        assertTrue(refused(confirm(id, seen)).contains("cancelled"))
        assertEquals(ParcelState.PENDING, db.shippingDao().parcel(id)!!.state)
    }

    @Test fun aDocketAlreadyOnAShippedOrderIsRefused() = runBlocking {
        val first = readyOrder()
        val second = readyOrder()
        orders.ship(first, ParcelLabel.ANJANI, "1000000017")
        val id = parcel()
        assertEquals(first, shipping.board().parcel(id)!!.duplicateOrderId)
        assertNull(shipping.board().parcel(id)!!.preselected)
        assertTrue(refused(confirm(id, pick(second))).contains("already on order"))
        assertEquals(first, shipping.docketOnOrder("10000 00017", second))
    }

    @Test fun aSecondPhotoOfTheSameDocketCanBeGrouped() = runBlocking {
        readyOrder()
        val first = parcel()
        val second = parcel()
        assertEquals(first, shipping.board().parcel(second)!!.sameAs)
        shipping.group(second, first)
        assertEquals(2, shipping.board().parcel(first)!!.photos.size)
        assertEquals(1, shipping.board().pending.size)
    }

    @Test fun aChangedParcelMustBeReviewedAgain() = runBlocking {
        val order = readyOrder()
        val id = parcel()
        val rev = db.shippingDao().parcel(id)!!.rev
        shipping.setDocket(id, "1000000099")
        assertTrue(refused(shipping.confirm(id, rev, pick(order), "Laptop")).contains("changed"))
        assertEquals("Entered or chosen by you", shipping.board().parcel(id)!!.confidence.label)
    }

    @Test fun correctAndUndoNeedAReasonKeepHistoryAndActOnTheWholeParcel() = runBlocking {
        val a = readyOrder()
        val b = readyOrder()
        val id = parcel()
        confirm(id, pick(a, b))
        assertTrue(refused(shipping.correctDocket(a, "1000000025", " ", "Phone")).contains("reason"))
        assertEquals(ShippingResult.Ok(listOf(a, b)), shipping.correctDocket(a, "1000000025", "misread", "Phone"))
        assertEquals("1000000025", db.orderDao().get(b)!!.trackingNumber)

        assertEquals(ShippingResult.Ok(listOf(a, b)), shipping.undo(b, "wrong order", "Laptop"))
        val o = db.orderDao().get(a)!!
        assertEquals(OrderStatus.CONFIRMED, o.status)
        assertEquals("", o.trackingNumber)
        assertNull(o.shippedAt)
        assertNull(o.expectedAt)
        assertNull(db.shippingDao().linkOf(a))
        assertEquals(3, db.shippingDao().events(a).size)
        shipping.readPending()
        assertEquals("1000000025", shipping.board().parcel(id)!!.parcel.docket)

        confirm(id, pick(a))
        orders.markDelivered(a)
        assertTrue(refused(shipping.undo(a, "late", "Phone")).contains("not in Shipped"))
        assertTrue(!shipping.shipment(a)!!.canFix)
    }

    @Test fun manualShippingWithAndWithoutAPhoto() = runBlocking {
        val a = readyOrder()
        val b = readyOrder()
        assertEquals(ShippingResult.Ok(listOf(a)), shipping.shipManually(a, "DTDC", "D1", picture(), "Phone"))
        assertEquals(1, shipping.shipment(a)!!.photos.size)
        assertEquals(ShippingResult.Ok(listOf(b)), shipping.shipManually(b, "DTDC", "D2", null, "Phone"))
        assertEquals(0, shipping.shipment(b)!!.photos.size)
        // A refused shipment keeps no file.
        val before = store.dir.listFiles()!!.size
        refused(shipping.shipManually(b, "DTDC", "D3", picture(), "Phone"))
        assertEquals(before, store.dir.listFiles()!!.size)
    }

    @Test fun discardRemovesTheParcelAndItsFile() = runBlocking {
        val id = parcel()
        val file = store.file(db.shippingDao().photosOf(id).single().filePath)
        shipping.discard(id)
        assertTrue(!file.exists())
        assertEquals(0, shipping.board().pending.size)
    }

    @Test fun aSharedPhotoBecomesAParcelWithItsOriginalBytes() = runBlocking {
        val bytes = picture()
        val share = inbox.startShare(1)
        store.keepShareOriginal(share, bytes)
        inbox.addPhoto(share, bytes)
        assertEquals(1, shipping.takeShare(share))
        assertNull(db.inboxDao().draft(share))
        val path = db.shippingDao().photos().single().filePath
        assertArrayEquals(bytes, store.file(path).readBytes())
        assertEquals(listOf(path.substringAfter('/')), store.dir.list()!!.toList())
        // The inbox's smaller copy went with the share.
        assertEquals(0, File(context.filesDir, "photos").list()!!.size)
    }

    @Test fun originalsOfASortedShareAreDropped() = runBlocking {
        val bytes = picture()
        val share = inbox.startShare(1)
        store.keepShareOriginal(share, bytes)
        inbox.addPhoto(share, bytes)
        shipping.sweepShares()
        assertNotNull(store.shareOriginal(share, store.hash(bytes)))
        inbox.keepAsNewDraft(share)
        shipping.sweepShares()
        assertNull(store.shareOriginal(share, store.hash(bytes)))
    }
}
