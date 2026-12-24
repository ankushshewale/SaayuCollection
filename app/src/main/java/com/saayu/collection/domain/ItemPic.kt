package com.saayu.collection.domain

import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.SareeColor
import com.saayu.collection.data.SareeOrder

/**
 * The photo that stands for an ordered saree: the ordered color's own, else the saree's main photo.
 * [mainOnly] means the screen must say so, as the main photo may show another color.
 */
data class ItemPic(val path: String?, val mainOnly: Boolean) {
    companion object {
        const val MAIN_ONLY_NOTE = "Main photo: none for this color"

        fun of(color: String, colorPhoto: String?, mainPhoto: String?) =
            ItemPic(colorPhoto ?: mainPhoto, colorPhoto == null && mainPhoto != null && color.isNotBlank())

        /**
         * The picture on an order's row in any list: its first line of the order's saree, in the ordered colour.
         * [lines] and [colors] may hold other orders and sarees too.
         */
        fun forOrder(order: SareeOrder, lines: List<OrderItem>, colors: List<SareeColor>, mainPhoto: String?): ItemPic {
            val color = lines.filter { it.orderId == order.id && it.sareeId == order.sareeId }.minByOrNull { it.id }?.colorName ?: order.colorName
            val colorPhoto = colors.firstOrNull { it.sareeId == order.sareeId && it.colorName == color && it.photoPath.isNotBlank() }?.photoPath
            return of(color, colorPhoto, mainPhoto)
        }
    }
}
