package com.saayu.collection.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** An order keeps showing the photo it was ordered from, whatever later happens to the color names. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class OrderPhotoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var service: SareeService
    private lateinit var orders: OrderService
    private var supplier = 0L
    private var saree = 0L
    private val a = "photos/11111111-1111-1111-1111-111111111111.jpg"
    private val b = "photos/22222222-2222-2222-2222-222222222222.jpg"
    private val c = "photos/33333333-3333-3333-3333-333333333333.jpg"

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        service = SareeService(db, PhotoStore(context), VideoStore(context))
        orders = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        listOf(a, b, c).forEach { File(context.filesDir, it).apply { parentFile!!.mkdirs() }.writeText(it) }
        supplier = db.wholesalerDao().insert(Wholesaler(name = "Mauli"))
        saree = (service.save(draft(listOf(a, b), color(a, "Maroon"), color(b, "Green"))) as SaveResult.Saved).id
    }

    @After fun tearDown() = db.close()

    private fun color(path: String, name: String) = ColorDraft(name, "#800000", ColorSource.TYPED, path)

    private fun draft(photos: List<String>, vararg colors: ColorDraft, id: Long = 0, replaced: Map<String, String> = emptyMap()) =
        SareeDraft(id, supplier, "Silk", "S1", 500, 100, SareeStatus.AVAILABLE, "", photos, colors.toList(), replaced = replaced)

    private suspend fun edit(photos: List<String>, vararg colors: ColorDraft, replaced: Map<String, String> = emptyMap()) =
        assertTrue(service.save(draft(photos, *colors, id = saree, replaced = replaced)) is SaveResult.Saved)

    private suspend fun order(color: String): Long {
        orders.addToCart(saree, color, 1)
        val customer = db.customerDao().insert(Customer(name = "Asha", mobile = "9800000000"))
        val id = db.orderDao().insert(SareeOrder(customerId = customer, sareeId = saree, colorName = color, sellingPrice = 600, wholesalePrice = 500))
        val line = db.cartDao().getAll().single()
        db.orderItemDao().insert(OrderItem(orderId = id, sareeId = saree, colorName = color, unitPrice = 600, unitWholesalePrice = 500, photoPath = line.photoPath))
        db.cartDao().clear()
        return id
    }

    private suspend fun line(order: Long) = orders.full(order)!!.items.single()

    @Test fun renamingAndSwappingColorNamesKeepsEachLinesPhoto() = runBlocking {
        val maroon = order("Maroon")
        edit(listOf(a, b), color(a, "Green"), color(b, "Wine Purple"))
        assertEquals(a, line(maroon).photo)
        assertEquals("Maroon", line(maroon).item.colorName)
        assertEquals(false, line(maroon).mainOnly)
    }

    @Test fun aRemovedPhotoStaysForTheOrderButAnUnusedOneIsDeleted() = runBlocking {
        val green = order("Green")
        edit(listOf(c))
        assertEquals(b, line(green).photo)
        assertTrue(File(context.filesDir, b).exists())
        assertEquals(false, File(context.filesDir, a).exists())
    }

    @Test fun aReplacedPhotoMovesTheOrderAndCartLines() = runBlocking {
        val maroon = order("Maroon")
        orders.addToCart(saree, "Maroon", 1)
        edit(listOf(c, b), color(c, "Maroon"), color(b, "Green"), replaced = mapOf(a to c))
        assertEquals(c, line(maroon).photo)
        assertEquals(c, db.cartDao().getAll().single().photoPath)
        assertEquals(false, File(context.filesDir, a).exists())
    }

    @Test fun theCartKeepsItsPhotoThroughARename() = runBlocking {
        orders.addToCart(saree, "Maroon", 1)
        edit(listOf(a, b), color(a, "Red"), color(b, "Green"))
        assertEquals(a, orders.cartData().lines.single().photo)
    }

    @Test fun aLineWithoutItsPhotoSaysSoUntilOneIsChosen() = runBlocking {
        val typed = order("Peach")
        assertEquals(a, line(typed).photo)
        assertTrue(line(typed).mainOnly)
        val before = line(typed).item
        assertTrue(orders.setItemPhoto(typed, before.id, c) is OrderResult.Invalid)
        assertTrue(orders.setItemPhoto(typed, before.id, b) is OrderResult.Ok)
        assertEquals(before.copy(photoPath = b), line(typed).item)
        assertEquals(false, line(typed).mainOnly)
    }
}
