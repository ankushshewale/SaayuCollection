package com.saayu.collection.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebIdleTest {
    @Test fun turnsOffAfterFourHoursWithoutUse() {
        val hour = 60 * 60 * 1000L
        assertFalse(WebIdle.expired(0, 3 * hour + 59 * 60_000))
        assertTrue(WebIdle.expired(0, 4 * hour))
        assertTrue(WebIdle.expired(0, 10 * hour))
    }
}
