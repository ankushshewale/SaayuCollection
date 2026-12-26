package com.saayu.collection.domain

import com.saayu.collection.data.SareeColor

/** Which of a saree's photos go out for the ticked colors. The phone and the laptop both use this. */
object SharePhotos {
    /**
     * [photos] are the saree's photo paths in order. Returns each chosen path with the color rows to name on it.
     * A photo with two colors shows both. When a typed color (one without a photo) is ticked, or every color is
     * ticked, photos that have no color go in too.
     */
    fun choose(photos: List<String>, colors: List<SareeColor>, picked: Set<String>): List<Pair<String, List<SareeColor>>> {
        val colorCount = colors.map { it.colorName }.distinct().size
        val byPhoto = colors.filter { it.photoPath.isNotBlank() }.groupBy { it.photoPath }
        val typedPicked = colors.any { it.photoPath.isBlank() && it.colorName in picked }
        val allPicked = picked.size == colorCount
        return photos.mapNotNull { path ->
            val own = byPhoto[path].orEmpty()
            val chosen = own.filter { it.colorName in picked }
            when {
                chosen.isNotEmpty() -> path to chosen
                own.isNotEmpty() && typedPicked -> path to own
                own.isEmpty() && (typedPicked || allPicked || colorCount == 0) -> path to own
                else -> null
            }
        }
    }
}
