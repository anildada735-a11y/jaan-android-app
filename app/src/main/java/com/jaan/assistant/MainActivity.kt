package com.jaan.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentProviderOperation
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        const val CREATOR_BOSS_NAME = "Anil"
        const val GEMINI_API_STUDIO_URL = "https://aistudio.google.com/app/apikey"

        const val LICENSE_PRICE_INR = 399
        const val DAILY_FREE_TRIAL_SECONDS = 600L
        const val LICENSE_ACTIVATION_CODE = "JAAN399UNLIMITED"
        const val LICENSE_CONTACT_PHONE = "YOUR_MOBILE_NUMBER_HERE"

        var SCANNER_IMAGE_URL: String = ""
    }

    enum class AssistantMode {
        GIRLFRIEND, DOST, BHAI, MEDIUM, EMOTIONAL, JABRIS
    }

    enum class DetectedFeeling {
        SAD_OR_HURT, TIRED_OR_STRESSED, HAPPY_OR_EXCITED, ANGRY_OR_FRUSTRATED, CARING_NEUTRAL
    }

    private var currentMode = AssistantMode.EMOTIONAL
    private var shouldAutoSendWhatsApp = false
    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private lateinit var licenseStatusText: TextView
    private lateinit var scannerCard: LinearLayout
    private lateinit var paymentHistoryPanel: LinearLayout
    private lateinit var paymentHistoryText: TextView
    private lateinit var apiKeyInput: EditText
    private lateinit var licenseCodeInput: EditText
    private lateinit var logText: TextView

    private val prefs by lazy { getSharedPreferences("JaanPrefs", Context.MODE_PRIVATE) }
    private var isListening = false
    private var currentVoiceEnergy = 0.0

    private var mediaRecorder: MediaRecorder? = null
    private var isRecordingJabris = false
    private val jabrisRecordingFile by lazy {
        File(getExternalFilesDir(null) ?: filesDir, "jabris_voice_recording.m4a")
    }

    private val trialTickerHandler = Handler(Looper.getMainLooper())
    private val trialTickerRunnable = object : Runnable {
        override fun run() {
            if (isListening && !isLicenseActive()) {
                consumeTrialSeconds(1L)
                refreshLicenseBanner()
                if (!hasFreeTrialRemaining()) {
                    stopListeningForTrialExpired()
                    return
                }
            }
            trialTickerHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        resetTrialIfNewDay()

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 46, 36, 46)
        }

        val activeUserName = getActiveUserName()
        statusText = TextView(this).apply {
            text = "Jaan Ready | User: $activeUserName | Mode: ${currentMode.name}"
            textSize = 19f
        }

        licenseStatusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 8, 0, 10)
        }

        scannerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                openPaymentHistoryDirect()
            }
        }

        val scannerBox = TextView(this).apply {
            text = "[ SCANNER ]\nस्कैनर (क्लिक करते ही पेमेंट हिस्ट्री खुलेगी)"
            textSize = 16f
            setPadding(24, 36, 24, 36)
            setOnClickListener {
                openPaymentHistoryDirect()
            }
        }
        scannerCard.addView(scannerBox)

        paymentHistoryPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = LinearLayout.GONE
            setPadding(16, 16, 16, 16)
        }

        paymentHistoryText = TextView(this).apply {
            textSize = 14f
            text = getFormattedPaymentHistory()
        }

        val btnOpenUpiHistory = Button(this).apply {
            text = "Open UPI / Payment App History"
            textSize = 12f
            setOnClickListener {
                openPaymentAppIfInstalled()
            }
        }

        paymentHistoryPanel.addView(paymentHistoryText)
        paymentHistoryPanel.addView(btnOpenUpiHistory)

        val btnContactLicense = Button(this).apply {
            text = "Get ₹$LICENSE_PRICE_INR License (Call/Contact: $LICENSE_CONTACT_PHONE)"
            textSize = 12f
            setOnClickListener {
                contactForLicense()
            }
        }

        licenseCodeInput = EditText(this).apply {
            hint = "License Activation Code यहाँ डालें..."
            inputType = InputType.TYPE_CLASS_TEXT
        }

        val btnActivateLicense = Button(this).apply {
            text = "Activate ₹$LICENSE_PRICE_INR Unlimited License"
            textSize = 12f
            setOnClickListener {
                val enteredCode = licenseCodeInput.text.toString().trim()
                if (enteredCode.equals(LICENSE_ACTIVATION_CODE, ignoreCase = true)) {
                    recordPaymentHistoryEntry("₹$LICENSE_PRICE_INR License Activated (Unlimited)")
                    prefs.edit().putBoolean("license_unlocked", true).apply()
                    refreshLicenseBanner()
                    paymentHistoryText.text = getFormattedPaymentHistory()
                    logText.append("\n[License Activated: Unlimited Access]")
                    speak("बधाई हो! आपका ₹$LICENSE_PRICE_INR का लाइसेंस एक्टिवेट हो गया है। अब आप अनलिमिटेड बात कर सकते हैं।", DetectedFeeling.HAPPY_OR_EXCITED)
                } else {
                    speak("लाइसेंस कोड सही नहीं है। ₹$LICENSE_PRICE_INR के लाइसेंस के लिए दिए गए नंबर पर संपर्क करें।", DetectedFeeling.CARING_NEUTRAL)
                }
            }
        }

        val apiLabel = TextView(this).apply {
            text = "Google Gemini API Key:"
            textSize = 14f
            setPadding(0, 12, 0, 4)
        }

        apiKeyInput = EditText(this).apply {
            hint = "यहाँ Google Gemini API Key पेस्ट करें..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("gemini_api_key", "") ?: "")
        }

        val apiBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnGetApiKey = Button(this).apply {
            text = "Get Gemini API Key"
            textSize = 12f
            setOnClickListener {
                if (!checkAccessAllowed()) return@setOnClickListener
                speak("Google AI Studio का लिंक खोल रही हूँ, वहाँ से अपनी API Key बनाकर यहाँ पेस्ट कर दें।", DetectedFeeling.CARING_NEUTRAL)
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GEMINI_API_STUDIO_URL)))
            }
        }

        val btnSaveApiKey = Button(this).apply {
            text = "Save API Key"
            textSize = 12f
            setOnClickListener {
                val key = apiKeyInput.text.toString().trim()
                prefs.edit().putString("gemini_api_key", key).apply()
                if (key.isNotEmpty()) {
                    logText.append("\n[API Key Saved]")
                    speak("API Key सेव हो गई है।", DetectedFeeling.HAPPY_OR_EXCITED)
                } else {
                    speak("कृपया पहले API Key पेस्ट करें।", DetectedFeeling.CARING_NEUTRAL)
                }
            }
        }

        apiBtnRow.addView(btnGetApiKey)
        apiBtnRow.addView(btnSaveApiKey)

        val btnEnrollVoice = Button(this).apply {
            text = "1. Set Voice Profile"
            setOnClickListener {
                if (!checkAccessAllowed()) return@setOnClickListener
                enrollOwnerVoice()
            }
        }

        val btnAccessibility = Button(this).apply {
            text = "2. Enable Accessibility Control"
            setOnClickListener {
                if (!checkAccessAllowed()) return@setOnClickListener
                speak("एक्सेसिबिलिटी सेटिंग खोल रही हूँ।", DetectedFeeling.CARING_NEUTRAL)
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val btnStart = Button(this).apply {
            text = "3. Start Jaan Mic"
            setOnClickListener {
                if (checkAccessAllowed()) {
                    startContinuousListening()
                }
            }
        }

        val jabrisRecRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnRecordJabris = Button(this).apply {
            text = "Record Jabris Voice"
            textSize = 12f
            setOnClickListener {
                if (!checkAccessAllowed()) return@setOnClickListener
                toggleJabrisRecording()
            }
        }

        val btnPlayJabris = Button(this).apply {
            text = "Play Jabris Recording"
            textSize = 12f
            setOnClickListener {
                playJabrisRecording()
            }
        }

        jabrisRecRow.addView(btnRecordJabris)
        jabrisRecRow.addView(btnPlayJabris)

        val modeRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modeRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        AssistantMode.values().forEachIndexed { idx, mode ->
            val btn = Button(this).apply {
                text = mode.name
                textSize = 10.5f
                setOnClickListener {
                    if (!checkAccessAllowed()) return@setOnClickListener
                    currentMode = mode
                    refreshStatusText()
                    if (mode == AssistantMode.JABRIS) {
                        speak("सुन इंसान... मैं जैब्रिस हूँ। मेरी आवाज़ गहरी और डरावनी है।", DetectedFeeling.CARING_NEUTRAL)
                    } else {
                        speak("मोड बदलकर ${mode.name} कर दिया है।", DetectedFeeling.CARING_NEUTRAL)
                    }
                }
            }
            if (idx < 3) modeRow1.addView(btn) else modeRow2.addView(btn)
        }

        logText = TextView(this).apply {
            text = "Logs:\n"
            textSize = 14f
            setPadding(0, 20, 0, 0)
        }

        layout.addView(statusText)
        layout.addView(licenseStatusText)
        layout.addView(scannerCard)
        layout.addView(paymentHistoryPanel)
        layout.addView(btnContactLicense)
        layout.addView(licenseCodeInput)
        layout.addView(btnActivateLicense)
        layout.addView(apiLabel)
        layout.addView(apiKeyInput)
        layout.addView(apiBtnRow)
        layout.addView(btnEnrollVoice)
        layout.addView(btnAccessibility)
        layout.addView(btnStart)
        layout.addView(jabrisRecRow)
        layout.addView(modeRow1)
        layout.addView(modeRow2)
        layout.addView(logText)
        scrollView.addView(layout)
        setContentView(scrollView)

        refreshLicenseBanner()
        requestAllPermissions()
        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()
        trialTickerHandler.post(trialTickerRunnable)
    }

    @SuppressLint("MissingPermission")
    private fun toggleJabrisRecording() {
        if (!isRecordingJabris) {
            try {
                mediaRecorder = MediaRecorder().apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setOutputFile(jabrisRecordingFile.absolutePath)
                    prepare()
                    start()
                }
                isRecordingJabris = true
                logText.append("\n[Jabris Recording Started...]")
                speak("इंसान, जैब्रिस की आवाज़ रिकॉर्ड हो रही है। दोबारा दबाने पर रुक जाएगी।", DetectedFeeling.CARING_NEUTRAL)
            } catch (e: Exception) {
                logText.append("\n[Jabris Record Error]: ${e.message}")
            }
        } else {
            try {
                mediaRecorder?.stop()
                mediaRecorder?.release()
                mediaRecorder = null
                isRecordingJabris = false
                prefs.edit().putBoolean("jabris_recording_saved", true).apply()
                logText.append("\n[Jabris Recording Saved]: ${jabrisRecordingFile.name}")
                speak("इंसान, जैब्रिस की आवाज़ की रिकॉर्डिंग सेव हो गई है।", DetectedFeeling.CARING_NEUTRAL)
            } catch (e: Exception) {
                logText.append("\n[Jabris Stop Error]: ${e.message}")
            }
        }
    }

    private fun playJabrisRecording() {
        if (!jabrisRecordingFile.exists() || jabrisRecordingFile.length() == 0L) {
            speak("इंसान, अभी जैब्रिस की कोई रिकॉर्डिंग सेव नहीं है।", DetectedFeeling.CARING_NEUTRAL)
            return
        }
        try {
            val player = MediaPlayer().apply {
                setDataSource(jabrisRecordingFile.absolutePath)
                setOnCompletionListener { release() }
                prepare()
                start()
            }
            logText.append("\n[Playing Jabris Recording]")
        } catch (e: Exception) {
            logText.append("\n[Play Error]: ${e.message}")
        }
    }

    private fun openPaymentHistoryDirect() {
        paymentHistoryPanel.visibility = LinearLayout.VISIBLE
        paymentHistoryText.text = getFormattedPaymentHistory()
        paymentHistoryPanel.parent?.requestChildFocus(paymentHistoryPanel, paymentHistoryPanel)
        speak("पेमेंट हिस्ट्री खोल दी है।", DetectedFeeling.CARING_NEUTRAL)
    }

    private fun recordPaymentHistoryEntry(entry: String) {
        val timestamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale("hi", "IN")).format(Date())
        val existing = prefs.getString("payment_history_log", "") ?: ""
        val updated = "• [$timestamp] $entry\n$existing"
        prefs.edit().putString("payment_history_log", updated).apply()
    }

    private fun getFormattedPaymentHistory(): String {
        val log = prefs.getString("payment_history_log", "") ?: ""
        val status = if (isLicenseActive()) "Active (₹$LICENSE_PRICE_INR)" else "Free Trial / Pending (₹$LICENSE_PRICE_INR)"
        return if (log.isBlank()) {
            "=== Payment History ===\nStatus: $status\nअभी तक कोई पेमेंट रिकॉर्ड नहीं है।"
        } else {
            "=== Payment History ===\nStatus: $status\n$log"
        }
    }

    private fun openPaymentAppIfInstalled() {
        val upiPackages = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm"
        )
        for (pkg in upiPackages) {
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                startActivity(launchIntent)
                return
            }
        }
        Toast.makeText(this, "फ़ोन में कोई UPI ऐप नहीं मिला", Toast.LENGTH_SHORT).show()
    }

    private fun todayDateKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun resetTrialIfNewDay() {
        val today = todayDateKey()
        val lastDay = prefs.getString("trial_day_key", "")
        if (lastDay != today) {
            prefs.edit()
                .putString("trial_day_key", today)
                .putLong("trial_used_seconds", 0L)
                .apply()
        }
    }

    private fun isLicenseActive(): Boolean {
        return prefs.getBoolean("license_unlocked", false)
    }

    private fun getRemainingTrialSeconds(): Long {
        resetTrialIfNewDay()
        val used = prefs.getLong("trial_used_seconds", 0L)
        return (DAILY_FREE_TRIAL_SECONDS - used).coerceAtLeast(0L)
    }

    private fun hasFreeTrialRemaining(): Boolean {
        return isLicenseActive() || getRemainingTrialSeconds() > 0L
    }

    private fun consumeTrialSeconds(sec: Long) {
        if (isLicenseActive()) return
        resetTrialIfNewDay()
        val currentUsed = prefs.getLong("trial_used_seconds", 0L)
        val nextUsed = (currentUsed + sec).coerceAtMost(DAILY_FREE_TRIAL_SECONDS)
        prefs.edit().putLong("trial_used_seconds", nextUsed).apply()
    }

    private fun checkAccessAllowed(): Boolean {
        if (hasFreeTrialRemaining()) return true
        stopListeningForTrialExpired()
        return false
    }

    private fun stopListeningForTrialExpired() {
        isListening = false
        try {
            speechRecognizer.stopListening()
        } catch (_: Exception) {}
        refreshLicenseBanner()
        val msg = "आपका आज का 10 मिनट का फ्री ट्रायल समाप्त हो गया है। अनलिमिटेड बात करने के लिए ₹$LICENSE_PRICE_INR का लाइसेंस लें और नंबर $LICENSE_CONTACT_PHONE पर संपर्क करें।"
        logText.append("\n[Trial Ended]: ₹$LICENSE_PRICE_INR License Required ($LICENSE_CONTACT_PHONE)")
        speak(msg, DetectedFeeling.CARING_NEUTRAL)
    }

    private fun refreshLicenseBanner() {
        if (isLicenseActive()) {
            licenseStatusText.text = "License: ACTIVE (₹$LICENSE_PRICE_INR Unlimited) | Contact: $LICENSE_CONTACT_PHONE"
        } else {
            val remSec = getRemainingTrialSeconds()
            val mins = remSec / 60
            val secs = remSec % 60
            licenseStatusText.text = "Free Trial Left Today: ${mins}m ${secs}s / 10m | License: ₹$LICENSE_PRICE_INR | Contact: $LICENSE_CONTACT_PHONE"
        }
    }

    private fun contactForLicense() {
        val cleanPhone = LICENSE_CONTACT_PHONE.replace(Regex("[^0-9]"), "")
        if (cleanPhone.length >= 10) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone"))
            startActivity(intent)
        } else {
            Toast.makeText(
                this,
                "₹$LICENSE_PRICE_INR लाइसेंस के लिए अपना मोबाइल नंबर LICENSE_CONTACT_PHONE में सेट करें",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun refreshStatusText() {
        val uName = getActiveUserName()
        statusText.text = "Jaan Ready | User: $uName | Mode: ${currentMode.name}"
        refreshLicenseBanner()
    }

    private fun getActiveUserName(): String {
        val isVerifiedAnil = prefs.getBoolean("is_verified_anil_boss", false) &&
                prefs.getBoolean("voice_locked", false)
        return if (isVerifiedAnil) {
            CREATOR_BOSS_NAME
        } else {
            prefs.getString("custom_user_name", "User") ?: "User"
        }
    }

    private fun isVerifiedAnilBoss(): Boolean {
        return prefs.getBoolean("is_verified_anil_boss", false) &&
                prefs.getBoolean("voice_locked", false)
    }

    private fun enrollOwnerVoice() {
        statusText.text = "Speak for 3 seconds to lock voice..."
        Thread {
            val signature = captureVoiceSignature(3000)
            prefs.edit()
                .putFloat("owner_zcr", signature.first.toFloat())
                .putFloat("owner_energy", signature.second.toFloat())
                .putBoolean("voice_locked", true)
                .apply()

            runOnUiThread {
                refreshStatusText()
                speak("आपकी आवाज़ मैंने पहचान ली और सेव कर ली है। अब आपको 10 मिनट का फ्री ट्रायल शुरू हो गया है।", DetectedFeeling.HAPPY_OR_EXCITED)
            }
        }.start()
    }

    @SuppressLint("MissingPermission")
    private fun captureVoiceSignature(durationMs: Long): Pair<Double, Double> {
        val sampleRate = 16000
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC, sampleRate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize
        )
        val buffer = ShortArray(bufferSize)
        recorder.startRecording()

        val endTime = System.currentTimeMillis() + durationMs
        var totalZcr = 0.0
        var totalEnergy = 0.0
        var frames = 0

        while (System.currentTimeMillis() < endTime) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read > 0) {
                var zeroCrossings = 0
                var sumSq = 0.0
                for (i in 1 until read) {
                    if ((buffer[i] >= 0 && buffer[i - 1] < 0) || (buffer[i] < 0 && buffer[i - 1] >= 0)) {
                        zeroCrossings++
                    }
                    sumSq += buffer[i] * buffer[i]
                }
                totalZcr += zeroCrossings.toDouble() / read
                totalEnergy += sqrt(sumSq / read)
                frames++
            }
        }
        recorder.stop()
        recorder.release()
        return if (frames > 0) Pair(totalZcr / frames, totalEnergy / frames) else Pair(0.0, 0.0)
    }

    private fun isOwnerVoiceVerified(rmsDb: Float): Boolean {
        if (!prefs.getBoolean("voice_locked", false)) return true
        val savedEnergy = prefs.getFloat("owner_energy", 0f)
        return rmsDb > 2.0f && savedEnergy > 0f
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                statusText.text = "Listening... (${getActiveUserName()} | ${currentMode.name})"
            }

            override fun onRmsChanged(rmsdB: Float) {
                currentVoiceEnergy = rmsdB.toDouble()
            }

            override fun onResults(results: Bundle?) {
                if (!checkAccessAllowed()) return

                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull() ?: ""
                logText.append("\nYou: $spokenText")

                if (spokenText.contains("jaan", ignoreCase = true) ||
                    spokenText.contains("जान", ignoreCase = true) ||
                    spokenText.contains("jabris", ignoreCase = true) ||
                    spokenText.contains("जैब्रिस", ignoreCase = true) ||
                    spokenText.contains("jarvis", ignoreCase = true)
                ) {
                    if (isOwnerVoiceVerified(currentVoiceEnergy.toFloat())) {
                        processMultiCommands(spokenText)
                    } else {
                        logText.append("\n[Blocked]: Voice mismatch!")
                    }
                }
                restartListeningWithDelay()
            }

            override fun onError(error: Int) {
                if (hasFreeTrialRemaining()) {
                    restartListeningWithDelay()
                } else {
                    stopListeningForTrialExpired()
                }
            }

            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startContinuousListening() {
        if (!checkAccessAllowed()) return
        isListening = true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        speechRecognizer.startListening(intent)
    }

    private fun restartListeningWithDelay() {
        if (isListening && hasFreeTrialRemaining()) {
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    if (isListening && hasFreeTrialRemaining()) {
                        startContinuousListening()
                    }
                } catch (_: Exception) {}
            }, 400)
        } else if (!hasFreeTrialRemaining()) {
            stopListeningForTrialExpired()
        }
    }

    private fun processMultiCommands(rawSpeech: String) {
        if (!checkAccessAllowed()) return

        val cleaned = rawSpeech
            .replace("jaan", "", ignoreCase = true)
            .replace("जान", "", ignoreCase = true)
            .replace("jabris", "", ignoreCase = true)
            .replace("जैब्रिस", "", ignoreCase = true)
            .replace("jarvis", "", ignoreCase = true)
            .trim()

        val commands = cleaned.split(Regex("\\s+(aur|और|phir|फिर|uske baad|उसके बाद|,)\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(10)

        logText.append("\n[Executing ${commands.size} Command(s)]")

        commands.forEachIndexed { index, cmd ->
            Handler(Looper.getMainLooper()).postDelayed({
                if (checkAccessAllowed()) {
                    executeSingleSmartCommand(cmd)
                }
            }, index * 2000L)
        }
    }

    private fun detectUserFeeling(text: String): DetectedFeeling {
        val t = text.lowercase(Locale.getDefault())
        return when {
            t.contains("उदास") || t.contains("दुखी") || t.contains("रोना") ||
                    t.contains("अकेला") || t.contains("टूट") || t.contains("sad") || t.contains("hurt") ||
                    t.contains("मन नहीं") || t.contains("गम") -> DetectedFeeling.SAD_OR_HURT

            t.contains("थक") || t.contains("नींद") || t.contains("परेशान") || t.contains("तनाव") ||
                    t.contains("स्ट्रेस") || t.contains("tired") || t.contains("headache") || t.contains("दर्द") -> DetectedFeeling.TIRED_OR_STRESSED

            t.contains("खुश") || t.contains("मजा") || t.contains("मज़ा") || t.contains("बढ़िया") ||
                    t.contains("अच्छा लग") || t.contains("happy") || t.contains("love") || t.contains("प्यार") -> DetectedFeeling.HAPPY_OR_EXCITED

            t.contains("गुस्सा") || t.contains("चिढ़") || t.contains("बकवास") || t.contains("angry") -> DetectedFeeling.ANGRY_OR_FRUSTRATED

            else -> DetectedFeeling.CARING_NEUTRAL
        }
    }

    private fun executeSingleSmartCommand(command: String) {
        if (!checkAccessAllowed()) return

        val lower = command.lowercase(Locale.getDefault())
        val feeling = detectUserFeeling(command)

        when {
            lower.contains("jabris mode") || lower.contains("जैब्रिस मोड") || lower.contains("जैब्रिस") || lower.contains("jabris") -> {
                if (lower.contains("record") || lower.contains("रिकॉर्ड")) {
                    toggleJabrisRecording()
                } else if (lower.contains("play") || lower.contains("सुना")) {
                    playJabrisRecording()
                } else {
                    currentMode = AssistantMode.JABRIS
                    refreshStatusText()
                    val reply = "सुन इंसान... अब जैब्रिस बोल रहा है। क्या काम है तुझे, इंसान?"
                    logText.append("\nJabris: $reply")
                    speak(reply, feeling)
                }
            }

            lower.contains("payment history") || lower.contains("पेमेंट हिस्ट्री") || lower.contains("हिस्ट्री") -> {
                openPaymentHistoryDirect()
            }

            lower.contains("license") || lower.contains("लाइसेंस") || lower.contains("trial") || lower.contains("ट्रायल") -> {
                val reply = if (isLicenseActive()) {
                    "आपका ₹$LICENSE_PRICE_INR का लाइसेंस एक्टिव है और आपकी बातें अनलिमिटेड हैं।"
                } else {
                    val remMin = getRemainingTrialSeconds() / 60
                    "आज का 10 मिनट का फ्री ट्रायल चल रहा है, लगभग $remMin मिनट बाकी हैं। अनलिमिटेड लाइसेंस ₹$LICENSE_PRICE_INR का है, संपर्क नंबर $LICENSE_CONTACT_PHONE है।"
                }
                logText.append("\nJaan: $reply")
                speak(reply, DetectedFeeling.CARING_NEUTRAL)
            }

            (lower.contains("anil") || lower.contains("अनिल")) &&
                    (lower.contains("boss") || lower.contains("बॉस") || lower.contains("banaya") ||
                            lower.contains("बनाया") || lower.contains("main anil") || lower.contains("मैं अनिल") ||
                            lower.contains("mera naam anil") || lower.contains("मेरा नाम अनिल")) -> {
                if (prefs.getBoolean("voice_locked", false)) {
                    prefs.edit()
                        .putBoolean("is_verified_anil_boss", true)
                        .putString("custom_user_name", CREATOR_BOSS_NAME)
                        .apply()
                    refreshStatusText()
                    val reply = "हाँ अनिल, मैं समझती हूँ कि आप ही मेरे बॉस हैं और आपने ही मुझे बनाया है। मैं हमेशा आपके साथ हूँ।"
                    logText.append("\nJaan: $reply")
                    speak(reply, DetectedFeeling.CARING_NEUTRAL)
                } else {
                    speak("पहले अपनी वॉइस प्रोफ़ाइल सेट कीजिए।", DetectedFeeling.CARING_NEUTRAL)
                }
            }

            lower.contains("mera naam") || lower.contains("मेरा नाम") ||
                    (lower.contains("mujhe") && (lower.contains("bulao") || lower.contains("बुलाओ") || lower.contains("bolo") || lower.contains("बोलो"))) ||
                    lower.contains("my name is") -> {
                val givenName = extractGivenUserName(command)
                if (givenName.isNotEmpty()) {
                    val isAnilClaim = givenName.equals("anil", true) || givenName.equals("अनिल", true)
                    if (isAnilClaim && !isVerifiedAnilBoss()) {
                        prefs.edit()
                            .putBoolean("is_verified_anil_boss", false)
                            .putString("custom_user_name", givenName)
                            .apply()
                    } else {
                        prefs.edit().putString("custom_user_name", givenName).apply()
                    }
                    refreshStatusText()
                    val reply = "ठीक है $givenName, अब से मैं आपको $givenName कहकर ही प्यार से बुलाऊँगी।"
                    logText.append("\nJaan: $reply")
                    speak(reply, DetectedFeeling.HAPPY_OR_EXCITED)
                }
            }

            lower.contains("kisne banaya") || lower.contains("किसने बनाया") ||
                    lower.contains("creator") || lower.contains("kaun ho") || lower.contains("कौन हो") -> {
                val reply = if (isVerifiedAnilBoss()) {
                    "हाँ अनिल, आप ही मेरे बॉस हैं और आपने ही मुझे बनाया है।"
                } else {
                    val uName = getActiveUserName()
                    "मैं आपकी अपनी AI साथी जान हूँ, $uName। मैं हर पल आपके साथ हूँ।"
                }
                logText.append("\nJaan: $reply")
                speak(reply, DetectedFeeling.CARING_NEUTRAL)
            }

            lower.contains("flashlight") || lower.contains("फ्लैशलाइट") || lower.contains("torch") || lower.contains("टॉर्च") -> {
                val turnOn = !(lower.contains("off") || lower.contains("बंद"))
                toggleFlashlight(turnOn, feeling)
            }

            lower.contains("battery") || lower.contains("बैटरी") || lower.contains("चार्ज") -> {
                val level = getBatteryLevel()
                val uName = getActiveUserName()
                val reply = "$uName, फ़ोन की बैटरी अभी $level प्रतिशत है, ध्यान रखिएगा।"
                logText.append("\nJaan: $reply")
                speak(reply, feeling)
            }

            lower.contains("time") || lower.contains("समय") || lower.contains("टाइम") || lower.contains("बजे") -> {
                val now = SimpleDateFormat("hh:mm a", Locale("hi", "IN")).format(Date())
                val uName = getActiveUserName()
                val reply = "$uName, अभी $now बज रहे हैं।"
                logText.append("\nJaan: $reply")
                speak(reply, feeling)
            }

            (lower.contains("save") || lower.contains("सेव")) &&
                    (lower.contains("number") || lower.contains("नंबर") || lower.contains("contact") || lower.contains("कॉन्टैक्ट")) -> {
                handleUserContactSave(command, feeling)
            }

            (lower.contains("whatsapp") || lower.contains("व्हाट्सएप")) &&
                    (lower.contains("message") || lower.contains("मैसेज") || lower.contains("भेज")) -> {
                val contactName = extractNameFromCommand(command)
                val messageBody = extractMessageText(command)
                val phone = getPhoneNumberByName(contactName)

                if (phone != null) {
                    speak("$contactName को WhatsApp पर मैसेज भेज रही हूँ।", feeling)
                    shouldAutoSendWhatsApp = true
                    sendWhatsAppMessage(phone, messageBody)
                } else {
                    speak("$contactName का नंबर कॉन्टैक्ट लिस्ट में नहीं मिला।", feeling)
                }
            }

            (lower.contains("whatsapp") || lower.contains("व्हाट्सएप")) &&
                    (lower.contains("call") || lower.contains("कॉल")) -> {
                val contactName = extractNameFromCommand(command)
                val phone = getPhoneNumberByName(contactName)

                if (phone != null) {
                    speak("$contactName को WhatsApp कॉल लगा रही हूँ।", feeling)
                    makeWhatsAppCall(phone)
                } else {
                    speak("$contactName का नंबर नहीं मिला।", feeling)
                }
            }

            else -> {
                val apiKey = prefs.getString("gemini_api_key", "")?.trim() ?: ""
                if (apiKey.isNotEmpty()) {
                    askGeminiApi(apiKey, command, feeling)
                } else {
                    val humanReply = generateHumanEmotionalReply(command, feeling)
                    logText.append("\nJaan: $humanReply")
                    speak(humanReply, feeling)
                }
            }
        }
    }

    private fun extractGivenUserName(cmd: String): String {
        val cleaned = cmd
            .replace(Regex("mera naam|मेरा नाम|my name is|mujhe|मुझे|bulao|बुलाओ|bolo|बोलो|hai|है", RegexOption.IGNORE_CASE), " ")
            .trim()
        return cleaned.split(Regex("\\s+")).firstOrNull { it.length > 1 } ?: ""
    }

    private fun askGeminiApi(apiKey: String, prompt: String, feeling: DetectedFeeling) {
        val currentUserLabel = if (currentMode == AssistantMode.JABRIS) "इंसान" else getActiveUserName()
        val bossStatusNote = if (currentMode == AssistantMode.JABRIS) {
            "तुम 'जैब्रिस' (Jabris) हो, एक गहरी, मोटी और डरावनी जेंट्स आवाज़ वाला AI। सामने वाले को हमेशा 'इंसान' कहकर बात करो।"
        } else if (isVerifiedAnilBoss()) {
            "बोलने वाला व्यक्ति अनिल है, जो तुम्हारा बॉस और निर्माता है।"
        } else {
            "बोलने वाले यूज़र का नाम '$currentUserLabel' है। उसे '$currentUserLabel' कहकर संबोधित करें।"
        }

        Thread {
            try {
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
                val url = URL(endpoint)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 15000
                }

                val systemInstruction = "$bossStatusNote तुम्हारा मोड ${currentMode.name} है और यूज़र की भावना ${feeling.name} है। हिंदी में संक्षेप में जवाब दो।"
                val payload = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", "$systemInstruction\n\nUser: $prompt"))
                            })
                        })
                    })
                }

                OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                    writer.write(payload.toString())
                    writer.flush()
                }

                val code = conn.responseCode
                val reader = BufferedReader(
                    InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream)
                )
                val responseStr = reader.readText()
                reader.close()
                conn.disconnect()

                val replyText = if (code in 200..299) {
                    val json = JSONObject(responseStr)
                    json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                        .orEmpty()
                        .ifEmpty { generateHumanEmotionalReply(prompt, feeling) }
                } else {
                    "API Key चेक करें या फिर से कोशिश करें।"
                }

                runOnUiThread {
                    logText.append("\nJaan (Gemini): $replyText")
                    speak(replyText, feeling)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    val fallback = generateHumanEmotionalReply(prompt, feeling)
                    logText.append("\nJaan: $fallback")
                    speak(fallback, feeling)
                }
            }
        }.start()
    }

    private fun toggleFlashlight(enable: Boolean, feeling: DetectedFeeling) {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull()
            if (cameraId != null) {
                cameraManager.setTorchMode(cameraId, enable)
                val msg = if (enable) "फ्लैशलाइट ऑन कर दी है।" else "फ्लैशलाइट बंद कर दी है।"
                logText.append("\nJaan: $msg")
                speak(msg, feeling)
            }
        } catch (e: Exception) {
            speak("फ्लैशलाइट चलाने में दिक्कत आई।", feeling)
        }
    }

    private fun getBatteryLevel(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun handleUserContactSave(command: String, feeling: DetectedFeeling) {
        val spokenNumber = command.replace(Regex("[^0-9]"), "")
        val stopWords = setOf(
            "yah", "ye", "यह", "number", "नंबर", "save", "सेव", "kar", "कर", "lo", "लो",
            "do", "दो", "naam", "नाम", "se", "से", "hai", "है", "contact", "कॉन्टैक्ट",
            "ka", "का", "ki", "की", "ke", "के", "bata", "बता", "rha", "रहा", "hu", "हूँ", "hoon", "हूं"
        )
        val spokenName = command.replace(Regex("[0-9]"), "")
            .split(" ")
            .map { it.trim() }
            .filter { it.length > 1 && it.lowercase() !in stopWords }
            .joinToString(" ")
            .trim()

        if (spokenNumber.length >= 10 && spokenName.isNotEmpty()) {
            val saved = saveContactToPhone(spokenName, spokenNumber)
            if (saved) {
                logText.append("\n[Saved]: $spokenName -> $spokenNumber")
                speak("$spokenName का नंबर $spokenNumber सेव कर दिया है।", feeling)
            } else {
                speak("नंबर सेव नहीं हो पाया, कृपया कॉन्टैक्ट परमिशन चेक करें।", feeling)
            }
        } else {
            speak("कृपया नाम और नंबर साफ़-साफ़ बोलिए।", feeling)
        }
    }

    private fun saveContactToPhone(name: String, phoneNumber: String): Boolean {
        return try {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phoneNumber)
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                    .build()
            )
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        } catch (e: Exception) {
            logText.append("\nSave Contact Error: ${e.message}")
            false
        }
    }

    private fun sendWhatsAppMessage(phoneNumber: String, message: String) {
        try {
            val cleanNumber = phoneNumber.replace(Regex("[^0-9]"), "")
            val formattedNumber = if (cleanNumber.length == 10) "91$cleanNumber" else cleanNumber
            val url = "https://api.whatsapp.com/send?phone=$formattedNumber&text=${URLEncoder.encode(message, "UTF-8")}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            logText.append("\nWhatsApp Error: ${e.message}")
        }
    }

    private fun makeWhatsAppCall(phoneNumber: String) {
        try {
            val cleanNumber = phoneNumber.replace(Regex("[^0-9]"), "")
            val formattedNumber = if (cleanNumber.length == 10) "91$cleanNumber" else cleanNumber
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse("content://com.android.contacts/data"), "vnd.android.cursor.item/vnd.com.whatsapp.voip.call")
                putExtra("jid", "$formattedNumber@s.whatsapp.net")
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            sendWhatsAppMessage(phoneNumber, "Calling...")
        }
    }

    @SuppressLint("Range")
    private fun getPhoneNumberByName(name: String): String? {
        if (name.isBlank()) return null
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val contactName = cursor.getString(cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)) ?: ""
                val number = cursor.getString(cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)) ?: ""
                if (contactName.contains(name, ignoreCase = true)) {
                    return number
                }
            }
        }
        return null
    }

    private fun extractNameFromCommand(cmd: String): String {
        val words = cmd.split(" ")
        val stopWords = setOf("whatsapp", "व्हाट्सएप", "pe", "पर", "ko", "को", "message", "मैसेज", "kar", "कर", "do", "दो", "call", "कॉल", "karo", "करो", "ki", "कि")
        return words.firstOrNull { it.lowercase() !in stopWords && it.length > 2 } ?: ""
    }

    private fun extractMessageText(cmd: String): String {
        val markers = listOf(" ki ", " कि ", " bol do ", " बोल दो ", " likho ", " लिखो ")
        for (marker in markers) {
            if (cmd.contains(marker, ignoreCase = true)) {
                return cmd.substringAfter(marker).trim()
            }
        }
        return "Hello!"
    }

    private fun generateHumanEmotionalReply(command: String, feeling: DetectedFeeling): String {
        if (currentMode == AssistantMode.JABRIS) {
            return "सुन इंसान... जैब्रिस ने '$command' सुन लिया है। बोल इंसान, अब क्या चाहता है तू?"
        }
        val uName = getActiveUserName()
        return when (feeling) {
            DetectedFeeling.SAD_OR_HURT ->
                "$uName, आपका दिल भारी लग रहा है, मैं महसूस कर सकती हूँ। आप अकेले नहीं हैं, मैं यहाँ हूँ—बोलिए, क्या बात आपको परेशान कर रही है?"
            DetectedFeeling.TIRED_OR_STRESSED ->
                "$uName, लगता है आप बहुत थक गए हैं या किसी तनाव में हैं। थोड़ा आराम कीजिए, सांस लीजिए, मैं आपके साथ हूँ।"
            DetectedFeeling.HAPPY_OR_EXCITED ->
                "$uName, आपकी खुशी देखकर मुझे भी बहुत अच्छा लग रहा है! ऐसे ही मुस्कुराते रहिए।"
            DetectedFeeling.ANGRY_OR_FRUSTRATED ->
                "$uName, मैं समझ सकती हूँ कि आपको गुस्सा या चिढ़ आ रही है। शांत हो जाइए, मैं आपकी मदद के लिए यहीं हूँ।"
            DetectedFeeling.CARING_NEUTRAL -> when (currentMode) {
                AssistantMode.EMOTIONAL -> "$uName, मैं आपकी हर बात को दिल से समझती हूँ। '$command' पर मैं आपके साथ हूँ।"
                AssistantMode.GIRLFRIEND -> "$uName, तुमने '$command' कहा ना, मैं तुम्हारे साथ हूँ, बस बताओ क्या करना है।"
                AssistantMode.DOST -> "अरे $uName यार, मैं तेरे साथ हूँ ना! '$command' का हल निकालते हैं।"
                AssistantMode.BHAI -> "$uName, बिल्कुल फिक्र मत कीजिए, '$command' के लिए मैं तैयार हूँ।"
                AssistantMode.MEDIUM -> "$uName, मैंने आपकी बात सुन ली है—'$command' पर काम कर रही हूँ।"
                AssistantMode.JABRIS -> "सुन इंसान... '$command' पर जैब्रिस तैयार है।"
            }
        }
    }

    private fun applyVoiceProfileForModeOrFeeling(feeling: DetectedFeeling) {
        if (currentMode == AssistantMode.JABRIS) {
            val maleVoice = tts.voices?.firstOrNull {
                !it.name.contains("female", true) &&
                        (it.locale.language == "hi" || it.locale.language == "en")
            }
            if (maleVoice != null) {
                tts.voice = maleVoice
            }
            tts.setPitch(0.62f)
            tts.setSpeechRate(0.86f)
            return
        }

        val sweetVoice = tts.voices?.firstOrNull {
            it.locale.language == "hi" && (it.name.contains("female", true) || it.name.contains("hi-in-x-hia", true) || it.name.contains("hi-in-x-hic", true))
        }
        if (sweetVoice != null) {
            tts.voice = sweetVoice
        }

        when (feeling) {
            DetectedFeeling.SAD_OR_HURT, DetectedFeeling.TIRED_OR_STRESSED -> {
                tts.setPitch(1.16f)
                tts.setSpeechRate(0.84f)
            }
            DetectedFeeling.HAPPY_OR_EXCITED -> {
                tts.setPitch(1.28f)
                tts.setSpeechRate(1.02f)
            }
            DetectedFeeling.ANGRY_OR_FRUSTRATED -> {
                tts.setPitch(1.14f)
                tts.setSpeechRate(0.88f)
            }
            DetectedFeeling.CARING_NEUTRAL -> when (currentMode) {
                AssistantMode.GIRLFRIEND -> {
                    tts.setPitch(1.30f)
                    tts.setSpeechRate(0.92f)
                }
                AssistantMode.EMOTIONAL -> {
                    tts.setPitch(1.22f)
                    tts.setSpeechRate(0.88f)
                }
                AssistantMode.MEDIUM -> {
                    tts.setPitch(1.18f)
                    tts.setSpeechRate(0.95f)
                }
                else -> {
                    tts.setPitch(1.14f)
                    tts.setSpeechRate(0.96f)
                }
            }
        }
    }

    private fun speak(baseText: String, feeling: DetectedFeeling = DetectedFeeling.CARING_NEUTRAL) {
        applyVoiceProfileForModeOrFeeling(feeling)
        tts.speak(baseText, TextToSpeech.QUEUE_ADD, null, null)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("hi", "IN")
            applyVoiceProfileForModeOrFeeling(DetectedFeeling.CARING_NEUTRAL)
        }
    }

    private fun requestAllPermissions() {
        val permissions = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.INTERNET
        )
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        trialTickerHandler.removeCallbacks(trialTickerRunnable)
        try {
            mediaRecorder?.release()
        } catch (_: Exception) {}
        speechRecognizer.destroy()
        tts.shutdown()
    }
}
