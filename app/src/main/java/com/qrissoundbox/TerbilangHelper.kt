package com.qrissoundbox

import java.math.BigInteger

object TerbilangHelper {
    private val scales = listOf("", "ribu", "juta", "miliar", "triliun", "kuadriliun", "kuintiliun")
    private val units = listOf(
        "", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan"
    )

    fun toWords(value: Long): String {
        if (value == 0L) return "nol"

        var remaining = BigInteger.valueOf(value).abs()
        val thousand = BigInteger.valueOf(1_000)
        val parts = mutableListOf<String>()
        var scale = 0

        while (remaining.signum() > 0) {
            val division = remaining.divideAndRemainder(thousand)
            val group = division[1].toInt()
            if (group > 0) {
                parts += when {
                    scale == 1 && group == 1 -> "seribu"
                    scale == 0 -> underThousand(group)
                    else -> "${underThousand(group)} ${scales[scale]}"
                }
            }
            remaining = division[0]
            scale++
        }

        val words = parts.asReversed().joinToString(" ")
        return if (value < 0) "minus $words" else words
    }

    private fun underThousand(value: Int): String {
        if (value < 10) return units[value]
        if (value == 10) return "sepuluh"
        if (value == 11) return "sebelas"
        if (value < 20) return "${units[value % 10]} belas"
        if (value < 100) {
            val remainder = value % 10
            return "${units[value / 10]} puluh" +
                if (remainder == 0) "" else " ${units[remainder]}"
        }

        val remainder = value % 100
        val hundreds = if (value / 100 == 1) "seratus" else "${units[value / 100]} ratus"
        return hundreds + if (remainder == 0) "" else " ${underThousand(remainder)}"
    }
}
