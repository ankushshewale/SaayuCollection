package com.saayu.collection.data

import org.json.JSONObject

/**
 * Which suppliers are too old to be deleted. A saree stores only its current supplier, so for suppliers from before
 * the lock the app cannot tell whether a saree with orders was once moved away. Those are archive-only while any
 * order exists. The marker in app_text holds the cutoff (supplier numbers up to it are old) and a witness list: each
 * saree that has orders, with its supplier. A saree with orders that is missing from the list, or under another
 * supplier, shows an older app was used on the data, and every supplier present then counts as old.
 * The cutoff is only ever raised. Call inside a transaction.
 */
object SupplierLock {
    const val KEY = "supplier_lock"

    private class Marker(val cutoff: Long, val witness: Map<Long, Long>)

    private fun parse(text: String?): Marker? = runCatching {
        val o = JSONObject(text!!)
        val w = o.getJSONObject("witness")
        val witness = w.keys().asSequence().associate { it.toLong() to w.getLong(it) }
        // The count shows a list that was only partly written.
        require(witness.size == o.getInt("count"))
        Marker(o.getLong("cutoff"), witness)
    }.getOrNull()

    private fun number(db: AppDatabase, sql: String): Long = db.openHelper.writableDatabase.query(sql).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    /** Saree number to supplier number, for every saree with any order history. */
    private fun ordered(db: AppDatabase): Map<Long, Long> = db.openHelper.writableDatabase.query(
        "SELECT id, wholesalerId FROM saree WHERE id IN (SELECT sareeId FROM orders) OR id IN (SELECT sareeId FROM order_item)",
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getLong(1)) } }

    private suspend fun write(db: AppDatabase, cutoff: Long, witness: Map<Long, Long>) {
        val w = JSONObject()
        witness.forEach { (saree, supplier) -> w.put(saree.toString(), supplier) }
        db.appTextDao().put(AppText(KEY, JSONObject().put("cutoff", cutoff).put("count", witness.size).put("witness", w).toString()))
    }

    /** Works out the cutoff, raising it if needed, and returns it. */
    suspend fun check(db: AppDatabase): Long {
        val stored = db.appTextDao().get(KEY)?.value
        val marker = parse(stored)
        val now = ordered(db)
        // The highest number ever handed out, so a deleted supplier's number still counts.
        val highest = maxOf(
            number(db, "SELECT IFNULL(MAX(id), 0) FROM wholesaler"),
            number(db, "SELECT IFNULL(MAX(seq), 0) FROM sqlite_sequence WHERE name = 'wholesaler'"),
        )
        val cutoff = when {
            marker == null -> highest
            now.any { (saree, supplier) -> marker.witness[saree] != supplier } -> maxOf(marker.cutoff, number(db, "SELECT IFNULL(MAX(id), 0) FROM wholesaler"))
            else -> marker.cutoff
        }
        if (marker == null || cutoff != marker.cutoff || now != marker.witness) write(db, cutoff, now)
        return cutoff
    }

    /** Notes the sarees that now have orders. Run [check] first, in the same transaction, before the order is written. */
    suspend fun record(db: AppDatabase) {
        val cutoff = parse(db.appTextDao().get(KEY)?.value)?.cutoff ?: return run { check(db) }
        write(db, cutoff, ordered(db))
    }
}
