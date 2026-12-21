package com.saayu.collection.data

import android.content.Context

/**
 * Photos uploaded from the laptop that no saree owns yet. If the person leaves the form without saving,
 * these files would stay on the phone for ever, so they are listed here and removed once they are old and
 * still unused. Only files the laptop view created are ever touched.
 */
class WebUploads(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("web_uploads", Context.MODE_PRIVATE)

    @Synchronized fun add(path: String, now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(path, now).apply()
    }

    @Synchronized fun remove(path: String) {
        prefs.edit().remove(path).apply()
    }

    @Synchronized fun isPending(path: String) = prefs.contains(path)

    /** Pending paths older than [maxAgeMillis]. */
    @Synchronized fun expired(now: Long = System.currentTimeMillis(), maxAgeMillis: Long = 24L * 60 * 60 * 1000): List<String> =
        prefs.all.mapNotNull { (k, v) -> if (v is Long && now - v >= maxAgeMillis) k else null }
}
