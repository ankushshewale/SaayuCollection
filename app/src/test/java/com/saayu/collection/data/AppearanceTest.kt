package com.saayu.collection.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AppearanceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun startsAsTheSystemAndRemembersTheChoice() {
        assertEquals(Appearance.SYSTEM, SettingsStore(context).appearance.value)
        SettingsStore(context).setAppearance(Appearance.DARK)
        assertEquals(Appearance.DARK, SettingsStore(context).appearance.value)
    }

    @Test fun lightOnlyKeepsTheSavedChoiceButNeverAsksAndroidForDark() {
        SettingsStore(context).setAppearance(Appearance.DARK)
        val mode = context.getSystemService(android.app.UiModeManager::class.java)
        Appearance.entries.forEach {
            it.apply(context)
            assertEquals(android.app.UiModeManager.MODE_NIGHT_NO, org.robolectric.Shadows.shadowOf(mode).applicationNightMode)
        }
        assertEquals(Appearance.DARK, SettingsStore(context).appearance.value)
    }

    @Test fun anUnknownSavedValueFallsBackToTheSystem() = assertEquals(Appearance.SYSTEM, Appearance.of("SEPIA"))
}
