package com.saayu.collection.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.LogoBackground
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.LogoForm
import com.saayu.collection.domain.LogoPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LogoMemoryTest {
    private val settings = SettingsStore(ApplicationProvider.getApplicationContext<Context>())

    @Test fun theLookIsSharedButEachKindOfPictureKeepsItsOwnPlace() {
        val photo = LogoChoice(on = true, place = LogoPlace(0f, 0f, 0.3f), selected = setOf("a"), own = mapOf("a" to LogoPlace()))
        settings.rememberLogo("photo", photo)
        settings.rememberLogo("parcel", LogoChoice(on = true, form = LogoForm.PEACOCK, background = LogoBackground.CLEAR, place = LogoPlace(0.5f, 1f, 0.2f), below = false))
        val back = settings.logoStyle("photo")
        assertEquals(LogoPlace(0f, 0f, 0.3f), back.place)
        assertEquals(LogoForm.PEACOCK, back.form)
        assertEquals(LogoBackground.CLEAR, back.background)
        assertFalse(back.on)
        assertNull(back.selected)
        assertEquals(0, back.own.size)
        assertEquals(LogoPlace(0.5f, 1f, 0.2f), settings.logoStyle("parcel").place)
        assertEquals(false, settings.logoStyle("parcel").below)
        assertEquals(LogoPlace(), settings.logoStyle("invoice").place)
    }
}
