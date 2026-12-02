package com.idlabs.idrisvoice

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Toast
import java.util.Locale
import org.json.JSONObject

/** Native Android host for the existing IDRIS AI STUDIO web product. */
class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var cameraManager: CameraManager
    private var torchCameraId: String? = null
    private var pendingTorch: Boolean? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var micDialog: Dialog? = null
    private var micStatus: TextView? = null
    private var wakeChip: TextView? = null

    companion object {
        private const val STUDIO_URL = "https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/"
        private const val STUDIO_HOST = "idrisfolajuwon-bot.github.io"
        private const val REQUEST_MIC = 4101
        private const val REQUEST_CAMERA = 4102
        private const val REQUEST_SPEECH = 4103
        private const val REQUEST_CONTACT = 4104
        private const val REQUEST_ASSISTANT_ROLE = 4105
        private const val REQUEST_WAKE_MIC = 4106
        private const val REQUEST_OVERLAY_PERMISSION = 4107
        private const val WAKE_PREFS = "idris_voice"
        private const val WAKE_ENABLED = "wake_enabled"
        private const val EXTRA_START_VOICE = "com.idlabs.idrisvoice.START_VOICE"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraManager = getSystemService(CAMERA_SERVICE) as CameraManager
        torchCameraId = findTorchCamera()

        val root = FrameLayout(this)
        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.settings.setSupportMultipleWindows(false)
        webView.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(StudioBridge(), "IDRIS_PHONE")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                return !(uri.scheme == "https" && uri.host == STUDIO_HOST &&
                    uri.path?.startsWith("/ID-RESCUE/studio") == true)
            }
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (url.startsWith(STUDIO_URL)) {
                    view.evaluateJavascript("window.IDRIS_PHONE_READY=true;", null)
                    val assistantText = intent.getStringExtra("com.idlabs.idrisvoice.ASSIST_TEXT")
                    if (!assistantText.isNullOrBlank()) {
                        view.evaluateJavascript(
                            "window.dispatchEvent(new CustomEvent('idris-native-voice',{detail:{text:${JSONObject.quote(assistantText)}}}));",
                            null
                        )
                        intent.removeExtra("com.idlabs.idrisvoice.ASSIST_TEXT")
                    }
                }
            }
        }
        root.addView(webView, FrameLayout.LayoutParams(-1, -1))

        val assistant = actionChip("SET AS DEFAULT ASSISTANT") {
            requestAssistantRole()
        }
        root.addView(assistant, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            setMargins(dp(14), dp(18), dp(14), 0)
        })

        wakeChip = actionChip(wakeButtonLabel()) { toggleWakeWord() }
        root.addView(wakeChip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            setMargins(dp(14), dp(18), dp(14), 0)
        })

        val mic = actionChip("🎙  TALK TO IDRIS") { requestVoiceCommand() }
        root.addView(mic, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(18), dp(24))
        })
        setContentView(root)
        webView.loadUrl(STUDIO_URL)

        if (intent.getBooleanExtra(EXTRA_START_VOICE, false) || intent.action == Intent.ACTION_ASSIST) {
            root.postDelayed({ requestVoiceCommand() }, 700)
            intent.removeExtra(EXTRA_START_VOICE)
        }
    }

    override fun onResume() {
        super.onResume()
        wakeChip?.text = wakeButtonLabel()
        if (wakeEnabled()) {
            val status = getSharedPreferences(WAKE_PREFS, MODE_PRIVATE)
                .getString("wake_status", "Waiting for the wake service to report its status.")
            if (!status.isNullOrBlank()) toastResult("Hey Idris status: $status")
        }
    }

    private fun wakeEnabled(): Boolean =
        getSharedPreferences(WAKE_PREFS, MODE_PRIVATE).getBoolean(WAKE_ENABLED, false)

    private fun wakeButtonLabel(): String =
        if (wakeEnabled()) "HEY IDRIS: ON" else "HEY IDRIS: OFF"

    private fun toggleWakeWord() {
        if (wakeEnabled()) {
            getSharedPreferences(WAKE_PREFS, MODE_PRIVATE).edit().putBoolean(WAKE_ENABLED, false).apply()
            stopService(Intent(this, IdrisWakeWordService::class.java))
            wakeChip?.text = wakeButtonLabel()
            toastResult("Hey Idris is off. The microphone has stopped.")
            return
        }

        if (!android.provider.Settings.canDrawOverlays(this)) {
            toastResult("Allow IDRIS to display its small assistant panel over other apps, then return here.")
            val settingsIntent = Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(settingsIntent, REQUEST_OVERLAY_PERMISSION)
            return
        }
        requestWakePermissions()
    }

    private fun requestWakePermissions() {
        val missing = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isEmpty()) enableWakeWord()
        else requestPermissions(missing.toTypedArray(), REQUEST_WAKE_MIC)
    }

    private fun enableWakeWord() {
        val serviceIntent = Intent(this, IdrisWakeWordService::class.java)
            .setAction(IdrisWakeWordService.ACTION_START)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            getSharedPreferences(WAKE_PREFS, MODE_PRIVATE).edit().putBoolean(WAKE_ENABLED, true).apply()
            wakeChip?.text = wakeButtonLabel()
            toastResult("Starting Hey Idris. I will confirm when the offline listener is ready.")
        } catch (_: Exception) {
            getSharedPreferences(WAKE_PREFS, MODE_PRIVATE).edit().putBoolean(WAKE_ENABLED, false).apply()
            wakeChip?.text = wakeButtonLabel()
            toastResult("IDRIS could not start wake listening. Please open the app and try again.")
        }
    }

    private fun actionChip(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 11f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(11), dp(14), dp(11))
        background = GradientDrawable().apply {
            setColor(Color.rgb(65, 61, 160))
            cornerRadius = dp(22).toFloat()
        }
        elevation = dp(8).toFloat()
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun requestAssistantRole() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            toastResult("Android's default assistant role requires Android 10 or newer.")
            return
        }
        val roles = getSystemService(RoleManager::class.java)
        if (!roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            toastResult("This Android version does not offer a default assistant role.")
            return
        }
        if (roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            toastResult("IDRIS AI STUDIO is already your default assistant.")
            return
        }
        startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT), REQUEST_ASSISTANT_ROLE)
    }

    inner class StudioBridge {
        @JavascriptInterface
        fun openApp(app: String): String = openInstalledApp(app)

        @JavascriptInterface
        fun setFlashlight(enabled: Boolean): String {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                pendingTorch = enabled
                runOnUiThread { requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA) }
                return "Camera permission is needed for the flashlight."
            }
            return applyTorch(enabled)
        }

        @JavascriptInterface
        fun batteryPercent(): Int {
            val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            return if (level >= 0 && scale > 0) level * 100 / scale else -1
        }

        @JavascriptInterface
        fun openPhoneSettings(page: String): String {
            val action = when (page.lowercase(Locale.ROOT)) {
                "wifi" -> android.provider.Settings.ACTION_WIFI_SETTINGS
                "bluetooth" -> android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
                else -> android.provider.Settings.ACTION_SETTINGS
            }
            runOnUiThread { startActivity(Intent(action)) }
            return "Opening phone settings."
        }
    }

    private fun openInstalledApp(spokenName: String): String {
        val wanted = spokenName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        if (wanted.isBlank()) return "Please say the app name."
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(launcher, 0)
        val chosen = matches.mapNotNull { info ->
            val label = info.loadLabel(packageManager)?.toString() ?: return@mapNotNull null
            val normalized = label.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            Triple(info, label, normalized)
        }.firstOrNull { it.third == wanted }
            ?: matches.mapNotNull { info ->
                val label = info.loadLabel(packageManager)?.toString() ?: return@mapNotNull null
                val normalized = label.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
                Triple(info, label, normalized)
            }.firstOrNull { it.third.contains(wanted) || wanted.contains(it.third) }
            ?: return "I couldn't find an installed app called $spokenName."
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(chosen.first.activityInfo.packageName, chosen.first.activityInfo.name)
        return try {
            startActivity(launch)
            "Opening ${chosen.second}."
        } catch (_: Exception) {
            "Android couldn't open ${chosen.second}."
        }
    }

    private fun requestVoiceCommand() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        } else launchRecognizer()
    }

    /**
     * IDRIS owns the visible microphone experience. Android's installed speech
     * recognition provider may still perform speech-to-text behind this UI.
     */
    private fun launchRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toastResult("Speech recognition is unavailable on this phone.")
            return
        }
        showIdrisMicrophone()
        startIdrisListening()
    }

    private fun showIdrisMicrophone() {
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(30), dp(28), dp(26))
            background = GradientDrawable().apply {
                setColor(Color.rgb(10, 12, 28))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.rgb(91, 82, 220))
            }
        }
        val heading = TextView(this).apply {
            text = "IDRIS"
            textSize = 25f
            letterSpacing = 0.18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "YOUR VOICE ASSISTANT"
            textSize = 10f
            letterSpacing = 0.16f
            setTextColor(Color.rgb(151, 151, 190))
            gravity = Gravity.CENTER
        }
        val mic = TextView(this).apply {
            text = "🎙"
            textSize = 42f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(77, 66, 205))
                setStroke(dp(3), Color.rgb(132, 122, 255))
            }
            elevation = dp(8).toFloat()
            setOnClickListener { startIdrisListening() }
        }
        val status = TextView(this).apply {
            text = "IDRIS IS STARTING..."
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        micStatus = status
        val hint = TextView(this).apply {
            text = "Speak naturally. Your phone's speech service converts your voice to text."
            textSize = 11f
            setTextColor(Color.rgb(160, 164, 184))
            gravity = Gravity.CENTER
        }
        val close = TextView(this).apply {
            text = "CANCEL"
            textSize = 12f
            setTextColor(Color.rgb(190, 185, 255))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
            setOnClickListener { stopIdrisListening(); dialog.dismiss() }
        }
        panel.addView(heading, LinearLayout.LayoutParams(-1, -2))
        panel.addView(subtitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        panel.addView(mic, LinearLayout.LayoutParams(dp(116), dp(116)).apply {
            gravity = Gravity.CENTER
            topMargin = dp(28)
            bottomMargin = dp(22)
        })
        panel.addView(status, LinearLayout.LayoutParams(-1, -2))
        panel.addView(hint, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
        })
        panel.addView(close, LinearLayout.LayoutParams(-1, -2))
        dialog.setContentView(panel)
        dialog.setCancelable(false)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setDimAmount(0.72f)
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.90f).toInt(), -2)
        micDialog = dialog
    }

    private fun startIdrisListening() {
        stopIdrisRecognizerOnly()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                micStatus?.text = "I'M LISTENING"
            }
            override fun onBeginningOfSpeech() {
                micStatus?.text = "I HEAR YOU..."
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                micStatus?.text = "PROCESSING YOUR WORDS..."
            }
            override fun onError(error: Int) {
                micStatus?.text = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "I DIDN'T CATCH THAT. TAP THE MIC TO TRY AGAIN."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I'M STILL HERE. TAP THE MIC TO TRY AGAIN."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "NETWORK ISSUE. CHECK YOUR CONNECTION AND TRY AGAIN."
                    else -> "VOICE INPUT STOPPED. TAP THE MIC TO TRY AGAIN."
                }
                speechRecognizer?.destroy()
                speechRecognizer = null
            }
            override fun onResults(results: Bundle?) {
                val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                stopIdrisListening()
                if (phrase.isNotBlank()) handleVoiceCommand(phrase)
                else toastResult("IDRIS did not receive a clear voice command.")
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!partial.isNullOrBlank()) micStatus?.text = partial.uppercase(Locale.ROOT)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        try {
            recognizer.startListening(request)
        } catch (_: Exception) {
            micStatus?.text = "COULDN'T START THE MICROPHONE. TAP TO RETRY."
        }
    }

    private fun stopIdrisRecognizerOnly() {
        try { speechRecognizer?.cancel() } catch (_: Exception) {}
        try { speechRecognizer?.destroy() } catch (_: Exception) {}
        speechRecognizer = null
    }

    private fun stopIdrisListening() {
        stopIdrisRecognizerOnly()
        micDialog?.dismiss()
        micDialog = null
        micStatus = null
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_OVERLAY_PERMISSION -> {
                if (android.provider.Settings.canDrawOverlays(this)) requestWakePermissions()
                else toastResult("The assistant panel permission was not enabled.")
            }
            REQUEST_CONTACT -> if (resultCode == RESULT_OK && data?.data != null) dialSelectedContact(data.data!!)
            REQUEST_ASSISTANT_ROLE -> {
                val roles = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q)
                    getSystemService(RoleManager::class.java) else null
                toastResult(if (roles?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true)
                    "IDRIS AI STUDIO is now your default assistant. Say the assistant command or use your phone's assistant shortcut."
                else "IDRIS was not selected as the default assistant.")
            }
        }
    }

    private fun dialSelectedContact(uri: Uri) {
        var number: String? = null
        var displayName: String? = null
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        try {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor: Cursor ->
                if (cursor.moveToFirst()) {
                    number = cursor.getString(0)
                    displayName = cursor.getString(1)
                }
            }
        } catch (_: SecurityException) {
            toastResult("Android did not allow access to that selected contact.")
            return
        }
        if (number.isNullOrBlank()) {
            toastResult("No phone number was available for that contact.")
            return
        }
        val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
        try {
            startActivity(dial)
            toastResult("Review the number for ${displayName ?: "this contact"} and tap Call to confirm.")
        } catch (_: Exception) {
            toastResult("The phone dialler is unavailable.")
        }
    }

    private fun handleVoiceCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
            .removePrefix("hey idris ").removePrefix("idris ")
        when {
            command.startsWith("call ") || command.startsWith("phone ") -> {
                val requestedName = command.substringAfter(" ").trim()
                if (requestedName.isBlank()) {
                    toastResult("Say the contact name, then select the matching contact.")
                } else {
                    toastResult("Choose $requestedName from your contacts. Android will ask you to confirm the call.")
                    try {
                        startActivityForResult(Intent(Intent.ACTION_PICK,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI), REQUEST_CONTACT)
                    } catch (_: Exception) { toastResult("The contacts picker is unavailable.") }
                }
            }
            command.startsWith("open ") || command.startsWith("launch ") -> {
                val appName = command.removePrefix("open ").removePrefix("launch ").trim()
                toastResult(openInstalledApp(appName))
            }
            command.contains("flashlight") || command.contains("torch") ->
                toastResult(StudioBridge().setFlashlight(!(command.contains("off") || command.contains("disable"))))
            command.contains("battery") -> {
                val level = StudioBridge().batteryPercent()
                toastResult(if (level >= 0) "Battery is at $level percent." else "Battery level unavailable.")
            }
            command.contains("wifi settings") -> toastResult(StudioBridge().openPhoneSettings("wifi"))
            command.contains("bluetooth settings") -> toastResult(StudioBridge().openPhoneSettings("bluetooth"))
            command.contains("settings") -> toastResult(StudioBridge().openPhoneSettings("general"))
            else -> {
                webView.evaluateJavascript(
                    "window.dispatchEvent(new CustomEvent('idris-native-voice',{detail:{text:${JSONObject.quote(raw)}}}));",
                    null
                )
                toastResult("Your request was passed to IDRIS AI STUDIO.")
            }
        }
    }

    private fun toastResult(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun findTorchCamera(): String? = try {
        cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (_: Exception) { null }

    private fun applyTorch(enabled: Boolean): String {
        val id = torchCameraId ?: return "Flashlight unavailable."
        return try {
            cameraManager.setTorchMode(id, enabled)
            if (enabled) "Flashlight on." else "Flashlight off."
        } catch (_: Exception) { "Could not change the flashlight." }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_MIC -> if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) launchRecognizer()
            REQUEST_WAKE_MIC -> {
                val hasMic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val hasNotifications = android.os.Build.VERSION.SDK_INT < 33 ||
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (hasMic && hasNotifications) enableWakeWord()
                else toastResult("Microphone and notification permission are needed to enable Hey Idris.")
            }
            REQUEST_CAMERA -> {
                val desired = pendingTorch
                pendingTorch = null
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && desired != null)
                    toastResult(applyTorch(desired))
            }
        }
    }

    override fun onDestroy() {
        stopIdrisListening()
        webView.removeJavascriptInterface("IDRIS_PHONE")
        webView.destroy()
        super.onDestroy()
    }
}
