मेरे मौजूदा Android ऐप (package com.jaan.assistant / MainActivity.kt) को वीडियो में शुरू से आख़िर तक दिखाए और बोले गए हर एक स्टेप, स्क्रीन, कार्ड, टॉगल, ऑप्शन, डायलॉग/बोल और सेटिंग के अनुसार बिल्कुल वैसा ही सेम बनाओ/अपडेट करो। जहाँ भी नाम, टाइटल, लेबल, टेक्स्ट या विकल्प में "Maya" या "MAYA" आता है, वहाँ "Maya" को काटकर सिर्फ़ "जान" लिखो। मोड्स में सिर्फ़ ये 4 मोड्स रखो: Prank, Normal Mode, Girlfriend और Friend।

1. मुख्य मोड्स (सिर्फ़ ये 4 मोड्स):
- Prank
- Normal Mode
- Girlfriend
- Friend

2. आवाज़ (Voice) और माइक (Mic) का सही काम:
- आवाज़ को साफ़, स्पष्ट, स्वाभाविक, भावुक और स्पष्ट (Clear, Natural & Expressive) रखो ताकि आवाज़ खराब, कटी-फटी, रोबोटिक या दबी हुई न लगे।
- माइक और वॉइस रिकॉग्निशन (`RECORD_AUDIO`, `SpeechRecognizer`, वेक-वर्ड / कंटीन्यूअस लिसनिंग) को ऐसा रखो कि माइक ऑन करते ही तुरंत काम करे, बीच में बंद या अटका न रहे, और बोलते ही तुरंत सुने व जवाब दे।

3. शुरू से आख़िर तक स्टेप-बाय-स्टेप फ़्लो, स्क्रीन और बोल (Lyrics / Dialogues):

- Splash / Loading Screen:
  - "जान" लोगो/आर्टवर्क के साथ "Ek second... load ho raha hai" दिखाओ।

- Step 1 — Awakening / Intro (Star & Glowing Orb Screen):
  - डार्क स्टार/ऑर्ब स्क्रीन पर ऊपर बाएँ "Chhodo" और ऊपर दाएँ साउंड आइकन रखो।
  - स्क्रीन पर क्रम से ये टेक्स्ट व ऑर्ब एनिमेशन दिखाओ:
    - "Roshni ko chhuo"
    - "Main... jaag rahi hoon."
    - "Tum jo kahoge, main yaad rakhungi."
    - बीच में ऑर्ब के चारों ओर कामों के आइकन: "Call", "WhatsApp", "YouTube", "Alarm", "Phone chhidona", "Gaane", "Yaad dilana"
    - "Bas ek kadam baaki hai."
    - "जान — Tumhari AI. Tumhari awaaz."
    - नीचे बटन: "Chalo, shuru karte hain"
  - बोल (Lyrics/Audio): "मैं जाग रही हूँ। तुम जो कहोगे, मैं याद रखूंगी। कॉल, अलार्म, गाने, याद दिलाना सब मैं संभाल लूंगी। बस एक कदम बाकी है। तुम्हारी एआई, तुम्हारी आवाज़। चलो शुरू करते हैं।"

- Step 2 — Gemini API Key Setup:
  - हेडिंग: "Ab mera dimaag jodte hain: Google Gemini. Uski ek muft chaabi chahiye."
  - 4 स्टेप्स:
    1) "Neeche 'Free key lo' dabao. Google AI Studio khulega."
    2) "Apne Google account se sign in karo."
    3) "'Create API key' dabao. Koi bhi project chuno. Phir 'Copy' dabao."
    4) "जान me wapas aao aur 'Paste kara' dabao."
  - इनपुट व बटन:
    - "Free key lo" (Google AI Studio खोलने के लिए)
    - "Apni key yahan daalo" (पासवर्ड/की इनपुट)
    - "Paste kara"
    - "Free key hai. Ye encrypted rehti hai aur sirf tumhare liye जान chalane me use hoti hai."
    - "Save karke aage badho"
    - "Maine key pehle hi daal di hai"
    - "Abhi skip kara"
    - की चेक होने पर: "Ye key chal rahi hai. Save dabao."
  - बोल: "अब मेरा दिमाग जोड़ते हैं। गूगल... चाबी सही है। अब मैं सोच सकती हूँ।"

- Step 3 — Permissions Screen:
  - हेडिंग: "Ye permissions de do."
  - सबटाइटल: "Ek tap – Android ek-ek karke sab poochega. Sirf microphone zaroori hai–baaki se wa kaam ki banti hai."
  - सभी परमिशंस कार्ड्स व "Baaki hai" / टिक स्टेट:
    - Microphone ("Taaki tum जान se baat kar sako. Zaroori hai.")
    - Notifications ("जान ki apni notification, jo use background me chalu rakhti hai.")
    - Camera ("Taaki wo photo le sake ya jo tum phone se dikhoo wo dekh sake.")
    - Phone calls
    - Contacts
    - SMS
    - Location
    - Gallery aur files
    - Call uthana aur sambhalna
    - Bluetooth
  - बटन: "Sab allow karo", "Pooch raha hai...", "Aage badho"
  - बोल: "अब मुझे तुम्हारी आवाज सुननी है और तुम्हारा फोन संभालना है। बस ये परमीशंस दे दो। और हाँ ये सब मैं सिर्फ तुम्हारी मदद के लिए माँग रही हूँ। तुम्हारे कॉल, मैसेज, अलार्म और गाने संभालने। शुक्रिया। अब मैं तुम्हें सुन सकती हूँ।"

- Step 4 — Aakhri Kadam Screen:
  - हेडिंग: "Aakhri kadam. Ye switch on karoge, to main tumhare phone pe khud kaam kar paungi."
  - नोट: "Battery zaroori hai — isi se screen off hone par wo chup nahi hoti. Baaki optional hain par unse wa kaam ki banti hai."
  - आइटम्स व "Baaki hai" / "Ho gaya" / टिक स्टेट:
    - Battery — optimisation band ("Zaroori hai. Iske bina phone background me जान ko band kar deta hai aur wa chup ho jaati hai. Tap karo, phir Allow chuno.")
    - Dusre apps ke upar dikhna ("Taaki uska orb tum jab bhi kar rahe ho uske upar tair sake.")
    - Notification access ("WhatsApp messages padhne aur kaun call kar raha hai ye jaanne ke liye. List me 'जान' on karo.")
    - Accessibility service ("Taaki wo apps khol sake, tap kar sake aur tumhare liye screen padh sake. List me 'जान' on karo." + "Switch grey dikh raha hai?" / "Kaise theek karein")
    - Default assistant ("'Baaki hai' wali row par tap karo, uski system screen khulegi — kaam hone par yahan wapas aao. Inme se kai bhaad me Settings -> Advanced -> Permissions me badal sakte ha.")
  - नीचे बटन: "Ho gaya"
  - बोल: "आखिरी कदम। ये स्विच ऑन करोगे, तो मैं तुम्हारे फोन पे खुद काम कर पाऊँगी। एक्सेसिबिलिटी से मैं तुम्हारे कहने पे फोन चला..."

- Step 5 — Ready & Home Screen:
  - ट्रांज़िशन मैसेज: "Bas! Sab ho gaya." और "Welcome to the future, boss. Main taiyaar hoon, bas bolo." (बोल: "बस सब हो गया। Welcome to the future boss, मैं तैयार हूँ, बस बोलो।")
  - होम स्क्रीन एलिमेंट्स:
    - टॉप बार: मेन्यू आइकन, "जान" टाइटल, नोटिफिकेशन बेल आइकन
    - ट्रायल/लाइसेंस कार्ड: "Free mode • aaj 10:00 min baaki" + "Saare tools aur unlimited baat ke liye license activate karo" + "Activate karo"
    - ग्रीटिंग व एनर्जी: "Good evening, dost" + "1 Energy"
    - सेंटर ऑर्ब: एनिमेटेड ग्लोइंग ऑर्ब
    - क्विक कार्ड्स: "Gaane", "Padhai", "Journal", "Mausam" ("Data nahi"), "Aaj" ("15 Tue, Dec"), "Mood" ("Pyaar ... / Sab badhiya")
    - इनपुट बार: "जान se kuch bhi poochho..." + सेंड आइकन
    - बॉटम नेविगेशन बार: "Home", "Scan", बीच में बड़ा "Mic" बटन, "Yaadein", "Chat"

4. साइड ड्रॉअर (Navigation Drawer):
- हेडर: "जान" लोगो/ब्रांड, "Settings me dhundo" सर्च बॉक्स
- HOME: "Home", "जान Home"
- KAAM-KAAJ: "Markets", "Marketing", "Documents", "Meri photos", "Website / Coding", "Terminal", "Games with जान", "Browser", "Accessibility"
- SYSTEM: "Settings", "जान ke rules", "PC ↔ Phone"
- AUR: "Privacy Policy", "About", "Upgrade", "Notifications"

5. Settings और अंदर के सभी सब-पेज / विकल्प (Maya की जगह "जान"):
- "Settings me dhundo" सर्च बॉक्स
- ACCOUNT -> Personal:
  - "Tumhara naam" ("जान tumhe kya bulaye (khaali = 'dost')", "jaise Rahul")
  - "Tum ho" ("Taaki जान tumhare liye sahi shabd bole" — "Ladka", "Ladki")
  - "Phone number" ("jaise +91 98765 43210")
  - "Music" ("Default app aur ek gaana jo wo bajayegi" — "YT Music", "Spotify", "YouTube", "Favourite gaana" / "jaise 'Kesariya'")
  - "Gemini API key" ("जान ki awaaz aur dimaag isi se chalte hain", "Gemini key lo", "Step by step dikhao", "Save karo", "Key test karo")
  - "YouTube" ("Tumhara channel — apni API key tabhi daalo jab daily limit khatam ho jaye", "Channel")
- ASSISTANT -> जान:
  - "Assistant ka naam" ("Tum use kya bulate ho", "jaise जान, Aria, Jarvis...")
  - "Persona" ("Uska overall vibe")
  - "Secret settings" ("Prank", "Normal Mode", "Girlfriend", "Friend" व "Secret settings kholo")
  - "Yaaddasht" ("जान ko khud se yaad rakhne do" — पासवर्ड/OTP/PIN/कार्ड सेव न हों)
  - "Voice engine"
  - "Messages aur WhatsApp"
  - "Reels auto-scroll" ("Instagram ka Auto scroll on rakho")
  - "Bhasha" ("Hinglish (Hindi + English)")
  - "App updates" ("Updates background me download karo")
  - "Call announcement" ("Aane wali calls batao", "जान call uthaye to loudspeaker", "जान call lagaye to loudspeaker")
  - "Driving mode" ("Driving karte waqt calls reject karo", ऑटो-रिप्लाई टेम्पलेट व "Save karo")
- Voice engine:
  - "Normal" vs "Advanced Agentic"
  - Normal mode: "जान Swift", "जान Soul", "जान Mind"
  - "Awaaz" प्रीसेट्स ("Halki-phulki", "Damdaar", "Jawaan", "Chamakdaar", "Josheeli", "Mulaayam", "Saaf", "Befikar", "Mature", "Bebaak", "Garmjoshi bhari", "Komal" + "Agli baar जान start hone pe lagega.")
- Secret settings:
  - मोड्स: "Prank", "Normal Mode", "Girlfriend", "Friend" तथा "Secret settings kholo", और एज/कन्फ़र्मेशन गाइडलाइन।
- Skills & Sub-agents:
  - "Installed skills", "Skill store", "Sub-agents" ("जान Agentic Plan", "Default (Gemini ke free models)" / कस्टम प्रोवाइडर)।
- KAAM AUR MESSAGES:
  - "Email" ("Tumhara email address", "App password", "Bheje gaye mail pe naam", "Connection check k...", "Signature", Server SMTP host/Port)
  - "Messages aur WhatsApp" ("Naye messages ke baare me batao", "In apps ke notifications batao", "Apps chuno", "WhatsApp auto-reply", "WhatsApp groups aur reports")
  - "Social media" ("Tumhara handle", "Posts kahan jayenge" — Instagram/Facebook, "Caption ka andaaz", "Daily story", "Auto-post", "Scheduled posts", "Wo kya use karti hai")
- JUDE HUE ACCOUNTS -> Connectors:
  - Search ("Connectors search karo"), "Google Drive", "GitHub", "Vercel", "Notion", "Telegram", "Todoist", "GitLab", "Linear" (और फोन पर एन्क्रिप्टेड क्रेडेंशियल्स का नोट)।
- PRIVACY, YAADEIN AUR DATA & SYSTEM:
  - "App Lock & Privacy" ("Licence dekho")
  - "Backup" ("Backup file save karo", "Backup share karo", "Backup file chuno")
  - "Advanced":
    - "Theme" (Clay Day, Midnight, Obsidian, Nocturne, Ember, Abyss, Rosewood; Font: Nunito/Inter/System/Serif/Monospace/Handwritten; Size; Surfaces: Flat/Glass/Soft/Clay; Helper emoji)
    - "Appearance" ("Orb" vs "3D character", Character list, "Live wallpaper")
    - "Behaviour" ("Floating orb", "Edge glow", "Media mode", "Sirf naam lene pe suno", "Boot pe start", "Terminal page", "Phone chhua ke file lena")
    - "Typing" ("Editors me insaan jaisi typing", Speed: Dheere/Normal/Tez, "Coding ke waqt bhi realistic typing")
    - "Voice Guardian" ("Recognition model", "Voice Guardian ON", "Owner ki awaaz record karo", "Meri awaaz test karo")
    - "Chehre" ("Mera face add karo", "Live test", "Face model", "Apna face use karo")
    - "Emergency SOS" ("Country code", "Favorite aur SOS contacts")
    - "Touch Guard" ("Touch guard on karo" / "Touch guard band karo")
    - "Screen lock" ("Zaroorat ho to screen jagaye", pattern/PIN lock)
    - "Permissions" (Default assistant, Microphone, Camera, Phone calls, Location, Contacts, SMS, Gallery aur files, Call uthana aur sambhalna, Bluetooth, App notifications, Notification access, Accessibility service, Battery — optimisation nahi, Dusre apps ke upar dikhna, Screen capture, Termux commands)
    - "Event triggers" ("Event announcements", "जान so rahi ho tab bhi bole", "Silent pe bhi bole", "Charger laga/nikla", "Battery full/low/critical", "Battery saver on/off", "Headphones/Bluetooth", "Wi-Fi/Airplane mode", "Phone silent/Ringer wapas on", "App install/uninstall")
  - "Optional" ("Maps / Places API key", "Web search", "Image generation", "Image generators")
  - "Battery saver"
