package com.idlabs.idrisvoice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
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

/** Android host for the existing IDRIS AI STUDIO web product. */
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
                }
            }
        }
        root.addView(webView, FrameLayout.LayoutParams(-1, -1))

        val mic = TextView(this).apply {
            text = "🎙  TALK TO IDRIS"
            textSize = 12f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(91, 78, 218))
                cornerRadius = dp(24).toFloat()
            }
            elevation = dp(8).toFloat()
            setOnClickListener { requestVoiceCommand() }
        }
        val micParams = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END)
            .apply { setMargins(0, 0, dp(18), dp(24)) }
        root.addView(mic, micParams)
        setContentView(root)
        webView.loadUrl(STUDIO_URL)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    inner class StudioBridge {
        @JavascriptInterface
        fun openApp(app: String): String {
            val packages = when (app.lowercase(Locale.ROOT)) {
                "tiktok" -> listOf("com.zhiliaoapp.musically")
                "freefire" -> listOf("com.dts.freefireth", "com.dts.freefiremax")
                else -> return "That app is not on the approved command list."
            }
            val launch = packages.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
                ?: return "That app is not installed."
            runOnUiThread { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(launch) }
            return "Opening $app."
        }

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

    private fun requestVoiceCommand() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        } else launchRecognizer()
    }

    private fun launchRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to IDRIS AI STUDIO")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { startActivityForResult(intent, REQUEST_SPEECH) }
        catch (_: Exception) { Toast.makeText(this, "Speech recognition is unavailable.", Toast.LENGTH_LONG).show() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SPEECH && resultCode == RESULT_OK) {
            val phrase = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            handleVoiceCommand(phrase)
        }
    }

    private fun handleVoiceCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim().removePrefix("hey idris ").removePrefix("idris ")
        val bridge = StudioBridge()
        when {
            command.contains("tiktok") || command.contains("tik tok") -> toastResult(bridge.openApp("tiktok"))
            command.contains("free fire") -> toastResult(bridge.openApp("freefire"))
            command.contains("flashlight") || command.contains("torch") ->
                toastResult(bridge.setFlashlight(!(command.contains("off") || command.contains("disable"))))
            command.contains("battery") -> {
                val level = bridge.batteryPercent()
                toastResult(if (level >= 0) "Battery is at $level percent." else "Battery level unavailable.")
            }
            command.contains("wifi settings") -> toastResult(bridge.openPhoneSettings("wifi"))
            command.contains("bluetooth settings") -> toastResult(bridge.openPhoneSettings("bluetooth"))
            command.contains("settings") -> toastResult(bridge.openPhoneSettings("general"))
            else -> {
                webView.evaluateJavascript(
                    "window.dispatchEvent(new CustomEvent('idris-native-voice',{detail:{text:${JSONObject.quote(raw)}}}));",
                    null
                )
                Toast.makeText(this, "Your request was passed to IDRIS AI STUDIO.", Toast.LENGTH_LONG).show()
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
