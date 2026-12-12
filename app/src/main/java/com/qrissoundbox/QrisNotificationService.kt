package com.qrissoundbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.media.AudioManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class QrisNotificationService : NotificationListenerService(), TextToSpeech.OnInitListener {
    private val prefs by lazy { PrefsHelper(applicationContext) }
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lastMessageHash: Int? = null
    private var lastMessageAt = 0L
    private var previousMusicVolume: Int? = null
    private var pendingAnnouncements = 0
    private var nextUtteranceId = 0L
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) = finishAnnouncement()

            override fun onError(utteranceId: String?) = finishAnnouncement()
        })
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        if (foregroundStarted) return

        createNotificationChannel()
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("QRIS Soundbox Aktif")
            .setContentText("Memantau pembayaran masuk")
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            Log.e(TAG, "TextToSpeech initialization: ERROR ($status)")
            return
        }

        Log.d(TAG, "TextToSpeech initialization: SUCCESS")
        val languageStatus = tts?.setLanguage(Locale("id", "ID"))
        when (languageStatus) {
            TextToSpeech.LANG_MISSING_DATA -> {
                ttsReady = false
                Log.e(TAG, "TextToSpeech language: LANG_MISSING_DATA")
            }
            TextToSpeech.LANG_NOT_SUPPORTED -> {
                ttsReady = false
                Log.e(TAG, "TextToSpeech language: LANG_NOT_SUPPORTED")
            }
            null -> {
                ttsReady = false
                Log.e(TAG, "TextToSpeech language: ERROR (engine unavailable)")
            }
            else -> {
                ttsReady = languageStatus >= 0
                if (ttsReady) {
                    Log.d(TAG, "TextToSpeech language: SUCCESS (id-ID)")
                } else {
                    Log.e(TAG, "TextToSpeech language: ERROR ($languageStatus)")
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d(TAG, "Notification received from package ${sbn.packageName} (id=${sbn.id})")
        }
        val isDanaNotification = sbn.packageName.startsWith("id.dana")
        if (isDanaNotification) {
            Log.d(TAG, "DANA notification received from package ${sbn.packageName}")
        }
        if (!prefs.isMerchantEnabled(sbn.packageName)) {
            if (isDanaNotification) Log.d(TAG, "DANA source is disabled in merchant settings")
            return
        }

        val extras = sbn.notification.extras
        val message = listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT,
            Notification.EXTRA_INFO_TEXT
        ).mapNotNull { extras.getCharSequence(it)?.toString() }
            .distinct()
            .joinToString(" ")
        val amount = QrisNotificationParser.parseAmount(message)
        if (amount == null) {
            if (isDanaNotification) {
                Log.d(TAG, "DANA notification ignored: no incoming-payment keyword or Rupiah amount")
            }
            return
        }

        val now = SystemClock.elapsedRealtime()
        val messageHash = "${sbn.packageName}|$message".hashCode()
        if (messageHash == lastMessageHash && now - lastMessageAt < DUPLICATE_WINDOW_MS) return
        lastMessageHash = messageHash
        lastMessageAt = now

        prefs.addTransaction(sbn.packageName, amount)
        if (isDanaNotification) Log.d(TAG, "DANA transaction added to local history")
        sendBroadcast(
            android.content.Intent(PrefsHelper.ACTION_TRANSACTION_UPDATED)
                .setPackage(packageName)
        )
        announce("Pembayaran QRIS diterima, ${TerbilangHelper.toWords(amount)} rupiah")
    }

    override fun onDestroy() {
        restoreMusicVolume()
        if (foregroundStarted) stopForeground(STOP_FOREGROUND_REMOVE)
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "QRIS Soundbox",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Status pemantauan pembayaran QRIS"
            setSound(null, null)
            enableVibration(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun announce(message: String) {
        if (!ttsReady) return

        val manager = audioManager
        if (pendingAnnouncements == 0) {
            previousMusicVolume = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        manager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            prefs.getTargetMusicVolume(manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)),
            0
        )
        pendingAnnouncements++

        val result = tts?.speak(
            message,
            TextToSpeech.QUEUE_ADD,
            null,
            "qris-${nextUtteranceId++}"
        )
        if (result != TextToSpeech.SUCCESS) finishAnnouncement()
    }

    private fun finishAnnouncement() {
        if (pendingAnnouncements > 0 && --pendingAnnouncements == 0) {
            restoreMusicVolume()
        }
    }

    private fun restoreMusicVolume() {
        previousMusicVolume?.let {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0)
            previousMusicVolume = null
        }
        pendingAnnouncements = 0
    }

    private companion object {
        const val TAG = "QrisNotificationService"
        const val CHANNEL_ID = "qris_soundbox_service"
        const val NOTIFICATION_ID = 1001
        const val DUPLICATE_WINDOW_MS = 5_000L
    }
}

internal object QrisNotificationParser {
    private val amountPattern = Regex("Rp\\.?\\s*([0-9][0-9.,]*)", RegexOption.IGNORE_CASE)
    private val incomingKeywords = listOf("diterima", "masuk", "berhasil")
    private val promotionKeywords = listOf("cashback", "diskon", "promo", "voucher")

    fun parseAmount(message: String): Long? {
        val normalized = message.lowercase(Locale.ROOT)
        if (promotionKeywords.any(normalized::contains)) return null
        if (incomingKeywords.none(normalized::contains)) return null

        val amountText = amountPattern.find(message)?.groupValues?.get(1) ?: return null
        return amountText.replace(Regex("[.,]"), "").toLongOrNull()
    }
}
