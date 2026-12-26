package com.saayu.collection.data

import com.saayu.collection.domain.HomeNumbers
import com.saayu.collection.domain.HomePeriod
import com.saayu.collection.domain.HomeStats

/** The Home figures, worked out by [HomeStats] (the same code the phone's Home screen uses). */
class HomeService(private val db: AppDatabase) {
    suspend fun numbers(wholesalerId: Long, period: HomePeriod, now: Long = System.currentTimeMillis()): HomeNumbers {
        val wholesalerOf = db.sareeDao().getAll(0).associate { it.id to it.wholesalerId }
        return HomeStats.compute(db.orderDao().getAll(), db.orderItemDao().getAll(), db.paymentDao().getAll(), wholesalerOf, wholesalerId, period, now, holds = db.holdDao().getAll())
    }

    suspend fun cartCount(): Int = db.cartDao().getAll().sumOf { it.quantity }
}
