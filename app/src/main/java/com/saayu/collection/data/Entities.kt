package com.saayu.collection.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SareeStatus { AVAILABLE, SOLD_OUT, NOT_POSTED }
enum class ColorSource { TYPED, SUGGESTED }
enum class OrderStatus { PLACED, PAID, SENT_TO_WHOLESALER, CONFIRMED, SHIPPED, DELIVERED, CANCELLED }
enum class PaymentDirection { IN, OUT }

/** CASH is money really received or paid; TRANSFER moves it between two orders; REFUND is money really returned. */
enum class PaymentKind { CASH, TRANSFER, REFUND }
enum class PayMethod { UPI, CASH, BANK_TRANSFER }

@Entity(tableName = "wholesaler")
data class Wholesaler(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val whatsappNumber: String = "",
    val deliveryDays: Int = 6,
    val defaultMargin: Int = 200,
    val freeShipping: Boolean = true,
    val termsText: String = "",
    val isArchived: Boolean = false,
)

@Entity(
    tableName = "saree",
    foreignKeys = [ForeignKey(Wholesaler::class, ["id"], ["wholesalerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("wholesalerId")],
)
data class Saree(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wholesalerId: Long,
    val name: String,
    val code: String = "",
    val wholesalePrice: Int,
    val margin: Int,
    val status: SareeStatus = SareeStatus.NOT_POSTED,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    val sellingPrice: Int get() = wholesalePrice + margin
}

@Entity(
    tableName = "saree_photo",
    foreignKeys = [ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sareeId")],
)
data class SareePhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sareeId: Long,
    val filePath: String,
    val originalUri: String = "",
    val isCompressed: Boolean = false,
    val sortOrder: Int = 0,
)

/** One time a saree was posted to WhatsApp Status (the person said so; WhatsApp cannot tell us). */
@Entity(
    tableName = "status_post",
    foreignKeys = [ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sareeId")],
)
data class StatusPost(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sareeId: Long,
    val postedAt: Long,
)

/** A video of a saree. The original file is kept as it is; [thumbPath] is a small JPEG of its first frame. */
@Entity(
    tableName = "saree_video",
    foreignKeys = [ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sareeId")],
)
data class SareeVideo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sareeId: Long,
    val filePath: String,
    val thumbPath: String = "",
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "saree_color",
    foreignKeys = [ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sareeId")],
)
data class SareeColor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sareeId: Long,
    val colorName: String,
    val colorHex: String = "",
    val source: ColorSource = ColorSource.TYPED,
    /** The photo this color belongs to (relative path); empty for the whole saree. */
    val photoPath: String = "",
)

/** Settings text that is the same for the whole app, such as the terms and the customer message. */
@Entity(tableName = "app_text")
data class AppText(@PrimaryKey val key: String, val value: String) {
    companion object {
        const val TERMS = "terms"
        const val TEMPLATE = "template"
        const val SHOP_PHONE = "shop_phone"
        const val SHOP_ADDRESS = "shop_address"
    }
}

@Entity(tableName = "customer")
data class Customer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mobile: String = "",
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val notes: String = "",
    val taluka: String = "",
    val district: String = "",
    val state: String = "",
)

/** One delivery address of a customer. Hidden addresses are kept for old orders but no longer offered. */
@Entity(
    tableName = "customer_address",
    foreignKeys = [ForeignKey(Customer::class, ["id"], ["customerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("customerId")],
)
data class CustomerAddress(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val label: String = "Home",
    val receiverName: String = "",
    val receiverMobile: String = "",
    val address: String = "",
    val city: String = "",
    val pincode: String = "",
    val taluka: String = "",
    val district: String = "",
    val state: String = "",
    val isDefault: Boolean = false,
    val hidden: Boolean = false,
) {
    /** The address as one block of text. */
    val text: String get() = com.saayu.collection.domain.OrderRules.address(address, city, pincode, taluka, district, state)
}

@Entity(
    tableName = "orders",
    foreignKeys = [
        ForeignKey(Customer::class, ["id"], ["customerId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("customerId"), Index("sareeId")],
)
data class SareeOrder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val sareeId: Long,
    val colorName: String = "",
    val sellingPrice: Int,
    val wholesalePrice: Int,
    val status: OrderStatus = OrderStatus.PLACED,
    /** The delivery address, and a copy of its text from when the order was placed, so later edits never change an order. */
    val addressId: Long = 0,
    val shipLabel: String = "",
    val shipName: String = "",
    val shipMobile: String = "",
    val shipAddress: String = "",
    /** The same address in parts, for cards that show each part with its label. */
    val shipStreet: String = "",
    val shipTaluka: String = "",
    val shipDistrict: String = "",
    val shipState: String = "",
    val shipPincode: String = "",
    val courier: String = "",
    val trackingNumber: String = "",
    val orderedAt: Long = System.currentTimeMillis(),
    val sentToWholesalerAt: Long? = null,
    val shippedAt: Long? = null,
    val deliveredAt: Long? = null,
    val expectedAt: Long? = null,
    /** Not empty while the order has an open problem, such as a damaged saree. */
    val issueNote: String = "",
    /** Set while a cancelled order is put away from the order list. Nothing else about the order changes. */
    val archivedAt: Long? = null,
    /** Why and when a cancelled order was cancelled. Empty on orders cancelled before these were kept. */
    val cancelReason: String = "",
    val cancelledAt: Long? = null,
    /** Set on the cancelled part taken out of another order. */
    val splitFromOrderId: Long = 0,
    /** Set when that part was put back on its order. */
    val undoneAt: Long? = null,
    /** Set once the money on a cancelled order is known to be what the rows say. */
    val moneyReviewedAt: Long? = null,
    /** The percentage typed for the discount, only as a label; 0 when it was typed in rupees or no longer fits. */
    @androidx.room.ColumnInfo(defaultValue = "0") val discountPercent: Int = 0,
    @androidx.room.ColumnInfo(defaultValue = "FULL") val paymentMode: PaymentMode = PaymentMode.FULL,
    /** For a part payment order, what had to be received before it could go to the supplier. */
    @androidx.room.ColumnInfo(defaultValue = "0") val advanceRequired: Int = 0,
)

/** How the customer agreed to pay: all of it before the order goes ahead, or an advance now and the rest later. */
enum class PaymentMode { FULL, PART }

/** What happened to money an order was paid beyond its total and kept, with the customer's agreement. */
enum class HoldKind { KEPT, REAPPLIED, USED, REFUNDED }

/**
 * Rows are only added. An order's held advance is their sum: [amount] is positive for KEPT and negative otherwise.
 * No money moves when one is written; cash lives in the payment rows.
 */
@Entity(
    tableName = "advance_hold",
    foreignKeys = [ForeignKey(SareeOrder::class, ["id"], ["orderId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("orderId")],
)
data class AdvanceHold(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val amount: Int,
    val kind: HoldKind,
    val at: Long = System.currentTimeMillis(),
    /** The order totals around a price rise the held money went back to. */
    val oldTotal: Int = 0,
    val newTotal: Int = 0,
)

/** A saree waiting in the cart. There is one cart; the customer is chosen at checkout. */
@Entity(
    tableName = "cart_item",
    foreignKeys = [ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sareeId")],
)
data class CartItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sareeId: Long,
    val colorName: String = "",
    val quantity: Int = 1,
    val unitPrice: Int,
    /** The chosen color's own photo; empty when it had none. It outlives renames of the color. */
    @androidx.room.ColumnInfo(defaultValue = "") val photoPath: String = "",
)

/**
 * One saree line of an order. [SareeOrder.sellingPrice] and [SareeOrder.wholesalePrice] are the totals
 * of these lines (unit price times quantity); [SareeOrder.sareeId] is the first line's saree.
 * All lines of an order belong to one wholesaler.
 */
@Entity(
    tableName = "order_item",
    foreignKeys = [
        ForeignKey(SareeOrder::class, ["id"], ["orderId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("orderId"), Index("sareeId")],
)
data class OrderItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val sareeId: Long,
    val colorName: String = "",
    val quantity: Int = 1,
    val unitPrice: Int,
    val unitWholesalePrice: Int,
    /** This line's share of the order's discount, in rupees, for all its units. */
    @androidx.room.ColumnInfo(defaultValue = "0") val discount: Int = 0,
    /** The ordered color's photo; empty when not known, never guessed from a name afterwards. */
    @androidx.room.ColumnInfo(defaultValue = "") val photoPath: String = "",
)

@Entity(
    tableName = "payment",
    foreignKeys = [ForeignKey(SareeOrder::class, ["id"], ["orderId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("orderId")],
)
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val direction: PaymentDirection,
    val amount: Int,
    val method: PayMethod = PayMethod.UPI,
    val paidAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val kind: PaymentKind = PaymentKind.CASH,
    /** The other order of a transfer. */
    val linkedOrderId: Long = 0,
)

@Entity(
    tableName = "message_template",
    foreignKeys = [ForeignKey(Wholesaler::class, ["id"], ["wholesalerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("wholesalerId")],
)
data class MessageTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wholesalerId: Long,
    val body: String,
)
