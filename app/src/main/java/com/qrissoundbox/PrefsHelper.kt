package com.qrissoundbox

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class MerchantOption(val packageName: String, val displayName: String)

data class TransactionLog(
    val timestamp: String,
    val merchantName: String,
    val amount: Long
)

class PrefsHelper(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun getAnnouncementVolume(): Int =
        preferences.getInt(KEY_ANNOUNCEMENT_VOLUME, DEFAULT_ANNOUNCEMENT_VOLUME).coerceIn(50, 100)

    fun setAnnouncementVolume(percent: Int) {
        preferences.edit()
            .putInt(KEY_ANNOUNCEMENT_VOLUME, percent.coerceIn(50, 100))
            .apply()
    }

    fun getTargetMusicVolume(maxVolume: Int): Int =
        (maxVolume.coerceAtLeast(0) * getAnnouncementVolume() / 100f)
            .roundToInt()
            .coerceIn(0, maxVolume.coerceAtLeast(0))

    fun isMerchantEnabled(packageName: String): Boolean {
        val merchant = MERCHANTS.firstOrNull { it.packageName == packageName } ?: return false
        return preferences.getBoolean(merchantPreferenceKey(merchant), true)
    }

    fun setMerchantEnabled(packageName: String, enabled: Boolean) {
        val merchant = MERCHANTS.firstOrNull { it.packageName == packageName }
            ?: throw IllegalArgumentException("Unknown merchant package: $packageName")
        preferences.edit().putBoolean(merchantPreferenceKey(merchant), enabled).apply()
    }

    fun getTransactionHistory(): List<TransactionLog> = synchronized(HISTORY_LOCK) {
        readTransactionHistory()
    }

    fun addTransaction(packageName: String, amount: Long) {
        val merchantName = MERCHANTS.firstOrNull { it.packageName == packageName }?.displayName
            ?: packageName
        val transaction = TransactionLog(
            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
            merchantName = merchantName,
            amount = amount
        )

        synchronized(HISTORY_LOCK) {
            val updatedHistory = limitTransactionHistory(listOf(transaction) + readTransactionHistory())
            val json = JSONArray()
            updatedHistory.forEach { entry ->
                json.put(
                    JSONObject()
                        .put("timestamp", entry.timestamp)
                        .put("merchantName", entry.merchantName)
                        .put("amount", entry.amount)
                )
            }
            preferences.edit().putString(KEY_TRANSACTION_HISTORY, json.toString()).apply()
        }
    }

    fun clearTransactionHistory() {
        synchronized(HISTORY_LOCK) {
            preferences.edit().remove(KEY_TRANSACTION_HISTORY).apply()
        }
    }

    private fun readTransactionHistory(): List<TransactionLog> {
        val json = JSONArray(preferences.getString(KEY_TRANSACTION_HISTORY, "[]"))
        return (0 until json.length()).map { index ->
            val entry = json.getJSONObject(index)
            TransactionLog(
                timestamp = entry.getString("timestamp"),
                merchantName = entry.getString("merchantName"),
                amount = entry.getLong("amount")
            )
        }
    }

    private fun merchantPreferenceKey(merchant: MerchantOption): String =
        "$KEY_MERCHANT_PREFIX${merchant.packageName}"

    companion object {
        const val ACTION_TRANSACTION_UPDATED = "com.example.qrissoundbox.TRANSACTION_UPDATED"
        const val MAX_TRANSACTION_HISTORY = 10

        val MERCHANTS = listOf(
            MerchantOption("com.gojek.merchant", "GoPay Merchant"),
            MerchantOption("id.dana.biz", "DANA Bisnis"),
            MerchantOption("id.dana", "DANA (Aplikasi Utama)"),
            MerchantOption("com.shopee.merchant.id", "Shopee Partner"),
            MerchantOption("com.bca.merchant", "BCA Merchant"),
            MerchantOption("id.co.bri.merchant", "BRI Merchant"),
            MerchantOption("com.whatsapp", "WhatsApp (Mode Testing)")
        )

        private const val PREFERENCES_NAME = "qris_soundbox_preferences"
        private const val KEY_ANNOUNCEMENT_VOLUME = "announcement_volume"
        private const val KEY_MERCHANT_PREFIX = "merchant_enabled_"
        private const val KEY_TRANSACTION_HISTORY = "transaction_history"
        private const val DEFAULT_ANNOUNCEMENT_VOLUME = 100
        private val HISTORY_LOCK = Any()
    }
}

internal fun limitTransactionHistory(transactions: List<TransactionLog>): List<TransactionLog> =
    transactions.take(PrefsHelper.MAX_TRANSACTION_HISTORY)
