package com.idlabs.idrisvoice

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var cameraManager: CameraManager
    private lateinit var voiceStatus: TextView
    private lateinit var heardText: TextView
    private lateinit var torchButton: Button
    private var torchCameraId: String? = null
    private var torchOn = false
    private var pendingTorchState: Boolean? = null
    private var speechReady = false
    private lateinit var speaker: TextToSpeech

    companion object {
        private const val REQUEST_SPEECH = 1001
        private const val REQUEST_MIC = 1002
        private const val REQUEST_CAMERA = 1003
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraManager = getSystemService(CAMERA_SERVICE) as CameraManager
        torchCameraId = findTorchCamera()
        speaker = TextToSpeech(this, this)
        buildInterface()
        updateTorchButton()
    }

    override fun onInit(status: Int) {
        speechReady = status == TextToSpeech.SUCCESS
        if (speechReady) speaker.language = Locale.getDefault()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(30), dp(22), dp(24))
            setBackgroundColor(0xFF080D18.toInt())
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scroll.addView(content)

        content.addView(label("I D LABS  /  ANDROID ASSISTANT", 12, 0xFF70D6FF.toInt()))
        content.addView(label("IDRIS", 42, 0xFFFFFFFF.toInt(), true))
        content.addView(label("VOICE", 18, 0xFF70D6FF.toInt(), true))
        content.addView(label("Your phone. Your voice. Your control.", 14, 0xFFB8C4D8.toInt()))

        voiceStatus = label("Ready when you are.", 17, 0xFFFFFFFF.toInt(), true)
        voiceStatus.setPadding(0, dp(28), 0, dp(8))
        content.addView(voiceStatus)

        val talkButton = button("🎙  TAP TO TALK")
        talkButton.setOnClickListener { startVoiceCommand() }
        content.addView(talkButton)

        heardText = label("Your command will appear here.", 14, 0xFFB8C4D8.toInt())
        heardText.setPadding(0, dp(16), 0, dp(20))
        content.addView(heardText)

        torchButton = button("Turn flashlight ON")
        torchButton.setOnClickListener { requestTorchToggle() }
        content.addView(torchButton)

        val batteryButton = button("Check battery")
        batteryButton.setOnClickListener { reportBattery() }
        content.addView(batteryButton)

        val settingsButton = button("Open phone settings")
        settingsButton.setOnClickListener { openSettings() }
        content.addView(settingsButton)

        content.addView(label("TRY SAYING", 12, 0xFF70D6FF.toInt(), true).apply {
            setPadding(0, dp(26), 0, dp(10))
        })
        content.addView(label("“Open TikTok”\n“Open Free Fire”\n“Turn on the flashlight”\n“Turn off the flashlight”\n“Check my battery”\n“Open settings”", 15, 0xFFE4EAF4.toInt()).apply {
            gravity = Gravity.CENTER
            setLineSpacing(dp(6).toFloat(), 1f)
        })
        content.addView(label("V1 • Tap-to-talk • Commands run on this phone", 11, 0xFF77869C.toInt()).apply {
            setPadding(0, dp(30), 0, 0)
        })

        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
    }

    private fun button(text: String): Button {
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF183A60.toInt()))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
            ).apply { setMargins(0, dp(7), 0, dp(7)) }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun startVoiceCommand() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
            return
        }
        launchSpeechRecognizer()
    }

    private fun launchSpeechRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to IDRIS")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            startActivityForResult(intent, REQUEST_SPEECH)
            voiceStatus.text = "Listening…"
        } catch (_: ActivityNotFoundException) {
            voiceStatus.text = "Speech recognition is not available on this phone."
            speak("Speech recognition is not available on this phone.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SPEECH && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                heardText.text = "You said: “$spoken”"
                handleCommand(spoken)
            } else {
                voiceStatus.text = "I didn't catch that. Try again."
            }
        }
    }

    private fun handleCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .removePrefix("hey idris ")
            .removePrefix("idris ")

        when {
            command.contains("flashlight") || command.contains("torch") -> {
                when {
                    command.contains("off") || command.contains("disable") -> setTorch(false)
                    command.contains("on") || command.contains("enable") || command.contains("turn") -> setTorch(true)
                    else -> setTorch(!torchOn)
                }
            }
            command.contains("battery") -> reportBattery()
            command.contains("wifi settings") || command.contains("wi fi settings") -> openSystemPage(Intent(SettingsAction.WIFI))
            command.contains("bluetooth settings") -> openSystemPage(Intent(SettingsAction.BLUETOOTH))
            command.contains("settings") -> openSettings()
            command.contains("tiktok") || command.contains("tik tok") -> openApp(
                listOf("com.zhiliaoapp.musically"), "TikTok"
            )
            command.contains("free fire") -> openApp(
                listOf("com.dts.freefireth", "com.dts.freefiremax"), "Free Fire"
            )
            else -> {
                voiceStatus.text = "I don't know that command yet."
                speak("I don't know that command yet. Try one of the examples on screen.")
            }
        }
    }

    private object SettingsAction {
        const val WIFI = "android.settings.WIFI_SETTINGS"
        const val BLUETOOTH = "android.settings.BLUETOOTH_SETTINGS"
    }

    private fun openSettings() = openSystemPage(Intent(android.provider.Settings.ACTION_SETTINGS))

    private fun openSystemPage(intent: Intent) {
        try {
            startActivity(intent)
            voiceStatus.text = "Opening settings."
            speak("Opening settings.")
        } catch (_: Exception) {
            voiceStatus.text = "That settings page is not available."
        }
    }

    private fun openApp(packageNames: List<String>, displayName: String) {
        val launchIntent = packageNames.firstNotNullOfOrNull { packageName ->
            packageManager.getLaunchIntentForPackage(packageName)
        }
        if (launchIntent == null) {
            voiceStatus.text = "$displayName is not installed."
            speak("$displayName is not installed.")
            return
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
        voiceStatus.text = "Opening $displayName."
        speak("Opening $displayName.")
    }

    private fun findTorchCamera(): String? {
        return try {
            cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: CameraAccessException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun requestTorchToggle() {
        val desired = !torchOn
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingTorchState = desired
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
            return
        }
        setTorch(desired)
    }

    private fun setTorch(enabled: Boolean) {
        if (torchCameraId == null) {
            voiceStatus.text = "This phone does not report an available flashlight."
            speak("The flashlight is not available.")
            return
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingTorchState = enabled
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
            return
        }
        try {
            cameraManager.setTorchMode(torchCameraId!!, enabled)
            torchOn = enabled
            updateTorchButton()
            voiceStatus.text = if (enabled) "Flashlight is ON." else "Flashlight is OFF."
            speak(if (enabled) "Flashlight on." else "Flashlight off.")
        } catch (_: CameraAccessException) {
            voiceStatus.text = "The camera is busy. Try again in a moment."
            speak("The flashlight could not be changed.")
        } catch (_: SecurityException) {
            voiceStatus.text = "Camera permission is required for the flashlight."
        } catch (_: IllegalArgumentException) {
            voiceStatus.text = "The flashlight is unavailable right now."
        }
    }

    private fun updateTorchButton() {
        if (::torchButton.isInitialized) {
            torchButton.text = if (torchOn) "Turn flashlight OFF" else "Turn flashlight ON"
        }
    }

    private fun reportBattery() {
        val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val message = if (percent >= 0) "Your battery is at $percent percent." else "I couldn't read the battery level."
        voiceStatus.text = message
        speak(message)
    }

    private fun speak(message: String) {
        if (speechReady) speaker.speak(message, TextToSpeech.QUEUE_FLUSH, null, "idris-voice")
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_MIC -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) launchSpeechRecognizer()
                else voiceStatus.text = "Microphone permission was not granted."
            }
            REQUEST_CAMERA -> {
                val desired = pendingTorchState
                pendingTorchState = null
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && desired != null) {
                    setTorch(desired)
                } else {
                    voiceStatus.text = "Camera permission is needed to control the flashlight."
                }
            }
        }
    }

    override fun onDestroy() {
        if (::speaker.isInitialized) {
            speaker.stop()
            speaker.shutdown()
        }
        super.onDestroy()
    }
}
