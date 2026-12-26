package com.saayu.collection.data

import com.saayu.collection.domain.CartRules
import kotlinx.coroutines.flow.Flow

/** [ARCHIVED]: the saree's wholesaler is archived, so it is not on offer. */
enum class AddResult { ADDED, OTHER_WHOLESALER, ARCHIVED }

/** The cart: sarees picked on the way to an order. One cart, all from one wholesaler. */
class CartStore(private val dao: CartDao, private val sarees: SareeDao) {
    fun observe(): Flow<List<CartItem>> = dao.observeAll()

    suspend fun items(): List<CartItem> = dao.getAll()

    suspend fun add(saree: Saree, color: String, quantity: Int): AddResult {
        if (!sarees.isListed(saree.id)) return AddResult.ARCHIVED
        val items = dao.getAll()
        val cartWholesaler = items.firstOrNull()?.let { sarees.get(it.sareeId)?.wholesalerId }
        if (!CartRules.sameWholesaler(cartWholesaler, saree.wholesalerId)) return AddResult.OTHER_WHOLESALER
        val photo = if (color.isBlank()) "" else sarees.colorPhoto(saree.id, color).orEmpty()
        val existing = items.firstOrNull { it.sareeId == saree.id && it.colorName == color && it.photoPath == photo }
        if (existing != null) dao.setQuantity(existing.id, CartRules.mergedQuantity(existing.quantity, quantity))
        else dao.insert(CartItem(sareeId = saree.id, colorName = color, quantity = CartRules.clampQuantity(quantity), unitPrice = saree.sellingPrice, photoPath = photo))
        return AddResult.ADDED
    }

    /** Empties the cart and starts a new one with this saree. */
    suspend fun startNew(saree: Saree, color: String, quantity: Int): AddResult {
        // The cart in hand is not thrown away for a saree that cannot go in the new one.
        if (!sarees.isListed(saree.id)) return AddResult.ARCHIVED
        dao.clear()
        return add(saree, color, quantity)
    }

    suspend fun setQuantity(id: Long, quantity: Int) = dao.setQuantity(id, CartRules.clampQuantity(quantity))

    suspend fun setPrice(id: Long, price: Int) = dao.setPrice(id, price)

    suspend fun remove(id: Long) = dao.delete(id)

    suspend fun clear() = dao.clear()
}
