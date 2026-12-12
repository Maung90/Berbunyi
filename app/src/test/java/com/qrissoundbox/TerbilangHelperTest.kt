package com.qrissoundbox

import org.junit.Assert.assertEquals
import org.junit.Test

class TerbilangHelperTest {
    @Test
    fun convertsRupiahAmountsToNaturalIndonesianWords() {
        assertEquals("nol", TerbilangHelper.toWords(0))
        assertEquals("seribu", TerbilangHelper.toWords(1_000))
        assertEquals("sebelas ribu lima ratus", TerbilangHelper.toWords(11_500))
        assertEquals("dua puluh lima ribu lima ratus", TerbilangHelper.toWords(25_500))
        assertEquals("seratus lima puluh ribu", TerbilangHelper.toWords(150_000))
        assertEquals(
            "satu juta dua ratus lima puluh ribu",
            TerbilangHelper.toWords(1_250_000)
        )
    }

    @Test
    fun convertsNegativeLongWithoutOverflow() {
        assertEquals("minus satu", TerbilangHelper.toWords(-1))
        assertEquals(
            "minus sembilan kuintiliun dua ratus dua puluh tiga kuadriliun " +
                "tiga ratus tujuh puluh dua triliun tiga puluh enam miliar " +
                "delapan ratus lima puluh empat juta tujuh ratus tujuh puluh lima ribu " +
                "delapan ratus delapan",
            TerbilangHelper.toWords(Long.MIN_VALUE)
        )
    }
}
