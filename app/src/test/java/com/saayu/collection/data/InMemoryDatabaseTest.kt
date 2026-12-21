package com.saayu.collection.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shows the test setup works: Room in memory under Robolectric. Service tests build on [newDb]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class InMemoryDatabaseTest {
    private lateinit var db: AppDatabase

    @Before fun open() {
        db = newDb()
    }

    @After fun close() = db.close()

    @Test fun savesAndReadsAWholesaler() = runBlocking {
        val id = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        assertEquals("Mauli Textiles", db.wholesalerDao().get(id)?.name)
    }

    companion object {
        fun newDb(): AppDatabase = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }
}
