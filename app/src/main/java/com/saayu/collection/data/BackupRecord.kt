package com.saayu.collection.data

import org.json.JSONArray
import org.json.JSONObject

/** One backup the app has written, with what was inside it and what reading it back proved. */
data class BackupRecord(
    val time: Long,
    val fileName: String,
    /** The document it was saved as, so it can be found again. */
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
    /** When the whole file was last read and proved; 0 means not checked. */
    val verifiedAt: Long = 0,
    /** SHA-256 of the whole file as it was verified. */
    val sha256: String = "",
    val modified: Long = 0,
    /** Every photo, video and label inside, by name, size and SHA-256. */
    val media: Map<String, Digest> = emptyMap(),
    /** Made by a restore before it replaced anything; never counted as the last backup. */
    val safety: Boolean = false,
    /** Why it failed its check. Such a file is never counted. */
    val failed: String = "",
    /** "missing" or "changed" when the last look found it so; blank when it is as verified. */
    val seen: String = "",
    val protected: Boolean = false,
) {
    val verified: Boolean get() = verifiedAt > 0 && failed.isEmpty()
    /** Verified, still found as it was, and not a safety copy. */
    val counts: Boolean get() = verified && seen.isEmpty() && !safety

    /** For example "12 sarees · 38 photos · 2 wholesalers". */
    fun summary(): String = listOf(
        count(sarees, "saree"), count(photos, "photo"), count(wholesalers, "supplier"),
        count(customers, "customer"), count(orders, "order"), count(payments, "payment"),
    ).let { if (videos > 0) it + count(videos, "video") else it }
        .let { if (parcelPhotos > 0) it + count(parcelPhotos, "parcel photo") else it }.joinToString(" \u00B7 ")

    fun status(): String = when {
        failed.isNotEmpty() -> "Failed check"
        seen == "missing" -> "Not found"
        seen == "changed" -> "Changed since checked"
        verifiedAt == 0L -> "Not checked"
        else -> "Verified"
    }

    /** "Videos included (75)" or "No videos". */
    fun videoLine(): String = if (videos > 0) "Videos included ($videos)" else "No videos"

    private fun count(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

    fun toJson(): JSONObject = JSONObject()
        .put("time", time).put("fileName", fileName).put("uri", uri).put("sizeBytes", sizeBytes)
        .put("sarees", sarees).put("photos", photos).put("wholesalers", wholesalers)
        .put("customers", customers).put("orders", orders).put("payments", payments).put("videos", videos).put("parcelPhotos", parcelPhotos)
        .put("verifiedAt", verifiedAt).put("sha256", sha256).put("modified", modified)
        .put("safety", safety).put("failed", failed).put("seen", seen).put("protected", protected)
        .put("media", JSONObject().also { all -> media.forEach { (path, d) -> all.put(path, JSONArray().put(d.size).put(d.sha256)) } })

    companion object {
        const val KEEP = 5

        fun fromJson(o: JSONObject) = BackupRecord(
            o.optLong("time"), o.optString("fileName"), o.optString("uri"), o.optLong("sizeBytes"),
            o.optInt("sarees"), o.optInt("photos"), o.optInt("wholesalers"),
            o.optInt("customers"), o.optInt("orders"), o.optInt("payments"), o.optInt("videos"), o.optInt("parcelPhotos"),
            o.optLong("verifiedAt"), o.optString("sha256"), o.optLong("modified"),
            o.optJSONObject("media")?.let { m -> m.keys().asSequence().associateWith { m.getJSONArray(it).let { a -> Digest(a.getLong(0), a.getString(1)) } } }.orEmpty(),
            o.optBoolean("safety"), o.optString("failed"), o.optString("seen"), o.optBoolean("protected"),
        )

        fun listFromJson(text: String): List<BackupRecord> = try {
            val a = JSONArray(text)
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        } catch (e: Exception) {
            emptyList()
        }

        fun listToJson(list: List<BackupRecord>): String = JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()

        /** Newest first, the last [KEEP], and always the newest one that counts, however old. */
        fun addTo(history: List<BackupRecord>, record: BackupRecord): List<BackupRecord> {
            val all = (listOf(record) + history.filter { it.uri != record.uri || it.time == record.time }).sortedByDescending { it.time }
            val kept = all.take(KEEP)
            val best = all.firstOrNull { it.counts }
            return if (best == null || best in kept) kept else kept + best
        }
    }
}
