package com.example.ui

data class AppCopy(val isBangla: Boolean) {
    val appTitle: String get() = "SimTalk"
    val offlineBadge: String get() = if (isBangla) "ইন্টারনেট ছাড়া • সিম নেটওয়ার্ক" else "0 MB DATA • SIM NETWORK"

    val navChannels: String get() = if (isBangla) "চ্যানেল" else "Channels"
    val navDialer: String get() = if (isBangla) "সিম কল" else "SIM Call"
    val navHistory: String get() = if (isBangla) "কল লগ" else "History"
    val navRadio: String get() = if (isBangla) "রেডিও" else "Radio"

    val heroHeadline: String
        get() = if (isBangla) "অ্যাপ-টু-অ্যাপ অফলাইন সিম কথা" else "App-to-App Offline SIM Link"
    val heroSubhead: String
        get() = if (isBangla) "ওয়াইফাই বা মোবাইল ডাটা ছাড়াই সরাসরি সিম নেটওয়ার্কে ভয়েস কল, PTT ও মেসেজ করুন।"
        else "Real-time cellular voice calls, push-to-talk, and packet messaging with zero internet."

    val peersSectionTitle: String get() = if (isBangla) "অফলাইন পেয়ার চ্যানেল" else "Offline Peer Channels"
    val addPeer: String get() = if (isBangla) "নতুন নম্বর" else "Add Peer"
    val quickCall: String get() = if (isBangla) "সিম কল করুন" else "SIM Voice Call"
    val enablePermissions: String get() = if (isBangla) "সিম ও ভয়েস অনুমতি দিন" else "Enable SIM & Voice"
    val permissionsNotice: String
        get() = if (isBangla) "সরাসরি সিম কল, সিগন্যাল ও অফলাইন অ্যাপ-টু-অ্যাপ প্যাকেট পাঠাতে ফোন, SMS ও মাইক অনুমতি প্রয়োজন।"
        else "Grant Phone, SMS, and Mic permissions to read SIM signal, place direct calls, and exchange offline packets."

    val noSimDetected: String
        get() = if (isBangla) "সক্রিয় সিম পাওয়া যায়নি বা অনুমতি বাকি আছে" else "No active SIM detected or permission pending"
    val noTelephonyHardware: String
        get() = if (isBangla) "এই ডিভাইসে সিম টেলিফোনি হার্ডওয়্যার নেই" else "Telephony radio hardware unavailable on this device"

    val emptyPeersTitle: String
        get() = if (isBangla) "এখনো কোনো অফলাইন পেয়ার নেই" else "No Offline Peers Added Yet"
    val emptyPeersBody: String
        get() = if (isBangla) "যার সাথে সিম নেটওয়ার্কে কথা বলতে চান তার নাম ও নম্বর যোগ করুন।"
        else "Add a contact's phone number to start offline SIM voice calls, PTT talkie, and instant messages."

    val dialerHint: String get() = if (isBangla) "নম্বর লিখুন..." else "Enter SIM number..."
    val sendRingAlert: String get() = if (isBangla) "রিং এলার্ট" else "Ring Alert"
    val openChannel: String get() = if (isBangla) "মেসেজ/PTT" else "Open Talkie"

    val pttHoldLabel: String get() = if (isBangla) "ট্যাপ করে কথা বলুন (PTT)" else "Tap to Speak (PTT)"
    val pttListeningLabel: String get() = if (isBangla) "শুনছি... কথা বলুন" else "Listening... Speak now"
    val messageHint: String get() = if (isBangla) "সিম দিয়ে অফলাইন মেসেজ লিখুন..." else "Message via SIM (no internet)..."
    val emptyChatHint: String
        get() = if (isBangla) "নিচের PTT মাইক ব্যবহার করুন অথবা অফলাইন সিম মেসেজ পাঠান।"
        else "Tap PTT mic to talk or send an instant offline SIM packet below."

    val callHistoryEmpty: String
        get() = if (isBangla) "কোনো সিম কল রেকর্ড নেই" else "No SIM Voice Calls Recorded"
    val clearAll: String get() = if (isBangla) "সব মুছুন" else "Clear All"

    val settingsSimCards: String get() = if (isBangla) "সক্রিয় সিম কার্ড ও সিগন্যাল" else "Active SIM Radios"
    val settingsWalkie: String get() = if (isBangla) "ওয়াকি-টকি ও ভয়েস" else "Walkie-Talkie & Audio"
    val settingsAutoSpeak: String get() = if (isBangla) "আসা PTT মেসেজ পড়ে শোনান (TTS)" else "Auto-Speak Incoming PTT (Offline TTS)"
    val settingsChirp: String get() = if (isBangla) "রেডিও চিপ ও রিং শব্দ" else "Radio Squelch & Ring Chime"
    val settingsLanguage: String get() = if (isBangla) "অ্যাপের ভাষা (EN / বাংলা)" else "App Language (EN / বাংলা)"
    val settingsTheme: String get() = if (isBangla) "থিম মোড" else "Appearance Theme"

    val pickFromContacts: String get() = if (isBangla) "ফোন কন্টাক্ট থেকে নিন" else "Pick Phone Contact"
    val nameLabel: String get() = if (isBangla) "নাম" else "Display Name"
    val phoneLabel: String get() = if (isBangla) "মোবাইল নম্বর" else "Phone Number"
    val saveLabel: String get() = if (isBangla) "সংরক্ষণ করুন" else "Save Peer"
    val cancelLabel: String get() = if (isBangla) "বাতিল" else "Cancel"

    val tabMessaging: String get() = if (isBangla) "মেসেজিং" else "Messaging"
    val tabPushToTalk: String get() = if (isBangla) "পুশ-টু-টক" else "Push-to-Talk"
    val tabSimSignal: String get() = if (isBangla) "সিম সিগন্যাল" else "SIM Signal"

    val pttTargetLabel: String get() = if (isBangla) "টার্গেট নম্বর বা পেয়ার" else "Target Peer / Number"
    val pttChannelTitle: String get() = if (isBangla) "অফলাইন PTT ভয়েস চ্যানেল" else "Offline PTT Voice Channel"
    val pttChannelSubtitle: String
        get() = if (isBangla) "কথা বলে সরাসরি সিম নেটওয়ার্কে অডিও-টেক্সট পাঠান"
        else "Transmit live voice-to-SIM packets & hear incoming replies aloud"
    val pttRecentLogTitle: String get() = if (isBangla) "সাম্প্রতিক PTT ট্রান্সমিশন" else "Recent PTT Transmissions"
    val pttEmptyLog: String
        get() = if (isBangla) "এখনো কোনো PTT ভয়েস প্যাকেট পাঠানো বা পাওয়া হয়নি"
        else "No PTT voice transmissions yet. Select a target and tap the mic."

    val signalMonitorTitle: String get() = if (isBangla) "রিয়েল-টাইম সিম সিগন্যাল মনিটর" else "Real-Time SIM Signal Monitor"
    val radioStatusLabel: String get() = if (isBangla) "রেডিও কল স্টেট" else "Call Radio State"
    val hardwareReadyLabel: String get() = if (isBangla) "টেলিফোনি রেডিও" else "Telephony Radio"

    val navDirectory: String get() = if (isBangla) "ডিরেক্টরি" else "Directory"
    val directoryTitle: String get() = if (isBangla) "অফলাইন কন্টাক্ট ডিরেক্টরি" else "Offline Contact Directory"
    val directorySubtitle: String
        get() = if (isBangla) "কাছাকাছি পেয়ার সিম নম্বর ও ডিভাইস অ্যালিয়াস সংরক্ষণ করুন"
        else "Save nearby peer SIM numbers & device aliases for instant offline talk"
    val directorySearchHint: String
        get() = if (isBangla) "নাম, অ্যালিয়াস বা নম্বর খুঁজুন..." else "Search name, alias, or SIM number..."
    val deviceAliasLabel: String
        get() = if (isBangla) "ডিভাইস অ্যালিয়াস / কলসাইন (ঐচ্ছিক)" else "Device Alias / Callsign (Optional)"
    val editPeerLabel: String get() = if (isBangla) "পেয়ার সম্পাদনা" else "Edit Peer"
    val quickMessageLabel: String get() = if (isBangla) "দ্রুত মেসেজ" else "Quick Msg"

    val e2eeTitle: String get() = if (isBangla) "এন্ড-টু-এন্ড এনক্রিপশন (E2EE)" else "End-to-End Encryption (E2EE)"
    val e2eeArmed: String get() = if (isBangla) "E2EE চালু" else "E2EE"
    val e2eePlain: String get() = if (isBangla) "সাধারণ" else "Plain"
    val e2eeSwitchLabel: String
        get() = if (isBangla) "AES-256-GCM অফলাইন এনক্রিপশন" else "AES-256-GCM SIM Payload Encryption"
    val e2eeSwitchDesc: String
        get() = if (isBangla) "প্রতিটি [ST:E2E:MSG] ও [ST:E2E:PTT] প্যাকেট র‍্যান্ডম IV দিয়ে এনক্রিপ্ট হবে"
        else "Encrypts outgoing [ST:E2E:MSG] and [ST:E2E:PTT] packets with a unique 96-bit IV"
    val e2eeFingerprintLabel: String get() = if (isBangla) "সেশন কী ফিঙ্গারপ্রিন্ট" else "Session Key Fingerprint"
    val e2eePassphraseHint: String
        get() = if (isBangla) "অফলাইন শেয়ার্ড পাসফ্রেজ (উভয় ফোনে)" else "Shared offline passphrase (both devices)"
    val e2eePairButton: String get() = if (isBangla) "কী পেয়ার" else "Pair Key"
    val e2eeSendEcdhButton: String
        get() = if (isBangla) "SIM-এ ECDH কী পাঠান ([ST:KEY])" else "Send ECDH Key Packet ([ST:KEY])"
    val e2eeSimSectionTitle: String
        get() = if (isBangla) "লাইভ এনক্রিপশন সিমুলেশন" else "Live Payload Simulation"
    val e2eeSimInputHint: String
        get() = if (isBangla) "টেস্ট মেসেজ লিখুন..." else "Sample plaintext payload..."
    val e2eeSimRunButton: String
        get() = if (isBangla) "এনক্রিপ্ট ও ডিক্রিপ্ট টেস্ট" else "Simulate Encrypt -> Decrypt"
    val e2eeSimLogButton: String
        get() = if (isBangla) "চ্যাটে লুপব্যাক প্যাকেট সেভ" else "Log Loopback Packet"
    val e2eeInspectWire: String get() = if (isBangla) "সাইফারটেক্সট" else "Wire Cipher"
    val e2eeHideWire: String get() = if (isBangla) "লুকান" else "Hide Wire"

    val backupSectionTitle: String
        get() = if (isBangla) "এনক্রিপ্টেড অফলাইন লগ ব্যাকআপ" else "Encrypted Log Backup & Restore"
    val backupSectionSubtitle: String
        get() = if (isBangla) "AES-256-GCM ও পাসওয়ার্ড দিয়ে মেসেজ লগ নিরাপদে ফাইল আকারে সেভ ও রিস্টোর করুন"
        else "Export and restore offline message logs & peer keys protected by PBKDF2 + AES-256-GCM"
    val backupExportAction: String get() = if (isBangla) "ব্যাকআপ এক্সপোর্ট" else "Export Backup"
    val backupRestoreAction: String get() = if (isBangla) "রিস্টোর করুন" else "Restore Backup"
    val backupPasswordLabel: String
        get() = if (isBangla) "ব্যাকআপ পাসওয়ার্ড (৬+ অক্ষর)" else "Backup Password (6+ chars)"
    val backupConfirmPasswordLabel: String
        get() = if (isBangla) "পাসওয়ার্ড নিশ্চিত করুন" else "Confirm Password"
    val backupSaveFileButton: String
        get() = if (isBangla) "এনক্রিপ্ট ও ফাইল সেভ করুন" else "Encrypt & Save File"
    val backupPickFileButton: String
        get() = if (isBangla) "ব্যাকআপ ফাইল বেছে নিন" else "Select Backup File (.stbak.json)"
    val backupDecryptRestoreButton: String
        get() = if (isBangla) "ডিক্রিপ্ট ও রিস্টোর করুন" else "Decrypt & Restore Logs"
    val backupScopeAll: String get() = if (isBangla) "সব অফলাইন লগ" else "All Offline Logs"
    val backupScopePeer: String get() = if (isBangla) "শুধু এই পেয়ার" else "This Peer Only"

    val saveToDirectoryLabel: String get() = if (isBangla) "ডিরেক্টরিতে সেভ" else "Save Peer"
    val deletePeerTitle: String get() = if (isBangla) "পেয়ার মুছে ফেলবেন?" else "Remove Saved Peer?"
    val deletePeerBody: String
        get() = if (isBangla) "এই সিম নম্বর ও তার অফলাইন মেসেজ ইতিহাস মুছে যাবে।"
        else "This will remove the saved SIM number and its offline message history from this device."
    val deleteActionLabel: String get() = if (isBangla) "মুছে ফেলুন" else "Remove"

    val walkieModeSimulator: String get() = if (isBangla) "ব্রডকাস্ট সিমুলেটর" else "Broadcast Simulator"
    val walkieModeDirectPtt: String get() = if (isBangla) "ডাইরেক্ট পেয়ার PTT" else "Direct Peer PTT"
    val walkieChannelHeader: String
        get() = if (isBangla) "সেলুলার ওয়াকি-টকি অডিও চ্যানেল" else "Cellular Walkie-Talkie Channel"
    val walkieTxIdleHint: String
        get() = if (isBangla) "ভয়েস অডিও ব্রডকাস্ট শুরু করতে চাপুন" else "Tap to Transmit Live Cellular Audio"
    val walkieTxLiveHint: String
        get() = if (isBangla) "ব্রডকাস্ট চলছে... বন্ধ করতে চাপুন" else "TRANSMITTING ON CHANNEL • Tap to Stop"
    val walkieSimulateRx: String
        get() = if (isBangla) "ইনকামিং RX সিমুলেট" else "Simulate Peer RX"
    val walkieAutoPlayLabel: String get() = if (isBangla) "অটো প্লে" else "Auto-Play RX"
    val walkieDispatchSimLabel: String
        get() = if (isBangla) "সিলেক্টেড পেয়ারে [ST:PTT] পাঠান" else "Also send [ST:PTT] SIM alert to selected peers"
    val walkieEmptyFeed: String
        get() = if (isBangla) "এখনো কোনো চ্যানেল অডিও ব্রডকাস্ট নেই। মাইক চাপুন বা Peer RX সিমুলেট করুন।"
        else "No channel broadcasts yet. Tap TX Mic to record PCM audio or Simulate Peer RX."

    val p2pCardTitle: String
        get() = if (isBangla) "বিনা খরচে ফোন-টু-ফোন সংযোগ (৳০)" else "Zero-Cost Phone-to-Phone Link"
    val p2pCardSubtitle: String
        get() = if (isBangla) "সিম ব্যালেন্স বা ইন্টারনেট ছাড়াই Wi-Fi Direct ও হটস্পটে কথা ও মেসেজ"
        else "Free messaging & Walkie voice via Wi-Fi Direct or offline Hotspot — ৳0 cost"
    val p2pZeroCostTag: String get() = if (isBangla) "০ টাকা • ফ্রি" else "৳0 FREE"
    val p2pMyIdLabel: String get() = if (isBangla) "আপনার ID" else "My P2P ID"
    val p2pGrantWifiPermButton: String
        get() = if (isBangla) "কাছের ফোন খুঁজতে Wi-Fi অনুমতি দিন" else "Allow Nearby Wi-Fi Discovery"
    val p2pScanButton: String get() = if (isBangla) "ফোন খুঁজুন" else "Scan Phones"
    val p2pHostButton: String get() = if (isBangla) "হোস্ট তৈরি" else "Host Group"
    val p2pManualIpToggle: String
        get() = if (isBangla) "অফলাইন হটস্পট IP দিয়ে যুক্ত হোন" else "Connect via Hotspot IP"
    val p2pIpHint: String get() = if (isBangla) "হোস্ট ফোনের IP (যেমন 192.168.43.1)" else "Host Phone IP (e.g. 192.168.43.1)"
    val p2pConnectLabel: String get() = if (isBangla) "যুক্ত হোন" else "Connect"
    val p2pDisconnectLabel: String get() = if (isBangla) "বিচ্ছিন্ন করুন" else "Disconnect"
    val p2pConnectedPhonesTitle: String
        get() = if (isBangla) "যুক্ত ফ্রি পেয়ার ফোন (৳০):" else "Connected Free Phones:"
    val p2pNearbyPhonesTitle: String
        get() = if (isBangla) "কাছাকাছি পাওয়া ফোন:" else "Nearby Discovered Phones:"
    val p2pChatFreeLabel: String get() = if (isBangla) "ফ্রি চ্যাট" else "Chat Free"
    fun p2pWalkieLiveReady(count: Int): String = if (isBangla) {
        "${count}টি ফোনের সাথে ফ্রি Wi-Fi P2P যুক্ত — ওয়াকি ভয়েস সরাসরি যাবে (৳০)!"
    } else {
        "$count phone(s) linked free via Wi-Fi P2P — Walkie audio streams live at ৳0!"
    }
    val p2pWalkieOfflineReady: String
        get() = if (isBangla) "অন্য ফোনে বিনা খরচে ভয়েস পাঠাতে চ্যানেল ট্যাব থেকে Wi-Fi P2P যুক্ত করুন।"
        else "Connect another phone via Free Wi-Fi P2P to stream live Walkie voice at ৳0."
}
