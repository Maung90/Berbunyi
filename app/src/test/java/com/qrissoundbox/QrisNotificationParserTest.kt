package com.qrissoundbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrisNotificationParserTest {
    @Test
    fun parsesIncomingRupiahAmountsAndRejectsPromotions() {
        assertEquals(25_000L, QrisNotificationParser.parseAmount("Pembayaran diterima Rp25.000"))
        assertEquals(
            25_000L,
            QrisNotificationParser.parseAmount("Rp. 25.000 diterima di nama merchant")
        )
        assertEquals(
            25_000L,
            QrisNotificationParser.parseAmount("Rp.25.000 diterima di nama merchant")
        )
        assertEquals(1_250_000L, QrisNotificationParser.parseAmount("Dana masuk Rp 1,250,000"))
        assertNull(QrisNotificationParser.parseAmount("Promo cashback berhasil Rp25.000"))
        assertNull(QrisNotificationParser.parseAmount("Pembayaran berhasil"))
    }
}
