package com.saayu.collection.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** PENDING waits in the Shipping Inbox; ATTACHED is on one or more shipped orders. */
enum class ParcelState { PENDING, ATTACHED }

/**
 * One physical parcel known from a photo of its courier label. [docket] is text so leading zeros stay.
 * [barcodeValue] and [textValue] are what was read, [labelText] is all the printed text (used to find the
 * order, deleted once the parcel is attached). [typed] means a person entered or chose the docket.
 */
@Entity(tableName = "parcel")
data class Parcel(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val state: ParcelState = ParcelState.PENDING,
    val courier: String = "",
    val docket: String = "",
    val barcodeValue: String = "",
    val textValue: String = "",
    val labelText: String = "",
    val typed: Boolean = false,
    /** True once the photo has been read (also when nothing could be read). */
    val isRead: Boolean = false,
    /** The person said this is not the same parcel as another one with the same docket. */
    val keptSeparate: Boolean = false,
    val rev: Int = 1,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** An original photo of a parcel, stored as it arrived. The parcel owns [filePath]. */
@Entity(
    tableName = "parcel_photo",
    foreignKeys = [ForeignKey(Parcel::class, ["id"], ["parcelId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("parcelId"), Index("hash")],
)
data class ParcelPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parcelId: Long,
    val filePath: String,
    /** SHA-256 of the original bytes, to notice the same photo twice. */
    val hash: String = "",
    val sortOrder: Int = 0,
)

/** The orders that travel in a parcel. An order is in at most one parcel. */
@Entity(
    tableName = "parcel_order",
    foreignKeys = [
        ForeignKey(Parcel::class, ["id"], ["parcelId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SareeOrder::class, ["id"], ["orderId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("parcelId")],
)
data class ParcelOrder(@PrimaryKey val orderId: Long, val parcelId: Long)

/** The record of what happened to an order's shipment: who, when, what it was, what it became and why. */
@Entity(
    tableName = "shipment_event",
    foreignKeys = [ForeignKey(SareeOrder::class, ["id"], ["orderId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("orderId")],
)
data class ShipmentEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val at: Long,
    /** "Phone" or "Laptop". */
    val actor: String,
    val action: String,
    val oldValue: String = "",
    val newValue: String = "",
    val reason: String = "",
)

@Dao
interface ShippingDao {
    @Query("SELECT * FROM parcel ORDER BY id")
    suspend fun parcels(): List<Parcel>

    @Query("SELECT * FROM parcel ORDER BY id")
    fun observeParcels(): Flow<List<Parcel>>

    @Query("SELECT COUNT(*) FROM parcel WHERE state = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM parcel WHERE id = :id")
    suspend fun parcel(id: Long): Parcel?

    @Insert
    suspend fun insert(parcel: Parcel): Long

    @Update
    suspend fun update(parcel: Parcel)

    @Query("DELETE FROM parcel WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM parcel_photo ORDER BY parcelId, sortOrder, id")
    suspend fun photos(): List<ParcelPhoto>

    @Query("SELECT * FROM parcel_photo ORDER BY parcelId, sortOrder, id")
    fun observePhotos(): Flow<List<ParcelPhoto>>

    @Query("SELECT * FROM parcel_photo WHERE parcelId = :parcelId ORDER BY sortOrder, id")
    suspend fun photosOf(parcelId: Long): List<ParcelPhoto>

    @Query("DELETE FROM parcel_photo WHERE id = :id")
    suspend fun deletePhoto(id: Long)

    @Query("SELECT * FROM parcel_photo WHERE id = :id")
    suspend fun photo(id: Long): ParcelPhoto?

    @Insert
    suspend fun insert(photo: ParcelPhoto): Long

    @Update
    suspend fun update(photo: ParcelPhoto)

    @Query("SELECT * FROM parcel_order")
    suspend fun links(): List<ParcelOrder>

    @Query("SELECT * FROM parcel_order WHERE orderId = :orderId")
    suspend fun linkOf(orderId: Long): ParcelOrder?

    @Query("SELECT orderId FROM parcel_order WHERE parcelId = :parcelId ORDER BY orderId")
    suspend fun ordersOf(parcelId: Long): List<Long>

    @Insert
    suspend fun insert(link: ParcelOrder)

    @Query("DELETE FROM parcel_order WHERE parcelId = :parcelId")
    suspend fun unlink(parcelId: Long)

    @Insert
    suspend fun insert(event: ShipmentEvent): Long

    @Query("SELECT * FROM shipment_event WHERE orderId = :orderId ORDER BY at, id")
    suspend fun events(orderId: Long): List<ShipmentEvent>
}
