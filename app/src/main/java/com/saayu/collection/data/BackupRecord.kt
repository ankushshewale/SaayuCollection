package com.saayu.collection.data

import org.json.JSONArray
import org.json.JSONObject

/** One backup the app has written, with what was inside it. */
data class BackupRecord(
    val time: Long,
    val fileName: String,
    /** Where the file was saved, so it can be restored from the history while the file still exists. */
    val uri: String,
    val sizeBytes: Long,
    val sarees: Int,
    val photos: Int,
    val wholesalers: Int,
    val customers: Int,
    val orders: Int,
    val payments: Int,
    /** Videos saved in the file; 0 when the backup was made without videos. */
    val videos: Int = 0,
    val parcelPhotos: Int = 0,
) {
    /** For example "12 sarees · 38 photos · 2 wholesalers". */
    fun summary(): String = listOf(
        count(sarees, "saree"), count(photos, "photo"), count(wholesalers, "wholesaler"),
        count(customers, "customer"), count(orders, "order"), count(payments, "payment"),
    ).let { if (videos > 0) it + count(videos, "video") else it }
        .let { if (parcelPhotos > 0) it + count(parcelPhotos, "parcel photo") else it }.joinToString(" \u00B7 ")

    private fun count(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

    fun toJson(): JSONObject = JSONObject()
        .put("time", time).put("fileName", fileName).put("uri", uri).put("sizeBytes", sizeBytes)
        .put("sarees", sarees).put("photos", photos).put("wholesalers", wholesalers)
        .put("customers", customers).put("orders", orders).put("payments", payments).put("videos", videos).put("parcelPhotos", parcelPhotos)

    companion object {
        const val KEEP = 5

        fun fromJson(o: JSONObject) = BackupRecord(
            o.optLong("time"), o.optString("fileName"), o.optString("uri"), o.optLong("sizeBytes"),
            o.optInt("sarees"), o.optInt("photos"), o.optInt("wholesalers"),
            o.optInt("customers"), o.optInt("orders"), o.optInt("payments"), o.optInt("videos"), o.optInt("parcelPhotos"),
        )

        fun listFromJson(text: String): List<BackupRecord> = try {
            val a = JSONArray(text)
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        } catch (e: Exception) {
            emptyList()
        }

        fun listToJson(list: List<BackupRecord>): String = JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()

        /** Newest first, only the last [KEEP]. */
        fun addTo(history: List<BackupRecord>, record: BackupRecord): List<BackupRecord> =
            (listOf(record) + history).sortedByDescending { it.time }.take(KEEP)
    }
}
