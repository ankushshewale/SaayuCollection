package com.saayu.collection.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class SareeCount(val wholesalerId: Long, val count: Int)

@Dao
interface WholesalerDao {
    @Query("SELECT * FROM wholesaler WHERE isArchived = 0 ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<Wholesaler>>

    @Query("SELECT * FROM wholesaler WHERE isArchived = 0 ORDER BY name COLLATE NOCASE")
    suspend fun getActive(): List<Wholesaler>

    /** Removed ones too: they are kept while they hold your money. */
    @Query("SELECT * FROM wholesaler ORDER BY isArchived, name COLLATE NOCASE")
    suspend fun getAll(): List<Wholesaler>

    @Query("SELECT * FROM wholesaler ORDER BY isArchived, name COLLATE NOCASE")
    fun observeAll(): Flow<List<Wholesaler>>

    /** Archived ones count: with every wholesaler archived, the orders and accounts must still be reachable. */
    @Query("SELECT COUNT(*) FROM wholesaler")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM wholesaler WHERE id = :id")
    suspend fun get(id: Long): Wholesaler?

    @Query("SELECT * FROM wholesaler WHERE id = :id")
    fun observe(id: Long): Flow<Wholesaler?>

    @Insert
    suspend fun insert(wholesaler: Wholesaler): Long

    @Update
    suspend fun update(wholesaler: Wholesaler)

    @Query("DELETE FROM message_template WHERE wholesalerId = :id")
    suspend fun deleteOldTemplates(id: Long)

    @Query("SELECT COUNT(*) FROM message_template WHERE wholesalerId = :id")
    suspend fun countOldTemplates(id: Long): Int

    /**
     * Saree rows are linked with cascade, so the statement itself repeats what must hold: no saree, no inbox draft,
     * and another supplier left. Returns 0 when it did not delete.
     */
    @Query("DELETE FROM wholesaler WHERE id = :id AND NOT EXISTS (SELECT 1 FROM saree WHERE wholesalerId = :id) AND NOT EXISTS (SELECT 1 FROM inbox_draft WHERE wholesalerId = :id) AND (SELECT COUNT(*) FROM wholesaler) > 1")
    suspend fun deleteUnused(id: Long): Int
}

@Dao
interface SareeDao {
    /**
     * The sarees on offer (wholesalerId = 0 means all): those of an archived wholesaler are left out. Use this for
     * anything that lists, shares or sells a saree. [observe] and [getAll] keep every saree, for orders and accounts.
     */
    @Query("SELECT saree.* FROM saree JOIN wholesaler ON wholesaler.id = saree.wholesalerId WHERE wholesaler.isArchived = 0 AND (:wholesalerId = 0 OR saree.wholesalerId = :wholesalerId) ORDER BY saree.createdAt DESC")
    fun observeListed(wholesalerId: Long): Flow<List<Saree>>

    @Query("SELECT saree.* FROM saree JOIN wholesaler ON wholesaler.id = saree.wholesalerId WHERE wholesaler.isArchived = 0 AND (:wholesalerId = 0 OR saree.wholesalerId = :wholesalerId) ORDER BY saree.createdAt DESC")
    suspend fun getListed(wholesalerId: Long): List<Saree>

    /** The photo of a color as it is named now. */
    @Query("SELECT photoPath FROM saree_color WHERE sareeId = :sareeId AND colorName = :color AND photoPath != '' ORDER BY id LIMIT 1")
    suspend fun colorPhoto(sareeId: Long, color: String): String?

    /** Whether an order or cart line shows this file, so it must stay even when the saree drops it. */
    @Query("SELECT EXISTS(SELECT 1 FROM order_item WHERE photoPath = :path) OR EXISTS(SELECT 1 FROM cart_item WHERE photoPath = :path)")
    suspend fun linesShow(path: String): Boolean

    /** A replaced photo: the lines follow the new file. */
    @Query("UPDATE order_item SET photoPath = :toPath WHERE sareeId = :sareeId AND photoPath = :fromPath")
    suspend fun moveOrderPhoto(sareeId: Long, fromPath: String, toPath: String)

    @Query("UPDATE cart_item SET photoPath = :toPath WHERE sareeId = :sareeId AND photoPath = :fromPath")
    suspend fun moveCartPhoto(sareeId: Long, fromPath: String, toPath: String)

    /** False also for a saree that is gone. */
    @Query("SELECT EXISTS(SELECT 1 FROM saree JOIN wholesaler ON wholesaler.id = saree.wholesalerId WHERE saree.id = :id AND wholesaler.isArchived = 0)")
    suspend fun isListed(id: Long): Boolean

    /** wholesalerId = 0 means all wholesalers. */
    @Query("SELECT * FROM saree WHERE (:wholesalerId = 0 OR wholesalerId = :wholesalerId) ORDER BY createdAt DESC")
    fun observe(wholesalerId: Long): Flow<List<Saree>>

    @Query("SELECT * FROM saree WHERE id = :id")
    fun observeOne(id: Long): Flow<Saree?>

    @Query("SELECT * FROM saree WHERE id = :id")
    suspend fun get(id: Long): Saree?

    @Query("SELECT * FROM saree WHERE (:wholesalerId = 0 OR wholesalerId = :wholesalerId) ORDER BY createdAt DESC")
    suspend fun getAll(wholesalerId: Long): List<Saree>

    @Query("SELECT wholesalerId, COUNT(*) AS count FROM saree GROUP BY wholesalerId")
    fun observeCounts(): Flow<List<SareeCount>>

    @Query("SELECT COUNT(*) FROM saree WHERE wholesalerId = :wholesalerId AND code != '' AND code = :code COLLATE NOCASE AND id != :excludeId")
    suspend fun countSameCode(wholesalerId: Long, code: String, excludeId: Long): Int

    @Query("SELECT COUNT(*) FROM saree WHERE TRIM(name) = TRIM(:name) COLLATE NOCASE")
    suspend fun countSameName(name: String): Int

    @Insert
    suspend fun insert(saree: Saree): Long

    @Update
    suspend fun update(saree: Saree)

    @Delete
    suspend fun delete(saree: Saree)
}

@Dao
interface StatusPostDao {
    @Query("SELECT * FROM status_post WHERE sareeId = :sareeId ORDER BY postedAt DESC, id DESC")
    fun observe(sareeId: Long): Flow<List<StatusPost>>

    @Query("SELECT * FROM status_post WHERE sareeId = :sareeId ORDER BY postedAt DESC, id DESC")
    suspend fun get(sareeId: Long): List<StatusPost>

    @Insert
    suspend fun insert(post: StatusPost): Long

    @Query("DELETE FROM status_post WHERE id = :id AND sareeId = :sareeId")
    suspend fun delete(id: Long, sareeId: Long): Int
}

@Dao
interface SareeVideoDao {
    @Query("SELECT * FROM saree_video ORDER BY sareeId, sortOrder, id")
    fun observeAll(): Flow<List<SareeVideo>>

    @Query("SELECT * FROM saree_video WHERE sareeId = :sareeId ORDER BY sortOrder, id")
    fun observe(sareeId: Long): Flow<List<SareeVideo>>

    @Query("SELECT * FROM saree_video WHERE sareeId = :sareeId ORDER BY sortOrder, id")
    suspend fun get(sareeId: Long): List<SareeVideo>

    @Query("SELECT * FROM saree_video")
    suspend fun getAll(): List<SareeVideo>

    @Insert
    suspend fun insert(video: SareeVideo): Long

    @Query("UPDATE saree_video SET sortOrder = :order WHERE id = :id")
    suspend fun setOrder(id: Long, order: Int)

    @Query("DELETE FROM saree_video WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM saree_video WHERE filePath = :path")
    suspend fun countPath(path: String): Int

    @Query("DELETE FROM saree_video WHERE sareeId = :sareeId")
    suspend fun deleteForSaree(sareeId: Long)
}

@Dao
interface SareePhotoDao {
    @Query("SELECT * FROM saree_photo WHERE sareeId = :sareeId ORDER BY sortOrder, id")
    fun observe(sareeId: Long): Flow<List<SareePhoto>>

    @Query("SELECT * FROM saree_photo WHERE sareeId = :sareeId ORDER BY sortOrder, id")
    suspend fun get(sareeId: Long): List<SareePhoto>

    /** Every photo, cover first per saree; the list screen picks the first of each saree. */
    @Query("SELECT * FROM saree_photo ORDER BY sareeId, sortOrder, id")
    fun observeAll(): Flow<List<SareePhoto>>

    @Insert
    suspend fun insert(photo: SareePhoto): Long

    @Query("SELECT * FROM saree_photo")
    suspend fun getAll(): List<SareePhoto>

    @Query("SELECT COUNT(*) FROM saree_photo WHERE filePath = :path")
    suspend fun countPath(path: String): Int

    @Query("DELETE FROM saree_photo WHERE sareeId = :sareeId")
    suspend fun deleteForSaree(sareeId: Long)

    @Query("DELETE FROM saree_photo WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE saree_photo SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setOrder(id: Long, sortOrder: Int)
}

@Dao
interface SareeColorDao {
    @Query("SELECT * FROM saree_color WHERE sareeId = :sareeId ORDER BY id")
    fun observe(sareeId: Long): Flow<List<SareeColor>>

    @Query("SELECT * FROM saree_color WHERE sareeId = :sareeId ORDER BY id")
    suspend fun get(sareeId: Long): List<SareeColor>

    @Query("SELECT * FROM saree_color ORDER BY id")
    fun observeAll(): Flow<List<SareeColor>>

    @Query("SELECT * FROM saree_color ORDER BY id")
    suspend fun getAll(): List<SareeColor>

    @Insert
    suspend fun insert(color: SareeColor): Long

    @Query("DELETE FROM saree_color WHERE sareeId = :sareeId")
    suspend fun deleteForSaree(sareeId: Long)
}

@Dao
interface MessageTemplateDao {
    @Query("SELECT * FROM message_template WHERE wholesalerId = :wholesalerId LIMIT 1")
    fun observe(wholesalerId: Long): Flow<MessageTemplate?>

    @Query("SELECT * FROM message_template WHERE wholesalerId = :wholesalerId LIMIT 1")
    suspend fun get(wholesalerId: Long): MessageTemplate?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: MessageTemplate): Long
}

@Dao
interface AppTextDao {
    @Query("SELECT * FROM app_text WHERE `key` = :key")
    fun observe(key: String): Flow<AppText?>

    @Query("SELECT * FROM app_text WHERE `key` = :key")
    suspend fun get(key: String): AppText?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(text: AppText)
}

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customer ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Customer>>

    @Query("SELECT * FROM customer ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<Customer>

    @Query("SELECT * FROM customer WHERE id = :id")
    suspend fun get(id: Long): Customer?

    @Query("SELECT * FROM customer WHERE id = :id")
    fun observe(id: Long): Flow<Customer?>

    @Query("SELECT * FROM customer WHERE mobile = :mobile AND mobile != '' AND id != :excludeId LIMIT 1")
    suspend fun findByMobile(mobile: String, excludeId: Long): Customer?

    @Insert
    suspend fun insert(customer: Customer): Long

    @Update
    suspend fun update(customer: Customer)

    @Query("DELETE FROM customer WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface AddressDao {
    @Query("SELECT * FROM customer_address ORDER BY isDefault DESC, id")
    fun observeAll(): Flow<List<CustomerAddress>>

    @Query("SELECT * FROM customer_address WHERE customerId = :customerId AND hidden = 0 ORDER BY isDefault DESC, id")
    fun observeFor(customerId: Long): Flow<List<CustomerAddress>>

    @Query("SELECT * FROM customer_address WHERE customerId = :customerId AND hidden = 0 ORDER BY isDefault DESC, id")
    suspend fun listFor(customerId: Long): List<CustomerAddress>

    @Query("SELECT * FROM customer_address")
    suspend fun getAll(): List<CustomerAddress>

    @Query("SELECT * FROM customer_address WHERE id = :id")
    suspend fun get(id: Long): CustomerAddress?

    @Insert
    suspend fun insert(address: CustomerAddress): Long

    @Update
    suspend fun update(address: CustomerAddress)

    @Query("UPDATE customer_address SET isDefault = 0 WHERE customerId = :customerId")
    suspend fun clearDefault(customerId: Long)
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders ORDER BY orderedAt DESC, id DESC")
    fun observeAll(): Flow<List<SareeOrder>>

    @Query("SELECT * FROM orders WHERE id = :id")
    fun observe(id: Long): Flow<SareeOrder?>

    @Query("SELECT * FROM orders")
    suspend fun getAll(): List<SareeOrder>

    @Query("SELECT * FROM orders WHERE id = :id")
    suspend fun get(id: Long): SareeOrder?

    @Insert
    suspend fun insert(order: SareeOrder): Long

    @Update
    suspend fun update(order: SareeOrder)

    @Query("DELETE FROM orders WHERE customerId = :customerId AND status = 'CANCELLED'")
    suspend fun deleteCancelledFor(customerId: Long)
}

@Dao
interface CartDao {
    @Query("SELECT * FROM cart_item ORDER BY id")
    fun observeAll(): Flow<List<CartItem>>

    @Query("SELECT * FROM cart_item ORDER BY id")
    suspend fun getAll(): List<CartItem>

    @Insert
    suspend fun insert(item: CartItem): Long

    @Query("UPDATE cart_item SET quantity = :quantity WHERE id = :id")
    suspend fun setQuantity(id: Long, quantity: Int)

    @Query("UPDATE cart_item SET unitPrice = :price WHERE id = :id")
    suspend fun setPrice(id: Long, price: Int)

    @Query("DELETE FROM cart_item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM cart_item")
    suspend fun clear()
}

@Dao
interface OrderItemDao {
    @Query("SELECT * FROM order_item WHERE orderId = :orderId ORDER BY id")
    fun observeForOrder(orderId: Long): Flow<List<OrderItem>>

    @Query("SELECT * FROM order_item WHERE orderId = :orderId ORDER BY id")
    suspend fun getForOrder(orderId: Long): List<OrderItem>

    @Query("SELECT * FROM order_item ORDER BY orderId, id")
    fun observeAll(): Flow<List<OrderItem>>

    /** Whether any order shows this saree, so changing its photo changes what that order shows. */
    @Query("SELECT EXISTS(SELECT 1 FROM order_item WHERE sareeId = :sareeId) OR EXISTS(SELECT 1 FROM orders WHERE sareeId = :sareeId)")
    suspend fun usesSaree(sareeId: Long): Boolean

    @Query("SELECT * FROM order_item ORDER BY orderId, id")
    suspend fun getAll(): List<OrderItem>

    @Insert
    suspend fun insert(item: OrderItem): Long

    @Update
    suspend fun update(item: OrderItem)

    @Delete
    suspend fun delete(item: OrderItem)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payment ORDER BY paidAt")
    fun observeAll(): Flow<List<Payment>>

    @Query("SELECT * FROM payment")
    suspend fun getAll(): List<Payment>

    @Query("SELECT * FROM payment WHERE orderId = :orderId ORDER BY paidAt, id")
    fun observeForOrder(orderId: Long): Flow<List<Payment>>

    @Query("SELECT * FROM payment WHERE orderId = :orderId ORDER BY paidAt, id")
    suspend fun forOrder(orderId: Long): List<Payment>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payment WHERE orderId = :orderId AND direction = 'IN'")
    suspend fun totalReceived(orderId: Long): Int

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payment WHERE orderId = :orderId AND direction = 'OUT'")
    suspend fun totalPaidOut(orderId: Long): Int

    @Insert
    suspend fun insert(payment: Payment): Long
}

@Dao
interface HoldDao {
    @Query("SELECT * FROM advance_hold ORDER BY at, id")
    fun observeAll(): Flow<List<AdvanceHold>>

    @Query("SELECT * FROM advance_hold")
    suspend fun getAll(): List<AdvanceHold>

    @Query("SELECT * FROM advance_hold WHERE orderId = :orderId ORDER BY at, id")
    suspend fun forOrder(orderId: Long): List<AdvanceHold>

    @Insert
    suspend fun insert(hold: AdvanceHold): Long
}
