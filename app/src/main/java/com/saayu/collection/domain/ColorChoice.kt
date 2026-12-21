package com.saayu.collection.domain

/** Which detected colors of a photo start out chosen: its main color, and a second one when it covers a quarter or more. */
object ColorChoice {
    const val SECOND_COLOR_SHARE = 0.25f
    fun startsChosen(index: Int, share: Float): Boolean = index == 0 || (index == 1 && share >= SECOND_COLOR_SHARE)
}
