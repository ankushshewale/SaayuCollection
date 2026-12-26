package com.saayu.collection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.saayu.collection.data.AppText
import com.saayu.collection.data.ColorSource
import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.domain.shippedTo
import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeColor
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.SareeColors
import java.io.File
import java.io.FileOutputStream
import java.util.Random
import java.util.UUID

/**
 * Sample data for the demo build only: two wholesalers, eight sarees with made-up photos, five customers and
 * orders in every stage, so the whole flow can be tried. Customers and wholesalers share one demo number. Runs once.
 */
object DemoData {
    private const val DAY = 24L * 60 * 60 * 1000

    /** Every demo customer and wholesaler uses this number, so a WhatsApp share opens one real chat to look at. */
    private const val DEMO_NUMBER = "7218582828"

    suspend fun seedIfNeeded(context: Context, c: AppContainer) {
        val prefs = context.getSharedPreferences("demo", Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false) || c.wholesalers.getActive().isNotEmpty()) return
        seed(context, c)
        prefs.edit().putBoolean("seeded", true).apply()
    }

    private class Spec(
        val wholesaler: Int,
        val name: String,
        val code: String,
        val wholesale: Int,
        val margin: Int,
        val status: SareeStatus,
        val notes: String,
        val colors: List<String>,
    )

    private suspend fun seed(context: Context, c: AppContainer) {
        val now = System.currentTimeMillis()
        c.appTexts.put(AppText(AppText.TERMS, "Terms and conditions\n- Full payment in advance is required to confirm the order.\n- Please share an unboxing video if the saree is damaged.\n- No return or exchange on cut or used sarees.\n- Colors may look slightly different on screen.\n- Delivery takes 7 to 10 days after payment."))
        c.appTexts.put(AppText(AppText.SHOP_PHONE, "9000000000"))
        c.appTexts.put(AppText(AppText.SHOP_ADDRESS, "Saayu's Collection, Demo Lane, Pune 411001"))

        val mauli = c.wholesalers.insert(Wholesaler(name = "Mauli Textiles", whatsappNumber = DEMO_NUMBER, deliveryDays = 8, defaultMargin = 150))
        val nidhi = c.wholesalers.insert(Wholesaler(name = "Nidhi Creation", whatsappNumber = DEMO_NUMBER, deliveryDays = 7, defaultMargin = 160))
        val shops = listOf(mauli, nidhi)

        val specs = listOf(
            Spec(1, "Handloom khadi cotton", "NC-101", 640, 160, SareeStatus.AVAILABLE, "Pure handloom khadi cotton\nWoven border with tassels\nWith blouse piece", listOf("Red", "Purple", "Olive", "Maroon", "Rani Pink")),
            Spec(1, "Space silk party wear saree", "NC-118", 950, 150, SareeStatus.AVAILABLE, "Soft space silk\nHeavy sequin border\nUnstitched blouse piece", listOf("Maroon", "Red", "Purple", "Black", "Navy Blue")),
            Spec(0, "Cotton mulmul block print", "MT-204", 520, 130, SareeStatus.AVAILABLE, "Soft mulmul cotton\nHand block print\nLength 6.3 m", listOf("Mustard", "Teal", "Peach")),
            Spec(0, "Banarasi silk festive saree", "MT-310", 1450, 250, SareeStatus.AVAILABLE, "Banarasi silk\nGold zari weaving\nRich pallu", listOf("Royal Blue", "Green", "Magenta")),
            Spec(0, "Linen daily wear saree", "MT-122", 480, 120, SareeStatus.AVAILABLE, "Cotton linen\nLight and easy to wear", listOf("Beige", "Grey", "Sky Blue")),
            Spec(1, "Georgette handwork saree", "NC-130", 1100, 200, SareeStatus.AVAILABLE, "Georgette\nHand embroidery border", listOf("Wine", "Bottle Green")),
            Spec(1, "Chanderi silk saree", "NC-145", 780, 170, SareeStatus.NOT_POSTED, "Chanderi silk cotton\nLight zari border", listOf("Pink", "Yellow", "Turquoise")),
            Spec(0, "Soft cotton check saree", "MT-150", 420, 100, SareeStatus.SOLD_OUT, "Daily wear cotton\nCheck pattern", listOf("Orange", "Navy Blue")),
        )

        val random = Random(7)
        val sareeIds = mutableListOf<Long>()
        val photoOf = mutableMapOf<Pair<Int, String>, String>()
        specs.forEachIndexed { index, s ->
            val id = c.sarees.insert(
                Saree(
                    wholesalerId = shops[s.wholesaler], name = s.name, code = s.code, wholesalePrice = s.wholesale, margin = s.margin,
                    status = s.status, notes = s.notes, createdAt = now - (specs.size - index) * DAY,
                ),
            )
            sareeIds += id
            s.colors.forEachIndexed { order, colorName ->
                val named = SareeColors.byName(colorName)
                val rgb = named?.hex ?: 0x888888
                val path = "photos/${UUID.randomUUID()}.jpg"
                drawSaree(c.photos.file(path), rgb, random.nextInt(3))
                c.sareePhotos.insert(SareePhoto(sareeId = id, filePath = path, sortOrder = order))
                c.sareeColors.insert(
                    SareeColor(sareeId = id, colorName = colorName, colorHex = SareeColors.hexString(rgb), source = ColorSource.SUGGESTED, photoPath = path),
                )
                photoOf[index to colorName] = path
            }
        }

        val homes = mutableMapOf<Long, CustomerAddress>()
        suspend fun customer(name: String, mobile: String, address: String, city: String, taluka: String, district: String, pincode: String): Long {
            val id = c.customers.insert(Customer(name = name, mobile = mobile))
            val home = CustomerAddress(
                customerId = id, label = "Home", receiverName = name, receiverMobile = mobile, address = address, city = city, taluka = taluka,
                district = district, state = "Maharashtra", pincode = pincode, isDefault = true,
            )
            homes[id] = home.copy(id = c.addresses.insert(home))
            return id
        }
        val priya = customer("Priya Deshmukh", DEMO_NUMBER, "Flat 12, Shivaji Nagar", "Pune", "Pune City", "Pune", "411005")
        val anita = customer("Anita Kulkarni", DEMO_NUMBER, "34 Gangapur Road", "Nashik", "Nashik", "Nashik", "422013")
        val sunita = customer("Sunita Patil", DEMO_NUMBER, "At Post Kagal, Near Bus Stand", "Kagal", "Kagal", "Kolhapur", "416216")
        val meera = customer("Meera Joshi", DEMO_NUMBER, "B-702, Lotus Heights, Andheri East", "Mumbai", "Andheri", "Mumbai Suburban", "400069")
        val kavita = customer("Kavita Shinde", DEMO_NUMBER, "Plot 8, Karanje Naka", "Satara", "Satara", "Satara", "415002")
        // Meera also has an office, with its own receiver.
        val meeraOffice = CustomerAddress(
            customerId = meera, label = "Office", receiverName = "Rohan Joshi", receiverMobile = DEMO_NUMBER, address = "Office 4, Business Park, Bandra Kurla Complex",
            city = "Mumbai", taluka = "Bandra", district = "Mumbai Suburban", state = "Maharashtra", pincode = "400051",
        ).let { it.copy(id = c.addresses.insert(it)) }

        data class Line(val saree: Int, val color: String, val qty: Int = 1)
        suspend fun order(customer: Long, lines: List<Line>, status: OrderStatus, paid: Int, orderedDaysAgo: Int, to: CustomerAddress? = null, build: (SareeOrder) -> SareeOrder = { it }): Long {
            val total = lines.sumOf { (specs[it.saree].wholesale + specs[it.saree].margin) * it.qty }
            val wholesaleTotal = lines.sumOf { specs[it.saree].wholesale * it.qty }
            val orderedAt = now - orderedDaysAgo * DAY
            val base = SareeOrder(
                customerId = customer, sareeId = sareeIds[lines.first().saree], colorName = lines.first().color,
                sellingPrice = total, wholesalePrice = wholesaleTotal, status = status, orderedAt = orderedAt,
            ).shippedTo(to ?: homes.getValue(customer), null)
            val id = c.orders.insert(build(base))
            lines.forEach {
                c.orderItems.insert(
                    OrderItem(
                        orderId = id, sareeId = sareeIds[it.saree], colorName = it.color, quantity = it.qty,
                        photoPath = c.sareeColors.get(sareeIds[it.saree]).firstOrNull { s -> s.colorName == it.color && s.photoPath.isNotBlank() }?.photoPath.orEmpty(),
                        unitPrice = specs[it.saree].wholesale + specs[it.saree].margin, unitWholesalePrice = specs[it.saree].wholesale,
                    ),
                )
            }
            if (paid > 0) c.payments.insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = paid, method = PayMethod.UPI, paidAt = orderedAt + DAY / 4, note = "Demo UPI"))
            return id
        }
        suspend fun paidToWholesaler(orderId: Long, amount: Int, daysAgo: Int) {
            c.payments.insert(Payment(orderId = orderId, direction = PaymentDirection.OUT, amount = amount, method = PayMethod.BANK_TRANSFER, paidAt = now - daysAgo * DAY, note = "Demo transfer"))
        }

        // Every order is paid in full in advance. This one is ready to send to the wholesaler.
        order(priya, listOf(Line(0, "Purple")), OrderStatus.PLACED, 800, 0)
        // Same customer, a second address: a separate order, tracked on its own.
        order(meera, listOf(Line(0, "Purple")), OrderStatus.PLACED, 800, 0, meeraOffice)
        // Confirmed by the wholesaler: next, pay the wholesaler.
        order(anita, listOf(Line(1, "Maroon")), OrderStatus.CONFIRMED, 1100, 2) {
            it.copy(sentToWholesalerAt = now - 1 * DAY)
        }
        // Confirmed and paid to the wholesaler: waiting for it to ship.
        val ready = order(sunita, listOf(Line(3, "Royal Blue")), OrderStatus.CONFIRMED, 1700, 3) {
            it.copy(sentToWholesalerAt = now - 2 * DAY)
        }
        paidToWholesaler(ready, 1450, 1)
        // Two sarees from one wholesaler, sent and waiting.
        order(meera, listOf(Line(2, "Mustard"), Line(4, "Beige")), OrderStatus.SENT_TO_WHOLESALER, 1250, 3) {
            it.copy(sentToWholesalerAt = now - 2 * DAY)
        }
        // Shipped.
        val shipped = order(kavita, listOf(Line(5, "Wine")), OrderStatus.SHIPPED, 1300, 5) {
            it.copy(sentToWholesalerAt = now - 4 * DAY, expectedAt = now + 3 * DAY, shippedAt = now - 2 * DAY, courier = "DTDC", trackingNumber = "D1234567890")
        }
        paidToWholesaler(shipped, 1100, 4)
        // Delivered.
        val delivered = order(priya, listOf(Line(6, "Pink")), OrderStatus.DELIVERED, 950, 16) {
            it.copy(sentToWholesalerAt = now - 14 * DAY, shippedAt = now - 11 * DAY, deliveredAt = now - 7 * DAY, expectedAt = now - 6 * DAY, courier = "India Post", trackingNumber = "EE123456789IN")
        }
        paidToWholesaler(delivered, 780, 13)
        // Delayed: shipped, and past its expected date.
        val late = order(anita, listOf(Line(7, "Navy Blue")), OrderStatus.SHIPPED, 520, 14) {
            it.copy(sentToWholesalerAt = now - 12 * DAY, shippedAt = now - 8 * DAY, expectedAt = now - 2 * DAY, courier = "DTDC", trackingNumber = "D5550001112")
        }
        paidToWholesaler(late, 420, 10)
        // Shipped with an open problem.
        order(sunita, listOf(Line(4, "Sky Blue")), OrderStatus.SHIPPED, 600, 9) {
            it.copy(sentToWholesalerAt = now - 8 * DAY, shippedAt = now - 5 * DAY, expectedAt = now - 1 * DAY, courier = "Blue Dart", trackingNumber = "BD998877665", issueNote = "Small tear near the border. Unboxing video taken.")
        }
        // Cancelled.
        order(meera, listOf(Line(7, "Orange")), OrderStatus.CANCELLED, 0, 6)
        // More ready to ship, for trying parcel labels: two for one customer at one address, and two single ones.
        listOf(meera to Line(3, "Green"), meera to Line(4, "Grey"), priya to Line(2, "Teal"), kavita to Line(3, "Magenta")).forEach { (who, line) ->
            val spec = specs[line.saree]
            val id = order(who, listOf(line), OrderStatus.CONFIRMED, spec.wholesale + spec.margin, 3) { it.copy(sentToWholesalerAt = now - 2 * DAY) }
            paidToWholesaler(id, spec.wholesale, 1)
        }
    }

    /** Draws a made-up saree photo: folded saree with a zari border and tassels on a woven mat, and a blouse piece. */
    private fun drawSaree(file: File, rgb: Int, variant: Int) {
        val w = 960
        val h = 1200
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val base = Color.rgb((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
        fun shade(color: Int, f: Float) = Color.rgb(
            (Color.red(color) * f).toInt().coerceIn(0, 255), (Color.green(color) * f).toInt().coerceIn(0, 255), (Color.blue(color) * f).toInt().coerceIn(0, 255),
        )

        // Woven mat.
        canvas.drawColor(Color.rgb(200, 178, 126))
        p.strokeWidth = 2f
        for (x in 0 until w step 6) {
            p.color = if (x % 12 == 0) Color.rgb(184, 160, 108) else Color.rgb(214, 192, 140)
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), p)
        }

        // Folded saree.
        val left = 330f
        val top = 150f
        val right = 860f
        val bottom = 930f
        p.color = base
        canvas.drawRoundRect(left, top, right, bottom, 14f, 14f, p)
        p.strokeWidth = 3f
        for (y in top.toInt() until bottom.toInt() step 9) {
            p.color = shade(base, if (y % 18 == 0) 0.92f else 1.06f)
            canvas.drawLine(left + 4, y.toFloat(), right - 4, y.toFloat(), p)
        }
        // Zari border along both sides and the bottom edge.
        val gold = Color.rgb(212, 175, 55)
        p.color = gold
        canvas.drawRect(left, top, left + 26f, bottom, p)
        canvas.drawRect(right - 26f, top, right, bottom, p)
        p.color = shade(gold, 0.8f)
        canvas.drawRect(left + 34f, top, left + 40f, bottom, p)
        canvas.drawRect(right - 40f, top, right - 34f, bottom, p)
        // Motifs by variant.
        p.color = shade(gold, 1.05f)
        when (variant) {
            0 -> for (y in (top + 70).toInt() until (bottom - 40).toInt() step 110) for (x in (left + 120).toInt() until (right - 100).toInt() step 130) canvas.drawCircle(x.toFloat(), y.toFloat(), 9f, p)
            1 -> for (y in (top + 60).toInt() until (bottom - 40).toInt() step 90) canvas.drawRect(left + 70f, y.toFloat(), right - 70f, y + 6f, p)
            else -> for (y in (top + 70).toInt() until (bottom - 40).toInt() step 100) for (x in (left + 110).toInt() until (right - 100).toInt() step 110) {
                canvas.drawRect(x.toFloat(), y.toFloat(), x + 16f, y + 16f, p)
            }
        }
        // Tassels.
        val tassel = shade(base, 0.7f)
        var x = left + 10f
        var i = 0
        while (x < right - 10f) {
            p.color = if (i % 2 == 0) tassel else Color.rgb(232, 160, 176)
            p.strokeWidth = 7f
            canvas.drawLine(x, bottom, x + (if (i % 2 == 0) 4f else -4f), bottom + 80f + (i % 3) * 14f, p)
            x += 14f
            i++
        }

        // Blouse piece in a contrasting color.
        val blouse = Color.rgb(255 - Color.red(base), 255 - Color.green(base), 255 - Color.blue(base)).let { shade(it, 0.85f) }
        p.color = blouse
        canvas.drawRoundRect(90f, 330f, 340f, 640f, 10f, 10f, p)
        p.color = shade(blouse, 1.15f)
        p.strokeWidth = 4f
        for (y in 345 until 630 step 24) for (xx in 105 until 330 step 36) canvas.drawCircle(xx.toFloat(), y.toFloat(), 6f, p)

        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        bmp.recycle()
    }
}
