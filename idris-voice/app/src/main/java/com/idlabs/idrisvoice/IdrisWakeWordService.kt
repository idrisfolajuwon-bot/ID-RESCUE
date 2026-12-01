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
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import edu.cmu.pocketsphinx.Hypothesis
import edu.cmu.pocketsphinx.RecognitionListener
import edu.cmu.pocketsphinx.SpeechRecognizer
import edu.cmu.pocketsphinx.SpeechRecognizerSetup
import java.io.File
import java.io.FileOutputStream
import java.io.FileWriter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Opt-in, on-device "Hey Idris" detector.
 *
 * The foreground service is started only from the visible IDRIS app after the user
 * grants microphone permission. It pauses recognition while the display is off.
 * Audio is processed locally by PocketSphinx and is not saved or uploaded.
 */
class IdrisWakeWordService : Service(), RecognitionListener {
    @Volatile private var active = false
    @Volatile private var screenOn = true
    @Volatile private var initializing = false
    @Volatile private var recognizer: SpeechRecognizer? = null
    private val wakeFired = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor()
    private var receiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    worker.execute {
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
                worker.execute {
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
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Listening for “Hey Idris” on this phone."),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
                if (screenOn) beginListening() else updateNotification("Paused while your screen is off.")
            }
        }
        return START_NOT_STICKY
    }

    private fun beginListening() {
        if (!active || !screenOn || initializing || recognizer != null) return
        initializing = true
        worker.execute {
            try {
                val modelRoot = prepareModelFiles()
                if (!active || !screenOn) return@execute

                val engine = SpeechRecognizerSetup.defaultSetup()
                    .setAcousticModel(File(modelRoot, "en-us-ptm"))
                    .setDictionary(File(modelRoot, "cmudict-en-us.dict"))
                    .recognizer
                engine.addKeyphraseSearch(SEARCH_NAME, WAKE_PHRASE)
                engine.addListener(this)
                if (!active || !screenOn) {
                    engine.removeListener(this)
                    engine.shutdown()
                    return@execute
                }
                recognizer = engine
                engine.startListening(SEARCH_NAME)
                updateNotification("Listening for “Hey Idris” — on-device.")
            } catch (error: Exception) {
                Log.e(TAG, "Could not start the local wake-word engine", error)
                active = false
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_WAKE_ENABLED, false).apply()
                updateNotification("Wake detection could not start. Open IDRIS to try again.")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } finally {
                initializing = false
            }
        }
    }

    /**
     * Copies bundled model assets once into app-private storage. No external-storage
     * permission is needed. The user-defined keyword pronunciation is added locally.
     */
    private fun prepareModelFiles(): File {
        val root = File(filesDir, "idris-pocketsphinx")
        val dictionary = File(root, "cmudict-en-us.dict")
        val acousticModel = File(root, "en-us-ptm/mdef")
        if (!dictionary.exists() || dictionary.length() == 0L || !acousticModel.exists() || acousticModel.length() == 0L) {
            copyAssetTree("pocketsphinx", root)
        }
        if (!dictionary.exists() || !acousticModel.exists()) {
            throw IllegalStateException("The offline speech model is missing from the app.")
        }
        val existing = dictionary.readText()
        val idrisEntry = Regex("(?m)^IDRIS\\s+.*$")
        val corrected = if (idrisEntry.containsMatchIn(existing)) {
            idrisEntry.replace(existing, "IDRIS IH D R IH S")
        } else {
            existing.trimEnd() + "\nIDRIS IH D R IH S\n"
        }
        if (corrected != existing) dictionary.writeText(corrected)
        return root
    }

    private fun copyAssetTree(assetPath: String, destination: File) {
        val children = assets.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            destination.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                FileOutputStream(destination).use { output -> input.copyTo(output) }
            }
            return
        }
        destination.mkdirs()
        children.forEach { child -> copyAssetTree("$assetPath/$child", File(destination, child)) }
    }

    override fun onPartialResult(hypothesis: Hypothesis?) {
        val heard = hypothesis?.hypstr?.lowercase(Locale.ROOT) ?: return
        if (!heard.contains(WAKE_PHRASE) || !wakeFired.compareAndSet(false, true)) return

        worker.execute {
            releaseRecognizer()
            if (!active) return@execute
            updateNotification("IDRIS heard you. Opening your assistant…")
            val assistant = Intent(this, AssistActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            try {
                startActivity(assistant)
            } catch (error: Exception) {
                Log.w(TAG, "Assistant panel could not be opened automatically", error)
            }
            updateNotification("IDRIS heard you. Tap this notification to speak.")
        }
    }

    override fun onBeginningOfSpeech() {}
    override fun onEndOfSpeech() {}
    override fun onResult(hypothesis: Hypothesis?) {}
    override fun onTimeout() {}

    override fun onError(error: Exception) {
        Log.e(TAG, "Wake-word recognition stopped", error)
        worker.execute {
            releaseRecognizer()
            if (active && screenOn) {
                active = false
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_WAKE_ENABLED, false).apply()
                updateNotification("Wake detection stopped. Open IDRIS to restart it.")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun releaseRecognizer() {
        val current = recognizer
        recognizer = null
        if (current != null) {
            try { current.removeListener(this) } catch (_: Exception) {}
            try { current.cancel() } catch (_: Exception) {}
            try { current.shutdown() } catch (_: Exception) {}
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "IDRIS Wake Word", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Visible status while the optional Hey Idris microphone is active."
                setShowBadge(false)
            }
        )
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = Intent(this, IdrisWakeWordService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 2, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val target = if (message.contains("heard you", ignoreCase = true) ||
            message.contains("tap this notification to speak", ignoreCase = true)
        ) AssistActivity::class.java else MainActivity::class.java
        val openIntent = PendingIntent.getActivity(
            this, 3, Intent(this, target),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("IDRIS voice wake is active")
            .setContentText(message)
            .setContentIntent(openIntent)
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
        if (receiverRegistered) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        try { worker.execute { releaseRecognizer() } } catch (_: Exception) {}
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.idlabs.idrisvoice.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.idlabs.idrisvoice.action.STOP_WAKE_WORD"
        const val ACTION_ASSISTANT_CLOSED = "com.idlabs.idrisvoice.action.ASSISTANT_CLOSED"
        private const val TAG = "IdrisWakeWord"
        private const val CHANNEL_ID = "idris_wake_word"
        private const val NOTIFICATION_ID = 6421
        private const val SEARCH_NAME = "IDRIS_WAKE"
        private const val WAKE_PHRASE = "hey idris"
        private const val PREFS_NAME = "idris_voice"
        private const val PREF_WAKE_ENABLED = "wake_enabled"
    }
}
