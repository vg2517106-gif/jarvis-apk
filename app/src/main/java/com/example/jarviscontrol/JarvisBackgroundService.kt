package com.example.jarviscontrol

import android.app.*
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class JarvisBackgroundService : Service(), TextToSpeech.OnInitListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isListening = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(1, buildNotification("J.A.R.V.I.S. Active — 'Jarvis' bolkar command dein"))
        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()
        startListeningLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts")
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }

            override fun onError(error: Int) {
                isListening = false
                handler.postDelayed({ startListeningLoop() }, 800)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.lowercase() ?: ""
                if (spoken.contains("jarvis") || spoken.contains("जार्विस")) {
                    val cleanCmd = spoken.replace("jarvis", "").replace("जार्विस", "").trim()
                    handleCommand(cleanCmd)
                }
                handler.postDelayed({ startListeningLoop() }, 600)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListeningLoop() {
        if (isListening) return
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            isListening = true
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            isListening = false
            handler.postDelayed({ startListeningLoop() }, 1500)
        }
    }

    private fun handleCommand(cmd: String) {
        if (cmd.isEmpty()) {
            speak("Ji sir, bataiye?")
            return
        }

        when {
            cmd.contains("unlock") || cmd.contains("screen kholo") || cmd.contains("tab kholo") -> {
                wakeAndUnlock()
                speak("Tab unlock kar diya hai.")
            }
            cmd.contains("lock") || cmd.contains("screen band") -> {
                speak("Tab lock kar raha hoon.")
                handler.postDelayed({
                    val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                    val admin = ComponentName(this, JarvisDeviceAdmin::class.java)
                    if (dpm.isAdminActive(admin)) dpm.lockNow()
                }, 1000)
            }
            cmd.contains("youtube") -> {
                wakeAndUnlock()
                speak("YouTube khol raha hoon.")
                openApp("com.google.android.youtube")
            }
            cmd.contains("whatsapp") -> {
                wakeAndUnlock()
                speak("WhatsApp khol raha hoon.")
                openApp("com.whatsapp")
            }
            cmd.contains("chrome") || cmd.contains("browser") -> {
                wakeAndUnlock()
                speak("Chrome khol raha hoon.")
                openApp("com.android.chrome")
            }
            cmd.contains("camera") -> {
                wakeAndUnlock()
                speak("Camera chalu kar raha hoon.")
                openApp("com.sec.android.app.camera")
            }
            cmd.contains("home") -> {
                JarvisAccessibilityService.instance?.goHome()
            }
            cmd.contains("back") || cmd.contains("peeche") -> {
                JarvisAccessibilityService.instance?.goBack()
            }
            else -> {
                askGemini(cmd)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeAndUnlock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "Jarvis::WakeLock"
        )
        wakeLock.acquire(4000)
        handler.postDelayed({
            JarvisAccessibilityService.instance?.swipeUpToUnlock()
        }, 600)
    }

    private fun openApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent != null) startActivity(intent)
    }

    private fun askGemini(prompt: String) {
        val prefs = getSharedPreferences("JarvisPrefs", Context.MODE_PRIVATE)
        val key = prefs.getString("gemini_api_key", "") ?: ""
        if (key.isEmpty()) {
            speak("Pehle app kholkar API key save karein.")
            return
        }

        thread {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true

                val body = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().apply {
                            put("text", "Tum J.A.R.V.I.S. ho. 2 line mein chhota aur smart Hindi jawab do: $prompt")
                        }))
                    }))
                }

                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val response = conn.inputStream.bufferedReader().readText()
                val json = JSONObject(response)
                val reply = json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .replace("*", "")

                handler.post { speak(reply) }
            } catch (e: Exception) {
                handler.post { speak("Internet ya API key check karein.") }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("jarvis_channel", "J.A.R.V.I.S. Voice Service", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, "jarvis_channel")
            .setContentTitle("J.A.R.V.I.S. Online")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
