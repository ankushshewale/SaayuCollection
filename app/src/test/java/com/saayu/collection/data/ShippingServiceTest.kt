package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.LabelRegion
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
    private var area = LabelRead(emptyList(), "")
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
        shipping = ShippingService(db, orders, store, inbox, { _, region -> if (region == null) label else area }, { "9000007777" })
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

    private val whole = LabelRegion(0f, 0f, 1f, 1f)
    private suspend fun reread(id: Long, read: LabelRead): ShippingResult {
        area = read
        return shipping.reread(id, db.shippingDao().photosOf(id).first().id, whole)
    }
    private suspend fun now(id: Long) = shipping.board().parcel(id)!!

    @Test fun aPrintedNumberAloneWaitsForATap() = runBlocking {
        val id = parcel(LabelRead(emptyList(), "SHREE ANJANI COURIER\n1000000017\nFrom\nsaayu\n9000008888"))
        assertEquals("", now(id).parcel.docket)
        assertEquals(listOf("1000000017" to "Text"), now(id).choices)
        shipping.setDocket(id, "1000000017")
        assertEquals("Entered or chosen by you", now(id).confidence.label)
    }

    @Test fun theOwnersNumberIsNeverOffered() = runBlocking {
        val id = parcel(LabelRead(emptyList(), "9000007777"))
        assertTrue(now(id).choices.isEmpty())
    }

    @Test fun readingThePartInViewFillsFromABarcodeAndNeverReplacesTypedText() = runBlocking {
        val id = parcel(LabelRead(emptyList(), ""))
        val found = LabelRead(listOf("1000000017"), "SHREE ANJANI COURIER\n1000000017")
        assertTrue(reread(id, found) is ShippingResult.Ok)
        assertEquals("1000000017", now(id).parcel.docket)
        assertEquals("ok", now(id).confidence.level)
        assertEquals(ParcelLabel.ANJANI, now(id).parcel.courier)
        shipping.setDocket(id, "1000000099")
        reread(id, found)
        assertEquals("1000000099", now(id).parcel.docket)
        assertEquals(listOf("1000000017" to "Barcode and text"), now(id).choices)
    }

    @Test fun nothingFoundInTheViewLeavesEverythingAsItWas() = runBlocking {
        val id = parcel()
        val before = db.shippingDao().parcel(id)
        assertTrue(refused(reread(id, LabelRead(emptyList(), "MARKET AREA"))).contains("No number"))
        assertEquals(before, db.shippingDao().parcel(id))
    }

    @Test fun aDifferentNumberInTheViewLeavesBothToChoose() = runBlocking {
        val id = parcel()
        reread(id, LabelRead(listOf("1000000025"), "1000000025"))
        assertEquals("", now(id).parcel.docket)
        assertEquals(setOf("1000000017", "1000000025"), now(id).choices.map { it.first }.toSet())
        // Reading the same number again keeps it sure.
        val other = parcel()
        reread(other, LabelRead(emptyList(), "1000000017"))
        assertEquals("ok", now(other).confidence.level)
    }

    @Test fun trackingCanBeResharedAnyNumberOfTimesAndChangesNothing() = runBlocking {
        val order = readyOrder()
        val id = parcel()
        confirm(id, pick(order))
        shipping.correctDocket(order, "1000000025", "misread", "Phone")
        val saved = db.orderDao().get(order)
        val history = db.shippingDao().events(order)
        val messages = (1..3).map { shipping.shipment(order)!!.message }
        assertEquals(1, messages.distinct().size)
        assertTrue(messages.first().contains("1000000025"))
        assertTrue(messages.first().contains("?awb=1000000025"))
        assertTrue(!messages.first().contains("1000000017"))
        assertEquals(saved, db.orderDao().get(order))
        assertEquals(history, db.shippingDao().events(order))
    }

    // ----- a label photo added to an order that already left -----

    /** The list under the pending parcels is in shipment order, whenever the parcel row last changed. */
    @Test fun recentlyShippedFollowsTheShipmentDate() = runBlocking {
        val older = readyOrder()
        val newer = readyOrder()
        val first = parcel()
        confirm(first, pick(older))
        val second = parcel(meeraLabel("1000000025"))
        confirm(second, pick(newer))
        db.orderDao().update(db.orderDao().get(older)!!.copy(shippedAt = 1_000L))
        db.orderDao().update(db.orderDao().get(newer)!!.copy(shippedAt = 2_000L))
        db.shippingDao().update(db.shippingDao().parcel(first)!!.copy(updatedAt = Long.MAX_VALUE))
        val rows = shipping.board().shipped
        assertEquals(listOf(newer, older), rows.map { it.orderId })
        assertEquals(1, rows.first().units)
    }

    private suspend fun left(docket: String = "1000000017", courier: String = ParcelLabel.ANJANI, delivered: Boolean = true, pincode: String = "422999"): Long {
        val id = readyOrder(pincode)
        db.orderDao().update(
            db.orderDao().get(id)!!.copy(
                status = if (delivered) OrderStatus.DELIVERED else OrderStatus.SHIPPED, courier = courier, trackingNumber = docket,
                shippedAt = 1_000L, expectedAt = 2_000L, deliveredAt = if (delivered) 3_000L else null,
            ),
        )
        return id
    }

    private fun sticker(docket: String) = LabelRead(listOf(docket), "SHREE ANJANI COURIER\n$docket")

    private suspend fun check(order: Long, read: LabelRead, bytes: ByteArray): LabelCheck {
        label = read
        return shipping.checkLabel(order, bytes)
    }

    private suspend fun attach(order: Long, read: LabelRead, bytes: ByteArray = picture(), typed: String = "", courier: String = "", docket: String = ""): ShippingResult {
        val c = check(order, read, bytes)
        return shipping.attachPhoto(order, bytes, c.stamp, typed, courier, docket, "Phone")
    }

    private suspend fun everything() = listOf(db.orderDao().getAll().sortedBy { it.id }, db.paymentDao().getAll().sortedBy { it.id }, db.orderItemDao().getAll().sortedBy { it.id })

    @Test fun aPhotoIsAddedToADeliveredOrderAndNothingElseChanges() = runBlocking {
        val order = left()
        val before = everything()
        val bytes = picture()
        assertEquals(ShippingResult.Ok(listOf(order)), attach(order, sticker("1000000017"), bytes))
        assertEquals(before, everything())
        val s = shipping.shipment(order)!!
        assertEquals(1, s.photos.size)
        assertEquals(listOf(s.photos.single().id), s.removable)
        assertArrayEquals(bytes, store.file(s.photos.single().filePath).readBytes())
        assertTrue(s.history.single().endsWith("Label photo added later"))
        assertEquals(0, shipping.board().pending.size)
        assertEquals(ShippingResult.Ok(listOf(order)), shipping.removeAddedPhoto(order, s.photos.single().id, "wrong photo", "Phone"))
        assertEquals(before, everything())
        assertTrue(!store.file(s.photos.single().filePath).exists())
        assertEquals(0, db.shippingDao().parcels().size)
        assertEquals(2, shipping.shipment(order)!!.history.size)
    }

    @Test fun closingWithoutAttachingSavesNothing() = runBlocking {
        val order = left()
        check(order, sticker("1000000017"), picture())
        assertEquals(0, db.shippingDao().parcels().size)
        assertEquals(0, db.shippingDao().events(order).size)
        assertTrue(store.dir.listFiles().orEmpty().isEmpty())
        assertTrue(store.cacheDir.listFiles().orEmpty().none { it.name.startsWith("label-check") })
    }

    @Test fun anotherParcelsLabelIsRefused() = runBlocking {
        val order = left()
        val other = left("1000000025", pincode = "411111")
        assertTrue(refused(attach(order, sticker("1000000025"))).contains("order #$other"))
        assertTrue(refused(attach(order, sticker("1000000099"))).contains("not this order's docket"))
        assertTrue(refused(attach(order, LabelRead(listOf("EE123456785IN"), "INDIA POST"))).contains("India Post"))
        // Even a number only read as text refuses when it is another order's.
        assertTrue(refused(attach(order, LabelRead(emptyList(), "1000000025"), typed = "1000000017")).contains("order #$other"))
        val bytes = picture()
        attach(other, sticker("1000000025"), bytes)
        assertTrue(refused(attach(order, sticker("1000000017"), bytes)).contains("already on order #$other"))
        assertEquals(1, db.shippingDao().photos().size)
    }

    @Test fun anUnreadNumberHasToBeTypedFromThePhoto() = runBlocking {
        val order = left()
        val unread = LabelRead(emptyList(), "MARKET AREA")
        assertTrue(check(order, unread, picture()).mustType)
        assertTrue(refused(attach(order, unread)).contains("not this order's docket"))
        assertTrue(refused(attach(order, unread, typed = "1000000018")).contains("not this order's docket"))
        assertTrue(attach(order, unread, typed = "1000000017") is ShippingResult.Ok)
    }

    @Test fun onlyBlankTrackingIsFilledAndOnlyWhenAsked() = runBlocking {
        val order = left(docket = "", courier = "")
        val before = db.orderDao().get(order)!!
        attach(order, sticker("1000000017"))
        assertEquals(before, db.orderDao().get(order))
        assertTrue(attach(order, sticker("1000000017"), courier = ParcelLabel.ANJANI, docket = "1000000017") is ShippingResult.Ok)
        assertEquals(before.copy(courier = ParcelLabel.ANJANI, trackingNumber = "1000000017"), db.orderDao().get(order))
        assertTrue(refused(attach(order, sticker("1000000017"), docket = "1000000055")).contains("never replaced"))
        val second = left(docket = "", pincode = "411111")
        assertTrue(refused(attach(second, sticker("1000000063"), docket = "1000000071")).contains("label shows 1000000063"))
        assertTrue(refused(attach(second, LabelRead(emptyList(), ""), docket = "1000000017")).contains("already on order #$order"))
    }

    @Test fun aChangeAfterTheCheckOrACancelledOrderRefuses() = runBlocking {
        val order = left()
        val bytes = picture()
        val c = check(order, sticker("1000000017"), bytes)
        db.orderDao().update(db.orderDao().get(order)!!.copy(courier = "Anjani"))
        assertTrue(refused(shipping.attachPhoto(order, bytes, c.stamp, "", "", "", "Phone")).contains("changed"))
        db.orderDao().update(db.orderDao().get(order)!!.copy(status = OrderStatus.CANCELLED))
        assertTrue(refused(attach(order, sticker("1000000017"))).contains("Only a shipped or delivered"))
        assertEquals(0, db.shippingDao().photos().size)
        assertTrue(store.dir.listFiles().orEmpty().isEmpty())
    }

    @Test fun ordersSharingADocketGetOnePhotoOnlyWhenTheirDeliveryMatches() = runBlocking {
        val a = left()
        val b = left()
        assertEquals(listOf(a, b), check(a, sticker("1000000017"), picture()).orderIds)
        assertEquals(ShippingResult.Ok(listOf(a, b)), attach(a, sticker("1000000017")))
        assertEquals(listOf(b), shipping.shipment(a)!!.sameParcel)
        shipping.removeAddedPhoto(b, shipping.shipment(b)!!.photos.single().id, "wrong", "Laptop")
        assertEquals(0, shipping.shipment(a)!!.photos.size)
        left(pincode = "411111")
        assertTrue(refused(attach(a, sticker("1000000017"))).contains("delivery details differ"))
    }

    @Test fun aPhotoFromShippingItselfCannotBeRemovedThisWay() = runBlocking {
        val order = readyOrder()
        val id = parcel()
        confirm(id, pick(order))
        val original = shipping.shipment(order)!!.photos.single()
        assertTrue(shipping.shipment(order)!!.removable.isEmpty())
        assertTrue(refused(shipping.removeAddedPhoto(order, original.id, "x", "Phone")).contains("after shipping"))
        // A second, later photo joins the same parcel and only it can go.
        assertTrue(attach(order, sticker("1000000017")) is ShippingResult.Ok)
        val later = shipping.shipment(order)!!.removable.single()
        assertTrue(refused(shipping.removeAddedPhoto(order, later, " ", "Phone")).contains("reason"))
        shipping.removeAddedPhoto(order, later, "blurred", "Phone")
        assertEquals(listOf(original), shipping.shipment(order)!!.photos)
    }

    @Test fun aNumberReadFromTheViewCountsAndCannotHideAConflict() = runBlocking {
        val order = left()
        val other = left("1000000025", pincode = "411111")
        val bytes = picture()
        val area = com.saayu.collection.domain.LabelRegion(0f, 0f, 1f, 1f)
        var full = LabelRead(emptyList(), "MARKET AREA")
        var part = sticker("1000000017")
        val reader = ShippingService(db, orders, store, inbox, { _, a -> if (a == null) full else part })
        // Only the part in view shows the number, so nothing has to be typed.
        assertTrue(reader.checkLabel(order, bytes).mustType)
        val c = reader.checkLabel(order, bytes, listOf(area))
        assertTrue(!c.mustType && c.blocker == null)
        assertEquals("1000000017", c.suggestion)
        // The full photo shows another order's number: reading a clean part does not get past it.
        full = sticker("1000000025")
        assertTrue(reader.checkLabel(order, bytes, listOf(area)).blocker!!.contains("order #$other"))
        assertTrue(refused(reader.attachPhoto(order, bytes, c.stamp, "", "", "", "Phone", listOf(area))).contains("order #$other"))
        full = LabelRead(emptyList(), "")
        part = LabelRead(emptyList(), "")
        assertTrue(reader.checkLabel(order, bytes, listOf(area)).viewEmpty)
        part = sticker("1000000017")
        assertEquals(ShippingResult.Ok(listOf(order)), reader.attachPhoto(order, bytes, c.stamp, "", "", "", "Phone", listOf(area)))
    }
}
