package com.saayu.collection.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ItemPicTest {
    @Test fun orderedColorPhotoWins() = assertEquals(ItemPic("c.jpg", false), ItemPic.of("Peach", "c.jpg", "m.jpg"))

    @Test fun mainPhotoIsLabelledWhenTheColorHasNone() = assertEquals(ItemPic("m.jpg", true), ItemPic.of("Peach", null, "m.jpg"))

    @Test fun noColorOrderedNeedsNoLabel() = assertEquals(ItemPic("m.jpg", false), ItemPic.of("", null, "m.jpg"))

    @Test fun noPhotoAtAll() = assertEquals(ItemPic(null, false), ItemPic.of("Peach", null, null))
}
