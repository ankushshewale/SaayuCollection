package com.saayu.collection

import com.saayu.collection.data.BackupRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupRecordTest {
    private fun record(time: Long, sarees: Int = 1) = BackupRecord(time, "b.zip", "content://x", 1000, sarees, 3, 1, 2, 0, 5)

    @Test fun summaryUsesSingularAndPlural() {
        assertEquals("1 saree \u00B7 3 photos \u00B7 1 wholesaler \u00B7 2 customers \u00B7 0 orders \u00B7 5 payments", record(1).summary())
    }

    @Test fun historyKeepsTheNewestFiveFirst() {
        var h = emptyList<BackupRecord>()
        for (t in 1L..7L) h = BackupRecord.addTo(h, record(t))
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), h.map { it.time })
    }
}
