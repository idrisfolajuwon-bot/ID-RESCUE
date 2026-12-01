package com.idlabs.idrisvoice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.WindowManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** Lightweight, translucent assistant surface shown for Android's Home/assist gesture. */
class AssistActivity : Activity() {
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var mic: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.28f)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        window.attributes = window.attributes.apply {
            gravity = Gravity.BOTTOM
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            dimAmount = 0.28f
        }
        setContentView(buildPanel())
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7001)
        } else startListening()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildPanel(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(22), dp(26), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.rgb(9, 11, 27))
                cornerRadii = floatArrayOf(dp(28).toFloat(),dp(28).toFloat(),dp(28).toFloat(),dp(28).toFloat(),0f,0f,0f,0f)
                setStroke(dp(1), Color.rgb(103, 92, 235))
            }
            elevation = dp(18).toFloat()
        }
        val brand = TextView(this).apply {
            text = "IDRIS"
            textSize = 22f
            letterSpacing = 0.22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        val tagline = TextView(this).apply {
            text = "YOUR ASSISTANT"
            textSize = 10f
            letterSpacing = 0.18f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(158, 158, 194))
        }
        mic = TextView(this).apply {
            text = "🎙"
            textSize = 39f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(75, 67, 211))
                setStroke(dp(3), Color.rgb(148, 137, 255))
            }
            elevation = dp(8).toFloat()
            setOnClickListener { startListening() }
        }
        status = TextView(this).apply {
            text = "IDRIS IS READY"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        val cancel = TextView(this).apply {
            text = "CLOSE"
            textSize = 11f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(186, 180, 255))
            setPadding(0, dp(16), 0, 0)
            setOnClickListener { finish() }
        }
        panel.addView(brand, LinearLayout.LayoutParams(-1, -2))
        panel.addView(tagline, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        panel.addView(mic, LinearLayout.LayoutParams(dp(104), dp(104)).apply {
            gravity = Gravity.CENTER
            topMargin = dp(16)
            bottomMargin = dp(14)
        })
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        panel.addView(cancel, LinearLayout.LayoutParams(-1, -2))
        return panel
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "VOICE INPUT IS UNAVAILABLE"
            return
        }
        stopRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status.text = "I'M LISTENING" }
            override fun onBeginningOfSpeech() { status.text = "I HEAR YOU..." }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { status.text = "THINKING..." }
            override fun onError(error: Int) {
                status.text = "TAP THE MIC TO TRY AGAIN"
                stopRecognizer()
            }
            override fun onResults(results: Bundle?) {
                val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                stopRecognizer()
                if (phrase.isNotBlank()) handleCommand(phrase) else status.text = "I DIDN'T CATCH THAT"
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val phrase = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!phrase.isNullOrBlank()) status.text = phrase.uppercase(Locale.ROOT)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { sr.startListening(intent) } catch (_: Exception) { status.text = "TAP THE MIC TO TRY AGAIN" }
    }

    private fun handleCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
            .removePrefix("hey idris ").removePrefix("idris ")
        when {
            command.startsWith("open ") || command.startsWith("launch ") -> {
                val wanted = command.removePrefix("open ").removePrefix("launch ").trim()
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val match = packageManager.queryIntentActivities(launcher, 0).firstOrNull {
                    it.loadLabel(packageManager).toString().lowercase(Locale.ROOT).contains(wanted)
                }
                if (match != null) {
                    val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(match.activityInfo.packageName, match.activityInfo.name)
                    startActivity(launch)
                } else Toast.makeText(this, "I couldn't find $wanted.", Toast.LENGTH_LONG).show()
                finish()
            }
            command.contains("battery") -> {
                val intent = registerReceiver(null, IntentFilterCompat.batteryChanged())
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                status.text = if (level >= 0) "BATTERY: $level%" else "BATTERY UNAVAILABLE"
            }
            command.startsWith("call ") || command.startsWith("phone ") -> {
                val picker = Intent(Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                startActivity(picker)
                finish()
            }
            else -> {
                Toast.makeText(this, "Open IDRIS AI STUDIO to continue that request.", Toast.LENGTH_LONG).show()
                finish()
                startActivity(Intent(this, MainActivity::class.java).putExtra("com.idlabs.idrisvoice.ASSIST_TEXT", raw))
            }
        }
    }

    private fun stopRecognizer() {
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7001 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startListening()
        else finish()
    }

    override fun onDestroy() {
        stopRecognizer()
        sendBroadcast(Intent(IdrisWakeWordService.ACTION_ASSISTANT_CLOSED).setPackage(packageName))
        super.onDestroy()
    }
}

/** Avoids retaining a receiver or introducing another manifest dependency. */
private object IntentFilterCompat {
    fun batteryChanged() = android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
}
