package com.idlabs.idrisvoice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer as AndroidSpeechRecognizer
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opt-in, on-device "Hi Idris" detector.
 * A real application-overlay window is shown after the keyword is heard. This avoids
 * relying on Android allowing a background Service to launch an Activity.
 */
class IdrisWakeWordService : Service() {
    @Volatile private var active = false
    @Volatile private var screenOn = true
    @Volatile private var initializing = false
    @Volatile private var wakeRecognizer: AndroidSpeechRecognizer? = null
    private var wakeRestartPending = false
    private val wakeFired = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var receiverRegistered = false
    private var overlayRoot: LinearLayout? = null
    private var overlayStatus: TextView? = null
    private var commandRecognizer: AndroidSpeechRecognizer? = null
    private var windowManager: WindowManager? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    mainHandler.post { removeAssistantOverlay(resetWake = true) }
                    mainHandler.post {
                        releaseRecognizer()
                        updateNotification("Paused while your screen is off.")
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    beginListening()
                }
                ACTION_ASSISTANT_CLOSED -> {
                    wakeFired.set(false)
                    if (screenOn) beginListening()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        screenOn = getSystemService(PowerManager::class.java)?.isInteractive == true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(ACTION_ASSISTANT_CLOSED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                active = false
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_WAKE_ENABLED, false).apply()
                mainHandler.post { removeAssistantOverlay(resetWake = false) }
                mainHandler.post {
                    releaseRecognizer()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    active = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                active = true
                saveWakeStatus("Starting foreground microphone service…")
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Listening for “Hi Idris” on this phone."),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
                saveWakeStatus("Foreground service active; preparing the offline detector…")
                if (screenOn) beginListening() else updateNotification("Paused while your screen is off.")
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Use Android's installed speech-recognition provider for the wake phrase.
     * The old PocketSphinx keyphrase search was receiving audio/VAD callbacks but
     * never yielding a keyword hypothesis on the target device.
     *
     * Android SpeechRecognizer is session-based, not a true hardware hotword API:
     * we restart a short listening session after each result/error while the screen
     * is on and this foreground service is active.
     */
    private fun beginListening() {
        if (!active || !screenOn || wakeRecognizer != null || overlayRoot != null || wakeRestartPending) return
        mainHandler.post { startWakeRecognitionSession() }
    }

    private fun startWakeRecognitionSession() {
        if (!active || !screenOn || wakeRecognizer != null || overlayRoot != null) return
        if (!AndroidSpeechRecognizer.isRecognitionAvailable(this)) {
            saveWakeStatus("Android speech recognition is not available on this phone.")
            updateNotification("Speech recognition unavailable. Open IDRIS to check the phone's voice service.")
            return
        }
        try {
            val sr = AndroidSpeechRecognizer.createSpeechRecognizer(this)
            wakeRecognizer = sr
            sr.setRecognitionListener(object : android.speech.RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    saveWakeStatus("Listening for “Hi Idris” with Android speech recognition.")
                    updateNotification("Listening for “Hi Idris”.")
                }
                override fun onBeginningOfSpeech() {
                    saveWakeStatus("Speech detected. Recognising the words “Hi Idris”…")
                    updateNotification("Speech detected. Checking for “Hi Idris”…")
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    saveWakeStatus("Speech ended. Waiting for the recognition result…")
                }
                override fun onError(error: Int) {
                    val reason = when (error) {
                        AndroidSpeechRecognizer.ERROR_AUDIO -> "audio error"
                        AndroidSpeechRecognizer.ERROR_CLIENT -> "recogniser client stopped"
                        AndroidSpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "microphone permission missing"
                        AndroidSpeechRecognizer.ERROR_NETWORK -> "network error"
                        AndroidSpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network timeout"
                        AndroidSpeechRecognizer.ERROR_NO_MATCH -> "no words matched"
                        AndroidSpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "recogniser busy"
                        AndroidSpeechRecognizer.ERROR_SERVER -> "speech server error"
                        AndroidSpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no speech arrived"
                        else -> "recogniser error"
                    }
                    Log.w(TAG, "Wake speech session ended: $reason (code $error)")
                    saveWakeStatus("Speech session ended: $reason (code $error). Restarting.")
                    stopWakeRecognitionSession()
                    scheduleWakeRestart(if (error == AndroidSpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1800L else 700L)
                }
                override fun onResults(results: android.os.Bundle?) {
                    val phrases = results?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (phrases.isNotEmpty()) {
                        saveWakeStatus("Android heard: " + phrases.joinToString(" / "))
                        phrases.forEach { processWakeTranscript(it) }
                    } else {
                        saveWakeStatus("Android returned no transcript. Waiting for the next session.")
                    }
                    if (!wakeFired.get()) {
                        stopWakeRecognitionSession()
                        scheduleWakeRestart(350L)
                    }
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    val phrases = partialResults?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (phrases.isNotEmpty()) {
                        saveWakeStatus("Android partial result: " + phrases.joinToString(" / "))
                        phrases.forEach { processWakeTranscript(it) }
                    }
                }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            })
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            sr.startListening(request)
            saveWakeStatus("Starting Android speech recognition for “Hi Idris”…")
        } catch (error: Exception) {
            Log.e(TAG, "Could not start Android wake recognition", error)
            saveWakeStatus("Android speech recognition failed to start: ${error.javaClass.simpleName}: ${error.message ?: "no details"}")
            stopWakeRecognitionSession()
            scheduleWakeRestart(1800L)
        }
    }

    private fun processWakeTranscript(raw: String) {
        val heard = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (heard.isBlank()) return
        saveWakeStatus("Android heard: $heard")

        // Speech providers sometimes hear "Hi" as "high" and may spell Idris
        // phonetically. Check every alternative returned by the provider.
        val words = heard.split(" ").filter { it.isNotBlank() }
        val greeting = words.firstOrNull() in setOf("hi", "high", "hey")
        val name = words.drop(1).firstOrNull() in setOf("idris", "idress", "idريس", "address")
        val wakeMatch = greeting && name
        if (!wakeMatch || !wakeFired.compareAndSet(false, true)) return

        saveWakeStatus("Wake phrase matched: $heard. Opening assistant.")
        updateNotification("IDRIS heard “Hi Idris”. Opening assistant…")
        stopWakeRecognitionSession()
        mainHandler.post { showAssistantOverlay() }
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (!active || !screenOn || overlayRoot != null || wakeFired.get() || wakeRestartPending) return
        wakeRestartPending = true
        mainHandler.postDelayed({
            wakeRestartPending = false
            startWakeRecognitionSession()
        }, delayMs)
    }

    private fun stopWakeRecognitionSession() {
        val current = wakeRecognizer
        wakeRecognizer = null
        if (current != null) {
            try { current.cancel() } catch (_: Exception) {}
            try { current.destroy() } catch (_: Exception) {}
        }
    }

    private fun showAssistantOverlay() {
        if (!active || !screenOn) return
        if (!Settings.canDrawOverlays(this)) {
            updateNotification("IDRIS heard you. Tap this notification to open the assistant.")
            return
        }
        if (overlayRoot != null) {
            startCommandListening()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(16), dp(22), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.rgb(9, 11, 27))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.rgb(103, 92, 235))
            }
            elevation = dp(16).toFloat()
        }
        val heading = assistantText("IDRIS", 21f, Color.WHITE, true)
        val subtitle = assistantText("YOUR ASSISTANT", 10f, Color.rgb(158, 158, 194), false)
        val status = assistantText("I'M LISTENING", 13f, Color.WHITE, true)
        val mic = assistantText("🎙   TAP TO SPEAK", 15f, Color.WHITE, true).apply {
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(75, 67, 211))
                cornerRadius = dp(20).toFloat()
            }
            setOnClickListener { startCommandListening() }
        }
        val close = assistantText("CLOSE", 11f, Color.rgb(186, 180, 255), true).apply {
            setPadding(0, dp(12), 0, 0)
            setOnClickListener { removeAssistantOverlay(resetWake = true) }
        }
        root.addView(heading, LinearLayout.LayoutParams(-1, -2))
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        root.addView(mic, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER
            topMargin = dp(13)
            bottomMargin = dp(10)
        })
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(close, LinearLayout.LayoutParams(-1, -2))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(22)
        }

        try {
            windowManager?.addView(root, params)
            overlayRoot = root
            overlayStatus = status
            updateNotification("Assistant is open. Say a command or tap the microphone.")
            root.postDelayed({ startCommandListening() }, 450)
        } catch (error: Exception) {
            Log.e(TAG, "Could not show assistant overlay", error)
            updateNotification("IDRIS heard you. Tap this notification to open the assistant.")
        }
    }

    private fun assistantText(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /** Speech-to-text follows the phone's configured language/provider; offline-only en-NG
     * caused devices without that local language pack to reject every spoken command. */
    private fun startCommandListening() {
        if (overlayRoot == null || !active || !screenOn) return
        if (!AndroidSpeechRecognizer.isRecognitionAvailable(this)) {
            overlayStatus?.text = "VOICE RECOGNITION IS NOT AVAILABLE"
            return
        }
        stopCommandRecognizer()
        try {
            val sr = AndroidSpeechRecognizer.createSpeechRecognizer(this)
            commandRecognizer = sr
            sr.setRecognitionListener(object : android.speech.RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    overlayStatus?.text = "I'M LISTENING"
                }
                override fun onBeginningOfSpeech() {
                    overlayStatus?.text = "I HEAR YOU..."
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    overlayStatus?.text = "WORKING ON IT..."
                }
                override fun onError(error: Int) {
                    overlayStatus?.text = when (error) {
                        AndroidSpeechRecognizer.ERROR_NO_MATCH -> "I DIDN'T CATCH THAT. TAP THE MIC."
                        AndroidSpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEAK AFTER THE LISTENING MESSAGE."
                        AndroidSpeechRecognizer.ERROR_NETWORK,
                        AndroidSpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "SPEECH SERVICE NEEDS A CONNECTION."
                        else -> "VOICE INPUT STOPPED. TAP THE MIC."
                    }
                    stopCommandRecognizer()
                }
                override fun onResults(results: android.os.Bundle?) {
                    val phrase = results?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    stopCommandRecognizer()
                    if (phrase.isNotBlank()) handleAssistantCommand(phrase)
                    else overlayStatus?.text = "I DIDN'T CATCH THAT. TAP THE MIC."
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    val phrase = partialResults?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!phrase.isNullOrBlank()) overlayStatus?.text = phrase.uppercase(Locale.ROOT)
                }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            })
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            sr.startListening(request)
        } catch (error: Exception) {
            Log.e(TAG, "Could not start command speech recognition", error)
            overlayStatus?.text = "COULDN'T START VOICE INPUT. TAP THE MIC."
            stopCommandRecognizer()
        }
    }

    private fun stopCommandRecognizer() {
        val current = commandRecognizer
        commandRecognizer = null
        if (current != null) {
            try { current.cancel() } catch (_: Exception) {}
            try { current.destroy() } catch (_: Exception) {}
        }
    }

    private fun handleAssistantCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .removePrefix("hi idris ")
            .removePrefix("idris ")

        when {
            command.contains("battery") -> {
                val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
                overlayStatus?.text = if (percent >= 0) "BATTERY IS AT $percent PERCENT" else "BATTERY UNAVAILABLE"
                updateNotification(overlayStatus?.text?.toString() ?: "Battery checked.")
            }
            command.startsWith("open ") || command.startsWith("launch ") || command.startsWith("start ") -> {
                val wanted = command.removePrefix("open ").removePrefix("launch ").removePrefix("start ").trim()
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val matches = packageManager.queryIntentActivities(launcher, 0)
                val chosen = matches.firstOrNull {
                    it.loadLabel(packageManager).toString().lowercase(Locale.ROOT).trim() == wanted
                } ?: matches.firstOrNull {
                    it.loadLabel(packageManager).toString().lowercase(Locale.ROOT).contains(wanted)
                }
                if (chosen == null) {
                    overlayStatus?.text = "I COULDN'T FIND $wanted"
                } else {
                    try {
                        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(chosen.activityInfo.packageName, chosen.activityInfo.name)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launch)
                        mainHandler.postDelayed({ removeAssistantOverlay(resetWake = true) }, 700)
                    } catch (_: Exception) {
                        overlayStatus?.text = "ANDROID COULDN'T OPEN $wanted"
                    }
                }
            }
            command.contains("wifi") -> openExternal(Intent(Settings.ACTION_WIFI_SETTINGS))
            command.contains("bluetooth") -> openExternal(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            command.contains("settings") -> openExternal(Intent(Settings.ACTION_SETTINGS))
            command.contains("flashlight") || command.contains("torch") || command.startsWith("call ") ||
                command.startsWith("phone ") -> {
                val next = Intent(this, AssistActivity::class.java)
                    .putExtra(AssistActivity.EXTRA_COMMAND, raw)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                try {
                    startActivity(next)
                    mainHandler.postDelayed({ removeAssistantOverlay(resetWake = false) }, 500)
                } catch (_: Exception) {
                    overlayStatus?.text = "OPEN IDRIS TO COMPLETE THAT COMMAND."
                }
            }
            else -> {
                val next = Intent(this, MainActivity::class.java)
                    .putExtra(EXTRA_ASSIST_TEXT, raw)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                try {
                    startActivity(next)
                    mainHandler.postDelayed({ removeAssistantOverlay(resetWake = true) }, 700)
                } catch (_: Exception) {
                    overlayStatus?.text = "OPEN IDRIS AI STUDIO TO CONTINUE."
                }
            }
        }
    }

    private fun openExternal(intent: Intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            mainHandler.postDelayed({ removeAssistantOverlay(resetWake = true) }, 700)
        } catch (_: Exception) {
            overlayStatus?.text = "ANDROID COULDN'T OPEN THAT SCREEN."
        }
    }

    private fun removeAssistantOverlay(resetWake: Boolean) {
        stopCommandRecognizer()
        val current = overlayRoot
        overlayRoot = null
        overlayStatus = null
        if (current != null) {
            try { windowManager?.removeView(current) } catch (_: Exception) {}
        }
        if (resetWake) {
            wakeFired.set(false)
            if (active && screenOn) {
                updateNotification("Listening for “Hi Idris” — on-device.")
                mainHandler.postDelayed({ beginListening() }, 300)
            }
        }
    }

    private fun releaseRecognizer() {
        stopWakeRecognitionSession()
        wakeRestartPending = false
    }

    private fun saveWakeStatus(message: String) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putString("wake_status", message)
            .putLong("wake_status_time", System.currentTimeMillis())
            .apply()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "IDRIS Wake Word", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Visible status while the optional Hi Idris microphone is active."
                setShowBadge(false)
            }
        )
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = Intent(this, IdrisWakeWordService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 2, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openPending = PendingIntent.getActivity(
            this, 3, Intent(this, AssistActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("IDRIS voice wake is active")
            .setContentText(message)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Turn off", stopPending).build())
            .build()
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        active = false
        stopCommandRecognizer()
        val current = overlayRoot
        overlayRoot = null
        overlayStatus = null
        if (current != null) {
            try { windowManager?.removeView(current) } catch (_: Exception) {}
        }
        if (receiverRegistered) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        mainHandler.post { releaseRecognizer() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.idlabs.idrisvoice.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.idlabs.idrisvoice.action.STOP_WAKE_WORD"
        const val ACTION_ASSISTANT_CLOSED = "com.idlabs.idrisvoice.action.ASSISTANT_CLOSED"
        const val EXTRA_ASSIST_TEXT = "com.idlabs.idrisvoice.ASSIST_TEXT"
        private const val TAG = "IdrisWakeWord"
        private const val CHANNEL_ID = "idris_wake_word"
        private const val NOTIFICATION_ID = 6421
        private const val PREFS_NAME = "idris_voice"
        private const val PREF_WAKE_ENABLED = "wake_enabled"
    }
}