package com.qrissoundbox

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var prefs: PrefsHelper
    private lateinit var accessStatus: TextView
    private lateinit var ttsStatus: TextView
    private lateinit var batteryStatus: TextView
    private lateinit var ttsSettingsButton: Button
    private lateinit var volumeLabel: TextView
    private lateinit var transactionList: LinearLayout
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsSettingsOpened = false
    private var receiverRegistered = false
    private var previousTestVolume: Int? = null
    private var activeTestUtterance: String? = null
    private var nextTestId = 0

    private val transactionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == PrefsHelper.ACTION_TRANSACTION_UPDATED) {
                refreshTransactionHistory()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsHelper(this)

        val padding = (24 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        addSection(layout, "QRIS Soundbox")
        accessStatus = addStatus(layout, "Akses Notifikasi: Memeriksa...")
        layout.addView(button("Aktifkan Izin Notifikasi") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })

        ttsStatus = addStatus(layout, "Mesin Suara (TTS): Memeriksa...")
        ttsSettingsButton = button("Pengaturan TTS HP") {
            ttsSettingsOpened = true
            try {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "Pengaturan TTS tidak tersedia", Toast.LENGTH_SHORT).show()
            }
        }.apply { visibility = View.GONE }
        layout.addView(ttsSettingsButton)

        batteryStatus = addStatus(layout, "Optimasi Baterai: Memeriksa...")
        layout.addView(button("Matikan Pembatasan Baterai", ::requestIgnoreBatteryOptimizations))

        addSection(layout, "Kontrol Audio")
        volumeLabel = addStatus(layout, "Volume Pengumuman: ${prefs.getAnnouncementVolume()}%")
        layout.addView(SeekBar(this).apply {
            max = 50
            progress = prefs.getAnnouncementVolume() - 50
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val percent = progress + 50
                    volumeLabel.text = "Volume Pengumuman: $percent%"
                    prefs.setAnnouncementVolume(percent)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
            })
        })
        layout.addView(button("Tes Suara (Nominal Acak)", ::speakRandomTestAmount))

        addSection(layout, "Aplikasi Merchant")
        PrefsHelper.MERCHANTS.forEach { merchant ->
            layout.addView(CheckBox(this).apply {
                text = merchant.displayName
                isChecked = prefs.isMerchantEnabled(merchant.packageName)
                setOnCheckedChangeListener { _, checked ->
                    prefs.setMerchantEnabled(merchant.packageName, checked)
                }
            })
        }

        val historyHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val historyTitle = sectionTitle("10 Transaksi Terakhir")
        historyHeader.addView(
            historyTitle,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        historyHeader.addView(button("Hapus Log") {
            prefs.clearTransactionHistory()
            refreshTransactionHistory()
        })
        layout.addView(historyHeader)
        transactionList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        layout.addView(transactionList)

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(
                layout,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        })

        initializeTts()
        updateAccessStatus()
        updateBatteryStatus()
        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        registerTransactionReceiver()
        updateAccessStatus()
        updateBatteryStatus()
        refreshTransactionHistory()
        if (ttsSettingsOpened) {
            ttsSettingsOpened = false
            initializeTts()
        }
    }

    override fun onPause() {
        if (receiverRegistered) {
            unregisterReceiver(transactionReceiver)
            receiverRegistered = false
        }
        super.onPause()
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            ttsStatus.text = "Mesin Suara (TTS): Error ($status)"
            ttsSettingsButton.visibility = View.VISIBLE
            Log.e(TAG, "TextToSpeech initialization: ERROR ($status)")
            return
        }

        Log.d(TAG, "TextToSpeech initialization: SUCCESS")
        val languageStatus = tts?.setLanguage(Locale("id", "ID"))
        when (languageStatus) {
            TextToSpeech.LANG_MISSING_DATA -> {
                ttsReady = false
                ttsStatus.text = "Mesin Suara (TTS): Bahasa Indonesia belum diunduh"
                ttsSettingsButton.visibility = View.VISIBLE
                Log.e(TAG, "TextToSpeech language: LANG_MISSING_DATA")
            }
            TextToSpeech.LANG_NOT_SUPPORTED -> {
                ttsReady = false
                ttsStatus.text = "Mesin Suara (TTS): Bahasa Indonesia tidak didukung"
                ttsSettingsButton.visibility = View.VISIBLE
                Log.e(TAG, "TextToSpeech language: LANG_NOT_SUPPORTED")
            }
            null -> {
                ttsReady = false
                ttsStatus.text = "Mesin Suara (TTS): Error"
                ttsSettingsButton.visibility = View.VISIBLE
                Log.e(TAG, "TextToSpeech language: ERROR (engine unavailable)")
            }
            else -> {
                ttsReady = languageStatus >= 0
                if (ttsReady) {
                    ttsStatus.text = "Mesin Suara (TTS): Siap (Bahasa Indonesia)"
                    ttsSettingsButton.visibility = View.GONE
                    Log.d(TAG, "TextToSpeech language: SUCCESS (id-ID)")
                    tts?.setOnUtteranceProgressListener(testUtteranceListener)
                } else {
                    ttsStatus.text = "Mesin Suara (TTS): Error ($languageStatus)"
                    ttsSettingsButton.visibility = View.VISIBLE
                    Log.e(TAG, "TextToSpeech language: ERROR ($languageStatus)")
                }
            }
        }
    }

    override fun onDestroy() {
        restoreTestVolume()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private val testUtteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = finishTestUtterance(utteranceId)

        override fun onError(utteranceId: String?) = finishTestUtterance(utteranceId)

        override fun onStop(utteranceId: String?, interrupted: Boolean) =
            finishTestUtterance(utteranceId)
    }

    private fun initializeTts() {
        restoreTestVolume()
        tts?.shutdown()
        ttsReady = false
        ttsStatus.text = "Mesin Suara (TTS): Memeriksa..."
        ttsSettingsButton.visibility = View.GONE
        tts = TextToSpeech(this, this)
    }

    private fun speakRandomTestAmount() {
        if (!ttsReady) {
            Toast.makeText(this, "Text-to-Speech bahasa Indonesia belum siap", Toast.LENGTH_SHORT).show()
            return
        }

        val amount = Random.nextInt(5, 251) * 1_000L
        val audioManager = getSystemService(AudioManager::class.java)
        if (previousTestVolume == null) {
            previousTestVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        val utteranceId = "local-test-${nextTestId++}"
        activeTestUtterance = utteranceId
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            prefs.getTargetMusicVolume(audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)),
            0
        )
        val result = tts?.speak(
            "Pembayaran QRIS diterima, ${TerbilangHelper.toWords(amount)} rupiah",
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )
        if (result != TextToSpeech.SUCCESS) finishTestUtterance(utteranceId)
    }

    private fun finishTestUtterance(utteranceId: String?) {
        if (utteranceId == activeTestUtterance) restoreTestVolume()
    }

    private fun restoreTestVolume() {
        previousTestVolume?.let {
            getSystemService(AudioManager::class.java)
                .setStreamVolume(AudioManager.STREAM_MUSIC, it, 0)
        }
        previousTestVolume = null
        activeTestUtterance = null
    }

    private fun addSection(layout: LinearLayout, title: String) {
        layout.addView(sectionTitle(title))
    }

    private fun sectionTitle(title: String): TextView =
        TextView(this).apply {
            text = title
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 20, 0, 8)
        }

    private fun addStatus(layout: LinearLayout, initialText: String): TextView =
        TextView(this).apply {
            text = initialText
            textSize = 16f
            layout.addView(
                this,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * resources.displayMetrics.density).toInt()
                }
            )
        }

    private fun button(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }

    private fun updateAccessStatus() {
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val componentName = "${packageName}/${QrisNotificationService::class.java.name}"
        val enabled = enabledListeners.split(':').any { it.equals(componentName, ignoreCase = true) }
        accessStatus.text = if (enabled) {
            "Akses Notifikasi: Aktif"
        } else {
            "Akses Notifikasi: Belum Aktif"
        }
    }

    private fun updateBatteryStatus() {
        val ignoringOptimizations =
            getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        batteryStatus.text = if (ignoringOptimizations) {
            "Optimasi Baterai: Dikecualikan"
        } else {
            "Optimasi Baterai: Aktif"
        }
    }

    private fun refreshTransactionHistory() {
        transactionList.removeAllViews()
        val history = prefs.getTransactionHistory()
        if (history.isEmpty()) {
            transactionList.addView(TextView(this).apply {
                text = "Belum ada transaksi tercatat"
            })
            return
        }

        val formatter = NumberFormat.getIntegerInstance(Locale("id", "ID"))
        history.forEach { transaction ->
            transactionList.addView(TextView(this).apply {
                text = "${transaction.timestamp} - ${transaction.merchantName} - " +
                    "Rp ${formatter.format(transaction.amount)}"
                setPadding(0, 4, 0, 4)
            })
        }
    }

    private fun registerTransactionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(PrefsHelper.ACTION_TRANSACTION_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(transactionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(transactionReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun requestIgnoreBatteryOptimizations() {
        val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(requestIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "Pengaturan optimasi baterai tidak tersedia", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
    }

    private companion object {
        const val TAG = "MainActivity"
        const val REQUEST_NOTIFICATIONS = 1
    }
}
