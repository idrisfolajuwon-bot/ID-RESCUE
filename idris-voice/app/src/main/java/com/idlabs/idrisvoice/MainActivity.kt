package com.idlabs.idrisvoice

import android.Manifest
import android.app.Activity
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
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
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

    companion object {
        private const val STUDIO_URL = "https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/"
        private const val STUDIO_HOST = "idrisfolajuwon-bot.github.io"
        private const val REQUEST_MIC = 4101
        private const val REQUEST_CAMERA = 4102
        private const val REQUEST_SPEECH = 4103
        private const val REQUEST_CONTACT = 4104
        private const val REQUEST_ASSISTANT_ROLE = 4105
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
                if (url.startsWith(STUDIO_URL)) view.evaluateJavascript("window.IDRIS_PHONE_READY=true;", null)
            }
        }
        root.addView(webView, FrameLayout.LayoutParams(-1, -1))

        val assistant = actionChip("SET AS DEFAULT ASSISTANT") {
            requestAssistantRole()
        }
        root.addView(assistant, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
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

    private fun launchRecognizer() {
        val speech = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to IDRIS AI STUDIO")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { startActivityForResult(speech, REQUEST_SPEECH) }
        catch (_: Exception) { toastResult("Speech recognition is unavailable on this phone.") }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_SPEECH -> if (resultCode == RESULT_OK) {
                val phrase = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
                handleVoiceCommand(phrase)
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
            REQUEST_CAMERA -> {
                val desired = pendingTorch
                pendingTorch = null
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && desired != null)
                    toastResult(applyTorch(desired))
            }
        }
    }

    override fun onDestroy() {
        webView.removeJavascriptInterface("IDRIS_PHONE")
        webView.destroy()
        super.onDestroy()
    }
}
