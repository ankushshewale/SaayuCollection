package com.saayu.collection.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.share.MessageKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OrderMessageSaveTest {
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsService
    private val kind = MessageKind.PAYMENT_REMINDER

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        settings = SettingsService(db, SettingsStore(context), PhotoStore(context), VideoStore(context))
    }

    @After fun tearDown() = db.close()

    @Test fun onlyChangedWordsAreKeptAndResetBringsTheDefaultBack() = runBlocking {
        assertNull(settings.saveMessage(kind, kind.default))
        assertNull(db.appTextDao().get(kind.key))
        assertNotNull(settings.saveMessage(kind, "Pay {balanse}"))
        assertNull(db.appTextDao().get(kind.key))
        assertNull(settings.saveMessage(kind, "Please pay {balance}."))
        assertEquals("Please pay {balance}." to true, settings.message(kind))
        settings.resetMessage(kind)
        assertEquals(kind.default to false, settings.message(kind))
    }

    @Test fun theCustomerPriceMessageRefusesAMisspelledPlaceholder() = runBlocking {
        assertNotNull(settings.saveTemplate("Hi {nmae}"))
        assertNull(db.appTextDao().get(AppText.TEMPLATE))
        assertNull(settings.saveTemplate("Hi {Name}, {price}"))
    }
}
