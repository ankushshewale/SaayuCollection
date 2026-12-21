package com.saayu.collection.web

import androidx.room.InvalidationTracker
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.Wholesaler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WebRevTest {
    @Test fun aChangeInTheDatabaseBumpsTheVersion() = runBlocking {
        val db = InMemoryDatabaseTest.newDb()
        val observer = object : InvalidationTracker.Observer(WebRev.TABLES) {
            override fun onInvalidated(tables: Set<String>) = WebRev.bump()
        }
        db.invalidationTracker.addObserver(observer)
        val before = WebRev.value
        db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        var waited = 0
        while (WebRev.value == before && waited < 5000) { Thread.sleep(50); waited += 50 }
        assertTrue("version did not change", WebRev.value > before)
        db.invalidationTracker.removeObserver(observer)
        db.close()
    }
}
