package com.qrissoundbox

import org.junit.Assert.assertEquals
import org.junit.Test

class PrefsHelperTest {
    @Test
    fun historyKeepsOnlyTheTenNewestEntries() {
        val entries = (0..10).map {
            TransactionLog(timestamp = "$it", merchantName = "Merchant", amount = it.toLong())
        }

        val limited = limitTransactionHistory(entries)

        assertEquals(10, limited.size)
        assertEquals(entries.take(10), limited)
    }
}
