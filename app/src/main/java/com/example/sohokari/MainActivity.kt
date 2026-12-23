package com.example.sohokari

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.speech.RecognizerIntent
import android.widget.TextView
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("jaber", MODE_PRIVATE) }
    private val watcher = SharedPreferences.OnSharedPreferenceChangeListener { p, _ ->
        status.text = p.getString("status", "")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun button(label: String, action: () -> Unit) = box.addView(Button(this).apply {
            text = label
            textSize = 22f
            setOnClickListener { action() }
        })
        button("▶ শোনা চালু করুন") { start() }
        button("■ বন্ধ করুন") { stopService(Intent(this, ListenService::class.java)) }
        button("🎤 চাপুন আর বলুন") { ask() }
        status = TextView(this).apply { textSize = 20f; setPadding(32, 32, 32, 32) }
        box.addView(status)
        setContentView(box)
    }

    override fun onResume() {
        super.onResume()
        status.text = prefs.getString("status", "")
        prefs.registerOnSharedPreferenceChangeListener(watcher)
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(watcher)
        super.onPause()
    }

    private fun ask() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
        // stop the background listener so it does not hold the microphone
        stopService(Intent(this, ListenService::class.java))
        try { startActivityForResult(i, 2) }
        catch (e: Exception) { status.text = "ভয়েস সার্ভিস পাওয়া যায়নি" }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != 2) return
        val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (res != RESULT_OK || heard == null) {
            status.text = "কিছু শোনা যায়নি (কোড " + res + ")"
            return
        }
        status.text = "শুনলাম: " + heard
        start(heard.lowercase())
    }

    private fun start(command: String? = null) {
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(missing.toTypedArray(), 1)
            return
        }
        // Needed so the app may open other screens while it is in the background
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Display over other apps অনুমতি দিন, তারপর আবার চাপুন",
                Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
            return
        }
        val i = Intent(this, ListenService::class.java)
        if (command != null) i.putExtra("command", command)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
    }
}
