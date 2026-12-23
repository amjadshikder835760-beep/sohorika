package com.example.sohokari

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

class ListenService : Service(), RecognitionListener {
    private val wakeWord = "সহকারী"
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private lateinit var tts: TextToSpeech

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this) { tts.language = Locale("bn", "BD") }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        val stop = PendingIntent.getService(this, 0,
            Intent(this, ListenService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("listen", "শোনা", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "listen")
        } else Notification.Builder(this)
        val note = builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("সহকারী শুনছে")
            .setContentText("বন্ধ করতে নিচের বোতাম চাপুন")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "বন্ধ করুন", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 30)
            startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, note)
        listen(0)
        return START_NOT_STICKY
    }

    private val restart = Runnable {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(this)
        recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD"))
    }

    private fun listen(delay: Long) {
        handler.removeCallbacks(restart)
        handler.postDelayed(restart, delay)
    }

    override fun onResults(results: Bundle?) {
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()?.lowercase() ?: ""
        var delay = 300L
        if (wakeWord in heard) {
            val command = heard.substringAfter(wakeWord).trim()
            if (command.isEmpty()) say("বলুন") else run(command)
            delay = 2000L
        }
        listen(delay)
    }

    override fun onError(error: Int) {
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) stopSelf()
        else listen(1000)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun run(c: String) {
        when {
            "টর্চ" in c -> torch("বন্ধ" !in c)
            "ওয়াইফাই" in c -> open(Intent(Settings.ACTION_WIFI_SETTINGS))
            "ব্লুটুথ" in c -> open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "সেটিং" in c -> open(Intent(Settings.ACTION_SETTINGS))
            "কল" in c || "ডায়াল" in c -> open(Intent(Intent.ACTION_DIAL))
            "ক্যামেরা" in c -> open(Intent("android.media.action.STILL_IMAGE_CAMERA"))
            "ইউটিউব" in c -> web("https://www.youtube.com")
            "ফেসবুক" in c -> web("https://www.facebook.com")
            else -> web("https://www.google.com/search?q=" + Uri.encode(c))
        }
    }

    private fun web(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun open(i: Intent) {
        try { say("খুলছি"); startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { say("খুলতে পারলাম না") }
    }

    private fun torch(on: Boolean) {
        try {
            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.first {
                cm.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.setTorchMode(id, on)
        } catch (e: Exception) { say("টর্চ চালু করা গেল না") }
    }

    private fun say(t: String) { tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "s") }

    override fun onDestroy() {
        handler.removeCallbacks(restart)
        recognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
