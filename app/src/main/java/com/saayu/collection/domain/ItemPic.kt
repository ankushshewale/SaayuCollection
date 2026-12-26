package com.saayu.collection.domain

import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.SareeOrder

/**
 * The photo that stands for an ordered saree: the one kept on the line, else the saree's main photo.
 * [mainOnly] means the screen must say so, as the main photo may show another color.
 */
data class ItemPic(val path: String?, val mainOnly: Boolean) {
    companion object {
        const val MAIN_ONLY_NOTE = "Ordered color photo not available. Main photo shown."

        /** [stored] is the line's own photo, matched by file and never by color name. */
        fun of(color: String, stored: String, mainPhoto: String?) =
            if (stored.isNotBlank()) ItemPic(stored, false) else ItemPic(mainPhoto, mainPhoto != null && color.isNotBlank())

        /** The picture on an order's row in any list: its first line of the order's saree. [lines] may hold other orders. */
        fun forOrder(order: SareeOrder, lines: List<OrderItem>, mainPhoto: String?): ItemPic {
            val line = lines.filter { it.orderId == order.id && it.sareeId == order.sareeId }.minByOrNull { it.id }
            return of(line?.colorName ?: order.colorName, line?.photoPath.orEmpty(), mainPhoto)
        }
    }
}
