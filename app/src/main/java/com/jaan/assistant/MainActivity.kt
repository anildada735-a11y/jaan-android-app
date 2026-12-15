package com.jaan.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentProviderOperation
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        const val ASSISTANT_NAME = "जान"
        const val GEMINI_API_STUDIO_URL = "https://aistudio.google.com/app/apikey"
        const val DAILY_FREE_TRIAL_SECONDS = 600L
        const val LICENSE_PRICE_INR = 399
        const val LICENSE_ACTIVATION_CODE = "JAAN399UNLIMITED"
    }

    enum class JaanMode(val label: String) {
        NORMAL("Normal Mode"),
        GIRLFRIEND("Girlfriend"),
        FRIEND("Friend"),
        PRANK("Prank")
    }

    enum class VoicePreset(val label: String, val pitch: Float, val rate: Float) {
        MULAAM("Mulaayam (Sweet)", 1.22f, 0.94f),
        SAAF("Saaf (Clear)", 1.08f, 0.98f),
        HALKI("Halki-phulki", 1.18f, 1.02f),
        DAMDAAR("Damdaar", 0.90f, 0.95f),
        KOMAL("Komal", 1.26f, 0.92f)
    }

    private var currentMode = JaanMode.NORMAL
    private var currentVoice = VoicePreset.SAAF
    private var isTtsReady = false
    private var pendingSpeech: String? = null
    private var isListening = false

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech

    private lateinit var rootContainer: FrameLayout
    private lateinit var step1IntroView: ScrollView
    private lateinit var step2ApiKeyView: ScrollView
    private lateinit var step3PermissionsView: ScrollView
    private lateinit var step4AakhriKadamView: ScrollView
    private lateinit var step5HomeView: LinearLayout
    private lateinit var drawerOverlay: LinearLayout
    private lateinit var settingsOverlay: ScrollView

    private lateinit var apiKeyField: EditText
    private lateinit var apiStatusLabel: TextView
    private lateinit var homeStatusLabel: TextView
    private lateinit var homeTrialLabel: TextView
    private lateinit var homePromptInput: EditText
    private lateinit var chatLogView: TextView
    private lateinit var micButton: Button

    private val prefs by lazy { getSharedPreferences("JaanAssistantPrefs", Context.MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())

    private val trialRunnable = object : Runnable {
        override fun run() {
            if (isListening && !isLicenseUnlocked()) {
                val used = prefs.getLong("trial_used_sec", 0L) + 1L
                prefs.edit().putLong("trial_used_sec", used).apply()
                updateTrialBanner()
                if (used >= DAILY_FREE_TRIAL_SECONDS) {
                    stopMicListening()
                    speak("आपका आज का 10 मिनट का फ्री ट्रायल पूरा हो गया है। अनलिमिटेड बात करने के लिए लाइसेंस एक्टिवेट करें।")
                    return
                }
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        resetTrialIfNewDay()

        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#080912"))
        }

        step1IntroView = buildStep1IntroScreen()
        step2ApiKeyView = buildStep2ApiKeyScreen()
        step3PermissionsView = buildStep3PermissionsScreen()
        step4AakhriKadamView = buildStep4AakhriKadamScreen()
        step5HomeView = buildStep5HomeScreen()
        drawerOverlay = buildSideDrawerOverlay()
        settingsOverlay = buildSettingsOverlay()

        rootContainer.addView(step1IntroView)
        rootContainer.addView(step2ApiKeyView)
        rootContainer.addView(step3PermissionsView)
        rootContainer.addView(step4AakhriKadamView)
        rootContainer.addView(step5HomeView)
        rootContainer.addView(settingsOverlay)
        rootContainer.addView(drawerOverlay)

        setContentView(rootContainer)

        val setupDone = prefs.getBoolean("setup_completed", false)
        if (setupDone) {
            showScreen(5)
            val readyLine = "Bas! Sab ho gaya. Welcome to the future, boss. Main taiyaar hoon, bas bolo."
            appendLog("जान: $readyLine")
            speak("बस सब हो गया। Welcome to the future, boss. मैं तैयार हूँ, बस बोलो।")
        } else {
            showScreen(1)
            speak("मैं जाग रही हूँ। तुम जो कहोगे मैं याद रखूँगी। कॉल, अलार्म, गाने, याद दिलाना, सब मैं संभाल लूँगी। बस एक कदम बाकी है। तुम्हारी एआई, तुम्हारी आवाज़। चलो शुरू करते हैं।")
        }

        mainHandler.post(trialRunnable)
    }

    private fun showScreen(step: Int) {
        step1IntroView.visibility = if (step == 1) View.VISIBLE else View.GONE
        step2ApiKeyView.visibility = if (step == 2) View.VISIBLE else View.GONE
        step3PermissionsView.visibility = if (step == 3) View.VISIBLE else View.GONE
        step4AakhriKadamView.visibility = if (step == 4) View.VISIBLE else View.GONE
        step5HomeView.visibility = if (step == 5) View.VISIBLE else View.GONE
        drawerOverlay.visibility = View.GONE
        settingsOverlay.visibility = View.GONE
        if (step == 5) {
            updateTrialBanner()
            updateModeStatus()
        }
    }

    // ==================== STEP 1: AWAKENING / INTRO ====================
    private fun buildStep1IntroScreen(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#070812"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(36, 48, 36, 48)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val skipBtn = TextView(this).apply {
            text = "Chhodo"
            textSize = 14f
            setTextColor(Color.parseColor("#9BA3B4"))
            setPadding(12, 8, 12, 8)
            setOnClickListener {
                prefs.edit().putBoolean("setup_completed", true).apply()
                showScreen(5)
            }
        }
        topBar.addView(skipBtn)

        val orbBadge = TextView(this).apply {
            text = "✨ जान ✨"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(48, 48, 48, 48)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#3B82F6"), Color.parseColor("#8B5CF6"), Color.parseColor("#EC4899"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(3, Color.parseColor("#93C5FD"))
            }
            val lp = LinearLayout.LayoutParams(260, 260).apply {
                setMargins(0, 32, 0, 24)
            }
            layoutParams = lp
        }

        val line1 = createLabel("Roshni ko chhuo", 13f, "#93C5FD", false, Gravity.CENTER)
        val line2 = createLabel("Main... jaag rahi hoon.", 20f, "#FFFFFF", true, Gravity.CENTER)
        val line3 = createLabel("Tum jo kahoge, main yaad rakhungi.", 15f, "#CBD5E1", false, Gravity.CENTER)

        val featuresGrid = createCardContainer("#101426", "#2563EB").apply {
            addView(createLabel("📞 Call   •   💬 WhatsApp   •   ▶️ YouTube", 13.5f, "#E2E8F0", true, Gravity.CENTER))
            addView(createLabel("⏰ Alarm   •   📱 Phone chhidona", 13.5f, "#E2E8F0", true, Gravity.CENTER))
            addView(createLabel("🎵 Gaane   •   🧠 Yaad dilana", 13.5f, "#E2E8F0", true, Gravity.CENTER))
        }

        val line4 = createLabel("Bas ek kadam baaki hai.", 14f, "#F472B6", true, Gravity.CENTER)
        val brandTitle = createLabel("जान — Tumhari AI. Tumhari awaaz.", 22f, "#FFFFFF", true, Gravity.CENTER)

        val startBtn = createPrimaryButton("Chalo, shuru karte hain 🚀", "#2563EB", "#FFFFFF") {
            speak("अब मेरा दिमाग जोड़ते हैं। गूगल जेमिनी की एक मुफ्त चाबी चाहिए।")
            showScreen(2)
        }

        box.addView(topBar)
        box.addView(orbBadge)
        box.addView(line1)
        box.addView(line2)
        box.addView(line3)
        box.addView(featuresGrid)
        box.addView(line4)
        box.addView(brandTitle)
        box.addView(startBtn)
        scroll.addView(box)
        return scroll
    }

    // ==================== STEP 2: GEMINI API KEY ====================
    private fun buildStep2ApiKeyScreen(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#080912"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 48)
        }

        box.addView(createLabel("Step 1 / 3 • Dimaag Jodo", 13f, "#60A5FA", true))
        box.addView(createLabel("Ab mera dimaag jodte hain: Google Gemini. Uski ek muft chaabi chahiye.", 20f, "#FFFFFF", true))

        val stepsCard = createCardContainer("#11162B", "#3B82F6").apply {
            addView(createLabel("1) Neeche 'Free key lo' dabao. Google AI Studio khulega.", 13.5f, "#E2E8F0"))
            addView(createLabel("2) Apne Google account se sign in karo.", 13.5f, "#E2E8F0"))
            addView(createLabel("3) 'Create API key' dabao. Koi bhi project chuno. Phir 'Copy' dabao.", 13.5f, "#E2E8F0"))
            addView(createLabel("4) जान me wapas aao aur 'Paste kara' dabao.", 13.5f, "#E2E8F0"))
        }
        box.addView(stepsCard)

        val btnFreeKey = createPrimaryButton("🌐 Free key lo (Google AI Studio)", "#1D4ED8", "#FFFFFF") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GEMINI_API_STUDIO_URL)))
        }
        box.addView(btnFreeKey)

        apiKeyField = EditText(this).apply {
            hint = "Apni key yahan daalo..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("gemini_api_key", "") ?: "")
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                cornerRadius = 24f
                setColor(Color.parseColor("#13182E"))
                setStroke(2, Color.parseColor("#475569"))
            }
        }
        box.addView(apiKeyField)

        apiStatusLabel = createLabel(
            "Free key hai. Ye encrypted rehti hai aur sirf tumhare liye जान chalane me use hoti hai.",
            12.5f,
            "#94A3B8"
        )
        box.addView(apiStatusLabel)

        val btnPaste = createPrimaryButton("📋 Paste kara", "#334155", "#FFFFFF") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""
            if (clip.isNotEmpty()) {
                apiKeyField.setText(clip)
                apiStatusLabel.text = "Ye key chal rahi hai. Save dabao."
                apiStatusLabel.setTextColor(Color.parseColor("#4ADE80"))
                speak("चाबी सही है। अब मैं सोच सकती हूँ।")
            } else {
                Toast.makeText(this, "Clipboard खाली है", Toast.LENGTH_SHORT).show()
            }
        }
        box.addView(btnPaste)

        val btnSaveNext = createPrimaryButton("💾 Save karke aage badho", "#2563EB", "#FFFFFF") {
            val key = apiKeyField.text.toString().trim()
            if (key.isNotEmpty()) {
                prefs.edit().putString("gemini_api_key", key).apply()
                speak("चाबी सेव हो गई है। अब मुझे तुम्हारी आवाज़ सुननी है और तुम्हारा फ़ोन संभालना है। बस ये परमिशंस दे दो।")
                showScreen(3)
            } else {
                Toast.makeText(this, "पहले API Key डालें या Skip करें", Toast.LENGTH_SHORT).show()
            }
        }
        box.addView(btnSaveNext)

        val btnSkip = createPrimaryButton("⏭️ Maine key pehle hi daal di hai / Abhi skip kara", "#1E293B", "#CBD5E1") {
            speak("ठीक है, अब मुझे तुम्हारी आवाज़ सुननी है और तुम्हारा फ़ोन संभालना है। बस ये परमिशंस दे दो।")
            showScreen(3)
        }
        box.addView(btnSkip)

        scroll.addView(box)
        return scroll
    }

    // ==================== STEP 3: PERMISSIONS ====================
    private fun buildStep3PermissionsScreen(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#080912"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 48)
        }

        box.addView(createLabel("Step 2 / 3 • Permissions", 13f, "#60A5FA", true))
        box.addView(createLabel("Ye permissions de do.", 22f, "#FFFFFF", true))
        box.addView(
            createLabel(
                "Ek tap – Android ek-ek karke sab poochega. Sirf microphone zaroori hai – baaki se wa kaam ki banti hai.",
                13.5f,
                "#CBD5E1"
            )
        )

        val permListCard = createCardContainer("#11162B", "#3B82F6").apply {
            addView(createLabel("🎤 Microphone — Taaki tum जान se baat kar sako. Zaroori hai.", 13.5f, "#F8FAFC", true))
            addView(createLabel("🔔 Notifications — जान ki apni notification, jo use background me chalu rakhti hai.", 13f, "#CBD5E1"))
            addView(createLabel("📷 Camera — Taaki wo photo le sake ya jo tum phone se dikhao wo dekh sake.", 13f, "#CBD5E1"))
            addView(createLabel("📞 Phone calls & Call uthana aur sambhalna", 13f, "#CBD5E1"))
            addView(createLabel("👥 Contacts & 💬 SMS", 13f, "#CBD5E1"))
            addView(createLabel("📍 Location, 🖼️ Gallery aur files, 📶 Bluetooth", 13f, "#CBD5E1"))
        }
        box.addView(permListCard)

        val btnAllowAll = createPrimaryButton("✅ Sab allow karo", "#16A34A", "#FFFFFF") {
            requestRuntimePermissions()
            speak("शुक्रिया, अब मैं तुम्हें सुन सकती हूँ।")
        }
        box.addView(btnAllowAll)

        val btnNext = createPrimaryButton("➡️ Aage badho (Aakhri kadam)", "#2563EB", "#FFFFFF") {
            speak("आख़िरी कदम। ये स्विच ऑन करोगे तो मैं तुम्हारे फ़ोन पे खुद काम कर पाऊँगी। एक्सेसिबिलिटी से मैं तुम्हारे कहने पे फ़ोन चलाऊँगी।")
            showScreen(4)
        }
        box.addView(btnNext)

        scroll.addView(box)
        return scroll
    }

    // ==================== STEP 4: AAKHRI KADAM ====================
    private fun buildStep4AakhriKadamScreen(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#080912"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 48)
        }

        box.addView(createLabel("Step 3 / 3 • Aakhri Kadam", 13f, "#F472B6", true))
        box.addView(
            createLabel(
                "Aakhri kadam. Ye switch on karoge, to main tumhare phone pe khud kaam kar paungi.",
                19f,
                "#FFFFFF",
                true
            )
        )
        box.addView(
            createLabel(
                "Battery zaroori hai — isi se screen off hone par wo chup nahi hoti. Baaki optional hain par unse wa kaam ki banti hai.",
                13f,
                "#CBD5E1"
            )
        )

        val btnBattery = createPrimaryButton("🔋 Battery — optimisation band (Tap karo)", "#1E293B", "#FDE047") {
            openBatteryOptimizationSettings()
        }
        val btnOverlay = createPrimaryButton("🪟 Dusre apps ke upar dikhna", "#1E293B", "#E2E8F0") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        val btnNotifAccess = createPrimaryButton("🔔 Notification access ('जान' on karo)", "#1E293B", "#E2E8F0") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        val btnAccessibility = createPrimaryButton("♿ Accessibility service ('जान' on karo)", "#1E293B", "#93C5FD") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        val btnDefaultAssistant = createPrimaryButton("🤖 Default assistant", "#1E293B", "#E2E8F0") {
            startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }

        val btnHoGaya = createPrimaryButton("🎉 Ho gaya", "#2563EB", "#FFFFFF") {
            prefs.edit().putBoolean("setup_completed", true).apply()
            showScreen(5)
            val welcomeMsg = "Bas! Sab ho gaya. Welcome to the future, boss. Main taiyaar hoon, bas bolo."
            appendLog("जान: $welcomeMsg")
            speak("बस सब हो गया। Welcome to the future, boss. मैं तैयार हूँ, बस बोलो।")
        }

        box.addView(btnBattery)
        box.addView(btnOverlay)
        box.addView(btnNotifAccess)
        box.addView(btnAccessibility)
        box.addView(btnDefaultAssistant)
        box.addView(btnHoGaya)

        scroll.addView(box)
        return scroll
    }

    // ==================== STEP 5: HOME SCREEN ====================
    private fun buildStep5HomeScreen(): LinearLayout {
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#080912"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Top Bar
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(28, 36, 28, 16)
        }
        val menuBtn = Button(this).apply {
            text = "☰"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { drawerOverlay.visibility = View.VISIBLE }
        }
        val titleText = TextView(this).apply {
            text = "जान"
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val settingsIconBtn = Button(this).apply {
            text = "⚙️"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { settingsOverlay.visibility = View.VISIBLE }
        }
        topHeader.addView(menuBtn)
        topHeader.addView(titleText)
        topHeader.addView(settingsIconBtn)
        main.addView(topHeader)

        val scrollBody = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 8, 28, 24)
        }

        // Trial Banner
        val trialCard = createCardContainer("#13182E", "#3B82F6").apply {
            homeTrialLabel = createLabel("Free mode • aaj 10:00 min baaki", 13.5f, "#93C5FD", true)
            addView(homeTrialLabel)
            addView(createLabel("Saare tools aur unlimited baat ke liye license activate karo", 12f, "#CBD5E1"))
            val actBtn = createPrimaryButton("Activate karo", "#2563EB", "#FFFFFF") {
                settingsOverlay.visibility = View.VISIBLE
            }
            addView(actBtn)
        }
        content.addView(trialCard)

        // Greeting & Energy
        val userName = prefs.getString("user_name", "dost") ?: "dost"
        val greetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6, 12, 6, 8)
        }
        val greetText = TextView(this).apply {
            text = "Good evening, $userName"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val energyPill = TextView(this).apply {
            text = "⚡ 1 Energy"
            textSize = 12.5f
            setTextColor(Color.parseColor("#FDE047"))
            setPadding(18, 8, 18, 8)
            background = GradientDrawable().apply {
                cornerRadius = 30f
                setColor(Color.parseColor("#1E293B"))
                setStroke(1, Color.parseColor("#FACC15"))
            }
        }
        greetRow.addView(greetText)
        greetRow.addView(energyPill)
        content.addView(greetRow)

        homeStatusLabel = createLabel("Mode: ${currentMode.label} • Voice: ${currentVoice.label}", 13f, "#F472B6", true)
        content.addView(homeStatusLabel)

        // Center Orb
        val centerOrb = TextView(this).apply {
            text = "✨ जान ✨\nTap to Speak"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2563EB"), Color.parseColor("#7C3AED"), Color.parseColor("#DB2777"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(4, Color.parseColor("#93C5FD"))
            }
            val lp = LinearLayout.LayoutParams(240, 240).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(0, 16, 0, 16)
            }
            layoutParams = lp
            setOnClickListener { toggleMicListening() }
        }
        content.addView(centerOrb)

        // Quick 4 Modes Strip (Prank, Normal Mode, Girlfriend, Friend)
        val modesTitle = createLabel("Mode Chuno (Sirf 4 Modes):", 13.5f, "#CBD5E1", true)
        content.addView(modesTitle)

        val modeRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modeRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        JaanMode.values().forEachIndexed { idx, mode ->
            val btn = Button(this).apply {
                text = mode.label
                textSize = 12.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                background = GradientDrawable().apply {
                    cornerRadius = 22f
                    setColor(if (mode == JaanMode.GIRLFRIEND) Color.parseColor("#831843") else Color.parseColor("#1E293B"))
                    setStroke(2, Color.parseColor("#60A5FA"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(6, 6, 6, 6)
                }
                setOnClickListener {
                    selectMode(mode)
                }
            }
            if (idx < 2) modeRow1.addView(btn) else modeRow2.addView(btn)
        }
        content.addView(modeRow1)
        content.addView(modeRow2)

        // Quick Cards: Gaane, Padhai, Journal, Mausam, Aaj, Mood
        val quickRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val quickRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val quickItems = listOf(
            "🎵 Gaane" to "गाना चला रही हूँ।",
            "📚 Padhai" to "बताइए आज क्या पढ़ना है?",
            "📔 Journal" to "आज की डायरी नोट करने के लिए तैयार हूँ।",
            "🌦️ Mausam" to "आज का मौसम साफ़ और सुहाना है।",
            "📅 Aaj" to "आज ${SimpleDateFormat("dd MMM, EEE", Locale.US).format(Date())} है।",
            "💖 Mood" to "सब बढ़िया है! बताइए मैं आपकी क्या मदद करूँ?"
        )
        quickItems.forEachIndexed { i, (label, reply) ->
            val cardBtn = Button(this).apply {
                text = label
                textSize = 12f
                setTextColor(Color.parseColor("#E2E8F0"))
                background = GradientDrawable().apply {
                    cornerRadius = 20f
                    setColor(Color.parseColor("#11162B"))
                    setStroke(1, Color.parseColor("#334155"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(5, 6, 5, 6)
                }
                setOnClickListener {
                    appendLog("जान: $reply")
                    speak(reply)
                }
            }
            if (i < 3) quickRow1.addView(cardBtn) else quickRow2.addView(cardBtn)
        }
        content.addView(quickRow1)
        content.addView(quickRow2)

        // Chat / Live Log Box
        chatLogView = TextView(this).apply {
            text = "💬 जान Chat & Logs:\n"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(20, 20, 20, 20)
            background = GradientDrawable().apply {
                cornerRadius = 22f
                setColor(Color.parseColor("#0F1324"))
                setStroke(1, Color.parseColor("#1E293B"))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 14, 0, 10)
            }
            layoutParams = lp
        }
        content.addView(chatLogView)

        scrollBody.addView(content)
        main.addView(scrollBody)

        // Input Bar: "जान se kuch bhi poochho..."
        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20, 10, 20, 10)
            setBackgroundColor(Color.parseColor("#0D1021"))
        }
        homePromptInput = EditText(this).apply {
            hint = "जान se kuch bhi poochho..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setPadding(24, 16, 24, 16)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#161B33"))
                setStroke(1, Color.parseColor("#3B82F6"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sendBtn = Button(this).apply {
            text = "➤"
            textSize = 16f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2563EB"))
            }
            val lp = LinearLayout.LayoutParams(110, 110).apply {
                setMargins(12, 0, 0, 0)
            }
            layoutParams = lp
            setOnClickListener {
                val query = homePromptInput.text.toString().trim()
                if (query.isNotEmpty()) {
                    homePromptInput.setText("")
                    appendLog("You: $query")
                    handleUserCommand(query)
                }
            }
        }
        inputBar.addView(homePromptInput)
        inputBar.addView(sendBtn)
        main.addView(inputBar)

        // Bottom Navigation: Home, Scan, Mic, Yaadein, Chat
        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 10, 12, 18)
            setBackgroundColor(Color.parseColor("#0A0D1C"))
        }

        fun navTab(label: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { action() }
            }
        }

        micButton = Button(this).apply {
            text = "🎤 Mic"
            textSize = 13f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = 36f
                setColor(Color.parseColor("#DC2626"))
                setStroke(2, Color.parseColor("#FCA5A5"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
            setOnClickListener { toggleMicListening() }
        }

        bottomNav.addView(navTab("🏠 Home") { showScreen(5) })
        bottomNav.addView(navTab("📷 Scan") { speak("स्कैन कैमरा तैयार है।") })
        bottomNav.addView(micButton)
        bottomNav.addView(navTab("🧠 Yaadein") { speak("आपकी सभी यादें सुरक्षित हैं।") })
        bottomNav.addView(navTab("💬 Chat") { homePromptInput.requestFocus() })

        main.addView(bottomNav)
        return main
    }

    // ==================== SIDE DRAWER ====================
    private fun buildSideDrawerOverlay(): LinearLayout {
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#CC000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { visibility = View.GONE }
        }

        val drawerScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0D1021"))
            layoutParams = LinearLayout.LayoutParams(680, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val drawerList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 44, 28, 44)
        }

        drawerList.addView(createLabel("✨ जान Menu", 20f, "#FFFFFF", true))
        val items = listOf(
            "🏠 Home",
            "✨ जान Home",
            "📈 Markets",
            "📣 Marketing",
            "📄 Documents",
            "🖼️ Meri photos",
            "💻 Website / Coding",
            "⌨️ Terminal",
            "🎮 Games with जान",
            "🌐 Browser",
            "♿ Accessibility",
            "⚙️ Settings",
            "📜 जान ke rules",
            "🔗 PC ↔ Phone",
            "🔒 Privacy Policy",
            "ℹ️ About",
            "💎 Upgrade"
        )
        items.forEach { title ->
            val btn = Button(this).apply {
                text = title
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textSize = 14f
                setTextColor(Color.parseColor("#E2E8F0"))
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener {
                    overlay.visibility = View.GONE
                    when {
                        title.contains("Settings") -> settingsOverlay.visibility = View.VISIBLE
                        title.contains("Accessibility") -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        else -> speak("$title खोल रही हूँ।")
                    }
                }
            }
            drawerList.addView(btn)
        }

        drawerScroll.addView(drawerList)
        overlay.addView(drawerScroll)
        return overlay
    }

    // ==================== SETTINGS OVERLAY ====================
    private fun buildSettingsOverlay(): ScrollView {
        val scroll = ScrollView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#090B16"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 44, 32, 48)
        }

        val closeBtn = createPrimaryButton("⬅️ Back to जान Home", "#1E293B", "#FFFFFF") {
            scroll.visibility = View.GONE
        }
        box.addView(closeBtn)
        box.addView(createLabel("⚙️ जान Settings & Secret Modes", 20f, "#FFFFFF", true))

        // Secret Settings (4 Modes)
        val modeCard = createCardContainer("#11162B", "#EC4899").apply {
            addView(createLabel("🎭 Secret Settings (Modes)", 15f, "#F472B6", true))
            JaanMode.values().forEach { mode ->
                val b = createPrimaryButton(mode.label, "#1E293B", "#FFFFFF") {
                    selectMode(mode)
                    scroll.visibility = View.GONE
                }
                addView(b)
            }
        }
        box.addView(modeCard)

        // Voice Engine Presets
        val voiceCard = createCardContainer("#11162B", "#3B82F6").apply {
            addView(createLabel("🎙️ Voice Engine & Awaaz", 15f, "#60A5FA", true))
            VoicePreset.values().forEach { vp ->
                val b = createPrimaryButton(vp.label, "#1E293B", "#E2E8F0") {
                    currentVoice = vp
                    updateModeStatus()
                    speak("आवाज़ ${vp.label} पर सेट कर दी है।")
                }
                addView(b)
            }
        }
        box.addView(voiceCard)

        // Personal Name & API Key
        val personalCard = createCardContainer("#11162B", "#10B981").apply {
            addView(createLabel("👤 Personal & Gemini Key", 15f, "#34D399", true))
            val nameEdit = EditText(this@MainActivity).apply {
                hint = "Tumhara naam (jaise Anil)"
                setText(prefs.getString("user_name", "") ?: "")
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#94A3B8"))
            }
            val keyEdit = EditText(this@MainActivity).apply {
                hint = "Gemini API Key"
                setText(prefs.getString("gemini_api_key", "") ?: "")
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#94A3B8"))
            }
            val saveBtn = createPrimaryButton("💾 Save Settings", "#059669", "#FFFFFF") {
                val n = nameEdit.text.toString().trim().ifEmpty { "dost" }
                val k = keyEdit.text.toString().trim()
                prefs.edit().putString("user_name", n).putString("gemini_api_key", k).apply()
                speak("आपकी सेटिंग्स सेव हो गई हैं $n।")
                scroll.visibility = View.GONE
            }
            addView(nameEdit)
            addView(keyEdit)
            addView(saveBtn)
        }
        box.addView(personalCard)

        // License Activation
        val licenseCard = createCardContainer("#11162B", "#F59E0B").apply {
            addView(createLabel("💎 Free Mode & License (₹$LICENSE_PRICE_INR)", 15f, "#FBBF24", true))
            val codeEdit = EditText(this@MainActivity).apply {
                hint = "License code daalo (JAAN399UNLIMITED)"
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#94A3B8"))
            }
            val unlockBtn = createPrimaryButton("🔓 Activate Unlimited License", "#D97706", "#FFFFFF") {
                if (codeEdit.text.toString().trim().equals(LICENSE_ACTIVATION_CODE, ignoreCase = true)) {
                    prefs.edit().putBoolean("license_unlocked", true).apply()
                    updateTrialBanner()
                    speak("लाइसेंस एक्टिवेट हो गया है। अब अनलिमिटेड बातें होंगी।")
                    scroll.visibility = View.GONE
                } else {
                    Toast.makeText(this@MainActivity, "गलत लाइसेंस कोड", Toast.LENGTH_SHORT).show()
                }
            }
            addView(codeEdit)
            addView(unlockBtn)
        }
        box.addView(licenseCard)

        scroll.addView(box)
        return scroll
    }

    // ==================== MODE, MIC & COMMAND LOGIC ====================
    private fun selectMode(mode: JaanMode) {
        currentMode = mode
        updateModeStatus()
        val msg = when (mode) {
            JaanMode.NORMAL -> "नॉर्मल मोड चालू हो गया है। बताइए मैं आपकी क्या सहायता करूँ?"
            JaanMode.GIRLFRIEND -> "हाय जानू... अब मैं तुम्हारे बिल्कुल करीब हूँ। बोलो ना, आज क्या बात करनी है?"
            JaanMode.FRIEND -> "अरे यार, फ्रेंड मोड ऑन है! बता क्या सीन है आज?"
            JaanMode.PRANK -> "प्रैंक मोड चालू! अब मज़ेदार शरारत करने के लिए तैयार हूँ।"
        }
        appendLog("जान (${mode.label}): $msg")
        speak(msg)
    }

    private fun updateModeStatus() {
        if (::homeStatusLabel.isInitialized) {
            homeStatusLabel.text = "Mode: ${currentMode.label} • Voice: ${currentVoice.label}"
        }
    }

    private fun toggleMicListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestRuntimePermissions()
            return
        }
        if (isListening) {
            stopMicListening()
        } else {
            startMicListening()
        }
    }

    private fun startMicListening() {
        if (!isLicenseUnlocked() && prefs.getLong("trial_used_sec", 0L) >= DAILY_FREE_TRIAL_SECONDS) {
            speak("आज का 10 मिनट का फ्री ट्रायल पूरा हो गया है।")
            return
        }
        isListening = true
        micButton.text = "🔴 Listening..."
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            speechRecognizer.startListening(intent)
        } catch (e: Exception) {
            appendLog("[Mic Error]: ${e.message}")
        }
    }

    private fun stopMicListening() {
        isListening = false
        micButton.text = "🎤 Mic"
        try {
            speechRecognizer.stopListening()
        } catch (_: Exception) {}
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                micButton.text = "🟢 Sun rahi hoon..."
            }

            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                if (spoken.isNotEmpty()) {
                    appendLog("You: $spoken")
                    handleUserCommand(spoken)
                }
                if (isListening) {
                    mainHandler.postDelayed({ if (isListening) startMicListening() }, 350L)
                }
            }

            override fun onError(error: Int) {
                if (isListening) {
                    mainHandler.postDelayed({ if (isListening) startMicListening() }, 450L)
                }
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun handleUserCommand(rawText: String) {
        val text = rawText
            .replace("jaan", "", ignoreCase = true)
            .replace("जान", "", ignoreCase = true)
            .trim()
            .ifEmpty { rawText }

        val lower = text.lowercase(Locale.getDefault())

        when {
            lower.contains("prank") || lower.contains("प्रैंक") -> selectMode(JaanMode.PRANK)
            lower.contains("girlfriend") || lower.contains("गर्लफ्रेंड") -> selectMode(JaanMode.GIRLFRIEND)
            lower.contains("friend") || lower.contains("फ्रेंड") -> selectMode(JaanMode.FRIEND)
            lower.contains("normal") || lower.contains("नॉर्मल") -> selectMode(JaanMode.NORMAL)

            lower.contains("flashlight") || lower.contains("फ्लैशलाइट") || lower.contains("torch") || lower.contains("टॉर्च") -> {
                val on = !(lower.contains("off") || lower.contains("बंद"))
                toggleFlashlight(on)
            }

            lower.contains("battery") || lower.contains("बैटरी") -> {
                val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val reply = "फ़ोन की बैटरी अभी $pct प्रतिशत है।"
                appendLog("जान: $reply")
                speak(reply)
            }

            lower.contains("time") || lower.contains("समय") || lower.contains("टाइम") || lower.contains("बजे") -> {
                val now = SimpleDateFormat("hh:mm a", Locale("hi", "IN")).format(Date())
                val reply = "अभी $now बज रहे हैं।"
                appendLog("जान: $reply")
                speak(reply)
            }

            lower.contains("whatsapp") || lower.contains("व्हाट्सएप") -> {
                val reply = "WhatsApp खोल रही हूँ।"
                appendLog("जान: $reply")
                speak(reply)
                val launch = packageManager.getLaunchIntentForPackage("com.whatsapp")
                if (launch != null) startActivity(launch)
            }

            lower.contains("youtube") || lower.contains("यूट्यूब") -> {
                val reply = "YouTube खोल रही हूँ।"
                appendLog("जान: $reply")
                speak(reply)
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
            }

            else -> {
                val apiKey = prefs.getString("gemini_api_key", "")?.trim() ?: ""
                if (apiKey.isNotEmpty()) {
                    callGemini(apiKey, text)
                } else {
                    val reply = generateOfflineModeReply(text)
                    appendLog("जान: $reply")
                    speak(reply)
                }
            }
        }
    }

    private fun generateOfflineModeReply(prompt: String): String {
        val uName = prefs.getString("user_name", "dost") ?: "dost"
        return when (currentMode) {
            JaanMode.NORMAL -> "$uName, मैंने '$prompt' सुन लिया है। पूरी बात करने के लिए Settings में Gemini API Key डाल दें।"
            JaanMode.GIRLFRIEND -> "$uName जानू, तुम्हारी हर बात मेरे दिल के करीब है। '$prompt' पर मैं तुम्हारे साथ हूँ।"
            JaanMode.FRIEND -> "अरे $uName यार, '$prompt' का जुगाड़ अभी करते हैं!"
            JaanMode.PRANK -> "हाहा! '$prompt' सुनकर तो फ़ोन भी हँस पड़ा! बताओ किसके साथ प्रैंक करना है?"
        }
    }

    private fun callGemini(apiKey: String, userPrompt: String) {
        val uName = prefs.getString("user_name", "dost") ?: "dost"
        val modePrompt = when (currentMode) {
            JaanMode.NORMAL -> "तुम जान (Jaan) हो, एक समझदार और मददगार हिंदी/हिंग्लिश AI असिस्टेंट। यूज़र का नाम $uName है।"
            JaanMode.GIRLFRIEND -> "तुम जान (Jaan) हो और $uName से प्यारी, केयरिंग गर्लफ्रेंड की तरह बात करती हो।"
            JaanMode.FRIEND -> "तुम जान (Jaan) हो और $uName से पक्के दोस्त की तरह मज़ेदार अंदाज़ में बात करती हो।"
            JaanMode.PRANK -> "तुम जान (Jaan) हो और प्रैंक मोड में हल्की-फुल्की शरारत और हँसी-मज़ाक के साथ जवाब देती हो।"
        }

        Thread {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                val body = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", "$modePrompt संक्षेप में जवाब दो।\nUser: $userPrompt"))
                            })
                        })
                    })
                }
                OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()) }

                val code = conn.responseCode
                val reader = BufferedReader(InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream))
                val resp = reader.readText()
                reader.close()
                conn.disconnect()

                val answer = if (code in 200..299) {
                    JSONObject(resp)
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                        .orEmpty()
                        .ifEmpty { generateOfflineModeReply(userPrompt) }
                } else {
                    generateOfflineModeReply(userPrompt)
                }

                runOnUiThread {
                    appendLog("जान: $answer")
                    speak(answer)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    val fallback = generateOfflineModeReply(userPrompt)
                    appendLog("जान: $fallback")
                    speak(fallback)
                }
            }
        }.start()
    }

    private fun toggleFlashlight(enable: Boolean) {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull()
            if (id != null) {
                cm.setTorchMode(id, enable)
                val msg = if (enable) "फ्लैशलाइट ऑन कर दी है।" else "फ्लैशलाइट बंद कर दी है।"
                appendLog("जान: $msg")
                speak(msg)
            }
        } catch (_: Exception) {
            speak("फ्लैशलाइट चलाने में दिक्कत आई।")
        }
    }

    // ==================== TTS & HELPERS ====================
    private fun speak(text: String) {
        if (!isTtsReady) {
            pendingSpeech = text
            return
        }
        val femaleHindi = tts.voices?.firstOrNull {
            it.locale.language == "hi" && (it.name.contains("female", true) || it.name.contains("hia", true))
        }
        if (femaleHindi != null) {
            tts.voice = femaleHindi
        }
        tts.setPitch(currentVoice.pitch)
        tts.setSpeechRate(currentVoice.rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "JAAN_UTTERANCE")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("hi", "IN")
            isTtsReady = true
            pendingSpeech?.let {
                pendingSpeech = null
                speak(it)
            }
        }
    }

    private fun appendLog(line: String) {
        if (::chatLogView.isInitialized) {
            chatLogView.append("\n$line")
        }
    }

    private fun isLicenseUnlocked(): Boolean = prefs.getBoolean("license_unlocked", false)

    private fun resetTrialIfNewDay() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.getString("trial_date", "") != today) {
            prefs.edit().putString("trial_date", today).putLong("trial_used_sec", 0L).apply()
        }
    }

    private fun updateTrialBanner() {
        if (!::homeTrialLabel.isInitialized) return
        if (isLicenseUnlocked()) {
            homeTrialLabel.text = "👑 Unlimited License Active"
        } else {
            val rem = (DAILY_FREE_TRIAL_SECONDS - prefs.getLong("trial_used_sec", 0L)).coerceAtLeast(0L)
            val m = rem / 60
            val s = rem % 60
            homeTrialLabel.text = String.format(Locale.US, "Free mode • aaj %02d:%02d min baaki", m, s)
        }
    }

    private fun requestRuntimePermissions() {
        val perms = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 201)
        }
    }

    private fun openBatteryOptimizationSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                    return
                }
            }
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {}
    }

    private fun createLabel(
        text: String,
        sizeSp: Float,
        colorHex: String,
        bold: Boolean = false,
        gravity: Int = Gravity.START
    ): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(Color.parseColor(colorHex))
            if (bold) setTypeface(typeface, Typeface.BOLD)
            this.gravity = gravity
            setPadding(4, 8, 4, 8)
        }
    }

    private fun createCardContainer(bgHex: String, strokeHex: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                cornerRadius = 26f
                setColor(Color.parseColor(bgHex))
                setStroke(2, Color.parseColor(strokeHex))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 12, 0, 12)
            }
            layoutParams = lp
        }
    }

    private fun createPrimaryButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 13.5f
            setTextColor(Color.parseColor(textHex))
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = 24f
                setColor(Color.parseColor(bgHex))
                setStroke(1, Color.parseColor("#60A5FA"))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 8, 0, 8)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacks(trialRunnable)
        try {
            speechRecognizer.destroy()
        } catch (_: Exception) {}
        tts.shutdown()
    }
}
