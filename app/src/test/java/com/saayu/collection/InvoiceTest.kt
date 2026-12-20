package com.saayu.collection

import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceLine
import com.saayu.collection.domain.InvoicePayment
import org.junit.Assert.assertEquals
import org.junit.Test

class InvoiceTest {
    private fun data(paid: Int) = InvoiceData(
        "SC-0042", "20 Dec 2026", "Shop", "", "", "Priya", "", "",
        listOf(InvoiceLine("Silk", "S1", "Red", 2, 1500), InvoiceLine("Cotton", "", "", 1, 700)),
        if (paid > 0) listOf(InvoicePayment("20 Dec", "UPI", paid)) else emptyList(),
    )

    @Test fun totalsAddUpAcrossLines() {
        val d = data(1000)
        assertEquals(3700, d.total)
        assertEquals(1000, d.paid)
        assertEquals(2700, d.balance)
    }

    @Test fun balanceNeverNegative() {
        assertEquals(0, data(5000).balance)
    }

    @Test fun numberIsPadded() {
        assertEquals("SC-0042", Invoice.number(42))
        assertEquals("SC-12345", Invoice.number(12345))
    }

    @Test fun captionShowsBalanceOrPaidInFull() {
        assertEquals("Invoice SC-0042 from Shop. Total \u20B93,700, balance due \u20B92,700. Thank you!", Invoice.caption(data(1000)))
        assertEquals("Invoice SC-0042 from Shop. Total \u20B93,700, paid in full. Thank you!", Invoice.caption(data(3700)))
    }
}
