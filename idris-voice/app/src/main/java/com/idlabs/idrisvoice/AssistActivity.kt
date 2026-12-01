package com.idlabs.idrisvoice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import android.provider.ContactsContract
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

/** Compact native assistant panel used by the Home gesture and Hey Idris wake phrase. */
class AssistActivity : Activity() {
    private var recognizer: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var cameraManager: CameraManager
    private var torchCameraId: String? = null
    private var pendingTorch: Boolean? = null

    companion object {
        private const val REQUEST_MIC = 7001
        private const val REQUEST_CAMERA = 7002
        private const val REQUEST_CONTACT = 7003
        const val EXTRA_COMMAND = "com.idlabs.idrisvoice.ASSIST_COMMAND"
        private const val EXTRA_ASSIST_TEXT = "com.idlabs.idrisvoice.ASSIST_TEXT"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraManager = getSystemService(CAMERA_SERVICE) as CameraManager
        torchCameraId = findTorchCamera()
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
        val initialCommand = intent.getStringExtra(EXTRA_COMMAND)
        if (!initialCommand.isNullOrBlank()) {
            handleCommand(initialCommand)
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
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
        val mic = TextView(this).apply {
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
            override fun onEndOfSpeech() { status.text = "WORKING ON IT..." }
            override fun onError(error: Int) {
                status.text = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "I DIDN'T CATCH THAT — TAP THE MIC"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "TAP THE MIC AND SPEAK"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "NETWORK NEEDED FOR SPEECH TEXT — TRY AGAIN"
                    else -> "VOICE INPUT STOPPED — TAP THE MIC"
                }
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        try { sr.startListening(intent) } catch (_: Exception) { status.text = "TAP THE MIC TO TRY AGAIN" }
    }

    private fun handleCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
            .removePrefix("hey idris ").removePrefix("idris ")
        when {
            command.startsWith("open ") || command.startsWith("launch ") || command.startsWith("start ") -> {
                val wanted = command.removePrefix("open ").removePrefix("launch ").removePrefix("start ").trim()
                val matches = packageManager.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
                )
                val found = matches.firstOrNull {
                    it.loadLabel(packageManager).toString().lowercase(Locale.ROOT).contains(wanted)
                }
                if (found == null) showStatus("I COULDN'T FIND $wanted")
                else try {
                    startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(found.activityInfo.packageName, found.activityInfo.name))
                    finish()
                } catch (_: Exception) { showStatus("ANDROID COULDN'T OPEN $wanted") }
            }
            command.contains("flashlight") || command.contains("torch") -> {
                val turnOn = !(command.contains("off") || command.contains("disable"))
                if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    pendingTorch = turnOn
                    requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
                } else showStatus(setTorch(turnOn))
            }
            command.contains("battery") -> {
                val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
                showStatus(if (percent >= 0) "BATTERY: $percent%" else "BATTERY UNAVAILABLE")
            }
            command.contains("wifi settings") || command.contains("open wifi") ->
                openSettings(android.provider.Settings.ACTION_WIFI_SETTINGS)
            command.contains("bluetooth settings") || command.contains("open bluetooth") ->
                openSettings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
            command.contains("settings") -> openSettings(android.provider.Settings.ACTION_SETTINGS)
            command.startsWith("call ") || command.startsWith("phone ") -> {
                try {
                    startActivityForResult(Intent(Intent.ACTION_PICK,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI), REQUEST_CONTACT)
                } catch (_: Exception) { showStatus("CONTACT PICKER UNAVAILABLE") }
            }
            else -> {
                status.text = "OPENING IDRIS AI STUDIO..."
                startActivity(Intent(this, MainActivity::class.java).putExtra(EXTRA_ASSIST_TEXT, raw))
                finish()
            }
        }
    }

    private fun showStatus(message: String) {
        status.text = message.uppercase(Locale.ROOT)
    }

    private fun openSettings(action: String) {
        try { startActivity(Intent(action)); finish() }
        catch (_: Exception) { showStatus("PHONE SETTINGS UNAVAILABLE") }
    }

    private fun findTorchCamera(): String? = try {
        cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (_: Exception) { null }

    private fun setTorch(enabled: Boolean): String {
        val id = torchCameraId ?: return "Flashlight unavailable."
        return try {
            cameraManager.setTorchMode(id, enabled)
            if (enabled) "Flashlight on." else "Flashlight off."
        } catch (_: Exception) { "Could not change the flashlight." }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONTACT && resultCode == RESULT_OK && data?.data != null) {
            var number: String? = null
            try {
                contentResolver.query(data.data!!,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { cursor: Cursor ->
                    if (cursor.moveToFirst()) number = cursor.getString(0)
                }
            } catch (_: Exception) {}
            if (!number.isNullOrBlank()) {
                try { startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", number, null))); finish() }
                catch (_: Exception) { showStatus("PHONE DIALER UNAVAILABLE") }
            } else showStatus("NO NUMBER FOUND FOR THAT CONTACT")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_MIC -> if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startListening()
                else finish()
            REQUEST_CAMERA -> {
                val desired = pendingTorch
                pendingTorch = null
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && desired != null)
                    showStatus(setTorch(desired))
                else showStatus("CAMERA PERMISSION NEEDED FOR FLASHLIGHT")
            }
        }
    }

    private fun stopRecognizer() {
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
    }

    override fun onDestroy() {
        stopRecognizer()
        sendBroadcast(Intent(IdrisWakeWordService.ACTION_ASSISTANT_CLOSED).setPackage(packageName))
        super.onDestroy()
    }
}
