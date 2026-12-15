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
import android.speech.tts.Voice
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

        // License Config: ₹399 + 10 mins (600 sec) free trial per day
        const val LICENSE_PRICE_INR = 399
        const val DAILY_FREE_TRIAL_SECONDS = 600L
        const val LICENSE_ACTIVATION_CODE = "JAAN399UNLIMITED"

        // Apna mobile number yahan likhein (e.g. "9876543210")
        const val LICENSE_CONTACT_PHONE = "YOUR_MOBILE_NUMBER_HERE"

        // Scanner Image / URL placeholder
        var SCANNER_IMAGE_URL: String = ""
    }

    enum class AssistantMode {
        GIRLFRIEND, DOST, BHAI, MEDIUM, EMOTIONAL, JABRIS
    }

    // 7 distinct voice profiles/styles
    enum class VoiceStyle(val hindiLabel: String, val pitch: Float, val rate: Float) {
        MEDIUM_VOICE("मीडियम आवाज़", 1.15f, 0.96f),
        EMOTIONAL_VOICE("इमोशनल आवाज़", 1.22f, 0.84f),
        SLOW_VOICE("स्लो आवाज़", 1.12f, 0.72f),
        GOOD_VOICE("अच्छा आवाज़", 1.18f, 0.98f),
        SWEET_VOICE("मीठा आवाज़", 1.32f, 0.90f),
        JABRIS_SCARY_VOICE("जैब्रिस मोटी डरावनी आवाज़", 0.62f, 0.86f),
        ENERGETIC_VOICE("जोशीली आवाज़", 1.24f, 1.12f)
    }

    enum class DetectedFeeling {
        SAD_OR_HURT, TIRED_OR_STRESSED, HAPPY_OR_EXCITED, ANGRY_OR_FRUSTRATED, CARING_NEUTRAL
    }

    private var currentMode = AssistantMode.EMOTIONAL
    private var currentVoiceStyle = VoiceStyle.MEDIUM_VOICE
    private var customVoiceLabel: String? = null

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private lateinit var voiceStatusText: TextView
    private lateinit var licenseStatusText: TextView
    private lateinit var scannerCard: LinearLayout
    private lateinit var paymentHistoryPanel: LinearLayout
    private lateinit var paymentHistoryText: TextView
    private lateinit var voiceNameInput: EditText
    private lateinit var apiKeyInput: EditText
    private lateinit var licenseCodeInput: EditText
    private lateinit var logText: TextView

    private val prefs by lazy { getSharedPreferences("JaanPrefs", Context.MODE_PRIVATE) }
    private var isListening = false
    private var currentVoiceEnergy = 0.0

    // Jabris Voice Recording state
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
        loadSavedVoiceStyle()

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 46, 36, 46)
        }

        val activeUserName = getActiveUserName()
        statusText = TextView(this).apply {
            text = "Jaan Ready | User: $activeUserName | Mode:${currentMode.name}"
            textSize = 19f
        }

        voiceStatusText = TextView(this).apply {
            text = "Active Voice: ${getCurrentVoiceDisplayName()}"
            textSize = 14f
            setPadding(0, 4, 0, 8)
        }

        licenseStatusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 4, 0, 10)
        }

        // Only Scanner view shown; clicking it opens Payment History directly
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

        // Dedicated Payment History Section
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

        // License Contact & Activation Section (₹399)
        val btnContactLicense = Button(this).apply {
            text = "Get ₹$LICENSE_PRICE_INR License (Call/Contact:$LICENSE_CONTACT_PHONE)"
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

        // Google Gemini API Key Section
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

        // Voice Selection & Custom Name Set Section (7 Voices)
        val voiceSectionLabel = TextView(this).apply {
            text = "आवाज़ चुनें या नाम देकर सेट करें (7 Voices):"
            textSize = 14f
            setPadding(0, 14, 0, 4)
        }

        voiceNameInput = EditText(this).apply {
            hint = "आवाज़ का नाम लिखें (जैसे: मीठा आवाज़, स्लो आवाज़)..."
            inputType = InputType.TYPE_CLASS_TEXT
        }

        val btnSetVoiceByName = Button(this).apply {
            text = "Set Voice by Name"
            textSize = 12f
            setOnClickListener {
                if (!checkAccessAllowed()) return@setOnClickListener
                val enteredName = voiceNameInput.text.toString().trim()
                if (enteredName.isNotEmpty()) {
                    applyVoiceFromSpokenOrTypedName(enteredName, saveCustomName = true)
                } else {
                    speak("कृपया आवाज़ का नाम लिखिए या बोलिए।", DetectedFeeling.CARING_NEUTRAL)
                }
            }
        }

        // 7 Voice Buttons in rows
        val voiceRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val voiceRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val voiceRow3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        VoiceStyle.values().forEachIndexed { idx, style ->
            val btn = Button(this).apply {
                text = style.hindiLabel
                textSize = 10f
                setOnClickListener {
                    if (!checkAccessAllowed()) return@setOnClickListener
                    setVoiceStyle(style, style.hindiLabel)
                    speak("मैंने ${style.hindiLabel} सेट कर दी है।", DetectedFeeling.CARING_NEUTRAL)
                }
            }
            when {
                idx < 3 -> voiceRow1.addView(btn)
                idx < 5 -> voiceRow2.addView(btn)
                else -> voiceRow3.addView(btn)
            }
        }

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

        // Jabris Male Scary Voice Recording & Playback Controls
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

        // Mode Switcher Buttons (2 Rows for 6 Modes)
        val modeRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modeRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        AssistantMode.values().forEachIndexed { idx, mode ->
            val btn = Button(this).apply {
                text = mode.name
                textSize = 10.5f
                setOnClickListener {
                    if (!checkAccessAllowed()) return@setOnClickListener
                    currentMode = mode
                    if (mode == AssistantMode.JABRIS) {
                        currentVoiceStyle = VoiceStyle.JABRIS_SCARY_VOICE
                    }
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
        layout.addView(voiceStatusText)
        layout.addView(licenseStatusText)
        layout.addView(scannerCard)
        layout.addView(paymentHistoryPanel)
        layout.addView(btnContactLicense)
        layout.addView(licenseCodeInput)
        layout.addView(btnActivateLicense)
        layout.addView(apiLabel)
        layout.addView(apiKeyInput)
        layout.addView(apiBtnRow)
        layout.addView(voiceSectionLabel)
        layout.addView(voiceNameInput)
        layout.addView(btnSetVoiceByName)
        layout.addView(voiceRow1)
        layout.addView(voiceRow2)
        layout.addView(voiceRow3)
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

    // --- VOICE PROFILES (7 VOICES + SPOKEN / CUSTOM NAME) ---
    private fun loadSavedVoiceStyle() {
        val savedEnumName = prefs.getString("selected_voice_style", VoiceStyle.MEDIUM_VOICE.name)
        currentVoiceStyle = try {
            VoiceStyle.valueOf(savedEnumName ?: VoiceStyle.MEDIUM_VOICE.name)
        } catch (_: Exception) {
            VoiceStyle.MEDIUM_VOICE
        }
        customVoiceLabel = prefs.getString("custom_voice_label", null)
    }

    private fun getCurrentVoiceDisplayName(): String {
        return customVoiceLabel ?: currentVoiceStyle.hindiLabel
    }

    private fun setVoiceStyle(style: VoiceStyle, customName: String?) {
        currentVoiceStyle = style
        customVoiceLabel = customName?.takeIf { it.isNotBlank() }
        prefs.edit()
            .putString("selected_voice_style", style.name)
            .putString("custom_voice_label", customVoiceLabel)
            .apply()
        voiceStatusText.text = "Active Voice: ${getCurrentVoiceDisplayName()}"
        logText.append("\n[Voice Set]: ${getCurrentVoiceDisplayName()}")
    }

    private fun applyVoiceFromSpokenOrTypedName(inputText: String, saveCustomName: Boolean) {
        val lower = inputText.lowercase(Locale.getDefault())
        val matchedStyle = when {
            lower.contains("स्लो") || lower.contains("slow") || lower.contains("धीम") -> VoiceStyle.SLOW_VOICE
            lower.contains("इमोशनल") || lower.contains("emotional") || lower.contains("भावुक") -> VoiceStyle.EMOTIONAL_VOICE
            lower.contains("मीठा") || lower.contains("sweet") || lower.contains("प्यार") -> VoiceStyle.SWEET_VOICE
            lower.contains("अच्छा") || lower.contains("good") || lower.contains("साफ") || lower.contains("साफ़") -> VoiceStyle.GOOD_VOICE
            lower.contains("जैब्रिस") || lower.contains("jabris") || lower.contains("jarvis") || lower.contains("डराव") || lower.contains("मोट") -> VoiceStyle.JABRIS_SCARY_VOICE
            lower.contains("जोश") || lower.contains("तेज") || lower.contains("तेज़") || lower.contains("energetic") || lower.contains("fast") -> VoiceStyle.ENERGETIC_VOICE
            lower.contains("मीडियम") || lower.contains("medium") || lower.contains("नॉर्मल") || lower.contains("normal") -> VoiceStyle.MEDIUM_VOICE
            else -> currentVoiceStyle
        }

        val labelToSave = if (saveCustomName) inputText.trim() else matchedStyle.hindiLabel
        setVoiceStyle(matchedStyle, labelToSave)
        speak("हाँ, अब मैं ${getCurrentVoiceDisplayName()} में बोल रही हूँ।", DetectedFeeling.CARING_NEUTRAL)
    }

    // --- JABRIS MALE VOICE RECORDING & PLAYBACK ---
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

    // --- DIRECT PAYMENT HISTORY ON SCANNER CLICK ---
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

    // --- LICENSE & 10-MIN DAILY TRIAL SYSTEM ---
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
            licenseStatusText.text = "License: ACTIVE (₹$LICENSE_PRICE_INR Unlimited) | Contact:$LICENSE_CONTACT_PHONE"
        } else {
            val remSec = getRemainingTrialSeconds()
            val mins = remSec / 60
            val secs = remSec % 60
            licenseStatusText.text = "Free Trial Left Today: ${mins}m${secs}s / 10m | License: ₹$LICENSE_PRICE_INR | Contact:$LICENSE_CONTACT_PHONE"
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
        statusText.text = "Jaan Ready | User: $uName \vert{} Mode:${currentMode.name}"
        voiceStatusText.text = "Active Voice: ${getCurrentVoiceDisplayName()}"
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

    // 1. VOICE LOCK & PROFILE ENROLLMENT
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

    // 2. CONTINUOUS LISTENING & 10-COMMAND PROCESSOR
    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                statusText.text = "Listening... (${getActiveUserName()} \vert{}${currentMode.name})"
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
        val intent = Intent(RecognizerIntent.ACTION_RE
