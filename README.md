<div align="center">
  <img src="app/src/main/res/drawable/ic_simtalk_logo.jpg" alt="SimTalk Logo" width="112" />

  <h1>SimTalk — অফলাইন SIM-টু-SIM যোগাযোগ ও ওয়াকি-টকি অ্যাপ</h1>
  <p>
    <strong>ইন্টারনেট বা মোবাইল ডেটা ছাড়াই সরাসরি সিম নেটওয়ার্কের মাধ্যমে রিয়েল-টাইম মেসেজিং, ভয়েস কল, ওয়াকি-টকি অডিও ব্রডকাস্ট এবং নিরাপদ এনক্রিপ্টেড যোগাযোগ।</strong>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android API 24+" />
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin Jetpack Compose" />
    <img src="https://img.shields.io/badge/Design-Material%203-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3" />
    <img src="https://img.shields.io/badge/Mode-100%25%20Offline%20SIM-00BFA5?style=for-the-badge" alt="100% Offline SIM" />
  </p>
</div>

<p align="center">
  <img src="app/src/main/res/drawable/img_sim_network_hero.jpg" alt="SimTalk Offline Cellular Communication Network" width="100%" />
</p>

---

## পরিচিতি (Overview)

**SimTalk** হলো একটি সম্পূর্ণ অফলাইন অ্যান্ড্রয়েড যোগাযোগ অ্যাপ যা কোনো ওয়াই-ফাই, মোবাইল ডেটা বা ক্লাউড সার্ভার ছাড়াই শুধু ডিভাইসের **SIM কার্ড ও সেলুলার নেটওয়ার্ক** ব্যবহার করে অ্যাপ-টু-অ্যাপ যোগাযোগ নিশ্চিত করে। জরুরি পরিস্থিতি, দূরবর্তী এলাকা, কিংবা ইন্টারনেটবিহীন পরিবেশে দ্রুত বার্তা আদান-প্রদান, ভয়েস কল, ওয়াকি-টকি পুশ-টু-টক ব্রডকাস্ট এবং নিরাপদ এনক্রিপ্টেড চ্যাটের জন্য এটি তৈরি করা হয়েছে।

---

## মূল ফিচারসমূহ (Key Features)

### ১. অফলাইন অ্যাপ-টু-অ্যাপ মেসেজিং ও ডুয়াল-সিম কল
- **সরাসরি SIM প্যাকেট মেসেজিং:** প্রটোকল হেডার (`[ST:MSG]`, `[ST:RING]`, `[ST:PTT]`) ব্যবহার করে সরাসরি অফলাইন টেক্সট মেসেজ, ডেলিভারি স্ট্যাটাস ও তাৎক্ষণিক রিং অ্যালার্ট পাঠানো যায়।
- **ডুয়াল-সিম সাপোর্ট ও ডায়ালার:** পছন্দের SIM স্লট নির্বাচন করে সরাসরি ভয়েস কল করা, কুইক ডায়াল করা এবং বিস্তারিত কল হিস্ট্রি দেখা যায়।
- **অফলাইন কনট্যাক্ট ডিরেক্টরি:** কাছাকাছি বা পরিচিত পিয়ারদের নাম, সিম নম্বর, ডিভাইস অ্যালায়াস (`Device Alias`), গ্রুপ ট্যাগ এবং পছন্দের সিম স্লট সংরক্ষণ, এডিট ও সার্চ করা যায়।

### ২. ওয়াকি-টকি ও পুশ-টু-টক (Walkie-Talkie & PTT Simulator)

<p align="center">
  <img src="app/src/main/res/drawable/img_readme_walkie_ptt_1797364293560.jpg" alt="SimTalk Walkie-Talkie and Push-to-Talk Radio Console" width="92%" />
</p>

- **Broadcast Channel Simulator (CH 01–CH 05):** একাধিক সেলুলার চ্যানেলে মাইক্রোফোন (`AudioRecord`) দিয়ে সরাসরি ভয়েস ক্যাপচার করে রিয়েল-টাইম **GSM-FR (8 kHz)**, **AMR-WB (16 kHz)** এবং **VoLTE EVS (16 kHz)** ব্যান্ড-পাস কোডেক ফিল্টারিংসহ ব্রডকাস্ট করা যায়।
- **লাইভ ওয়েভফর্ম ও রজার বিপ:** ১৮-বার লাইভ RMS অডিও ওয়েভফর্ম মিটার, ট্রান্সমিট/রিসিভ **Roger Beep**, সেলুলার সিগন্যাল (dBm) অনুযায়ী SNR/নয়েজ সিমুলেশন এবং ইনকামিং পিয়ার ব্রডকাস্ট অটো-প্লেব্যাক সুবিধা রয়েছে।
- **Direct Peer PTT:** যেকোনো নির্দিষ্ট কনট্যাক্টের জন্য এক ট্যাপে ভয়েস-টু-টেক্সট মেসেজ, রিং অ্যালার্ট এবং অফলাইন টেক্সট-টু-স্পিচ (TTS) প্লেব্যাক ব্যবহার করা যায়।

### ৩. SIM সিগন্যাল মনিটর, এন্ড-টু-এন্ড এনক্রিপশন ও সুরক্ষিত ব্যাকআপ

<p align="center">
  <img src="app/src/main/res/drawable/img_readme_signal_security_1797364291548.jpg" alt="SIM RF Signal Monitor and AES-256 Encryption Security" width="92%" />
</p>

- **SIM Signal & RF Band Monitor:** সিম অপারেটর, নেটওয়ার্ক প্রযুক্তি (**2G / 3G / 4G LTE / 5G NR**), সিগন্যাল স্ট্রেংথ (**dBm**), ক্যারিয়ার ফ্রিকোয়েন্সি, **ARFCN / EARFCN / NR-ARFCN** এবং সেলুলার ব্যান্ডের তথ্য রিয়েল-টাইমে দেখা যায়।
- **End-to-End Encryption (E2EE):** **AES-256-GCM** (প্রতিটি মেসেজে নতুন 96-bit IV) এবং **ECDH P-256 / পাসফ্রেজ পেয়ারিং** ব্যবহার করে অফলাইন মেসেজ এনক্রিপ্ট ও ডিক্রিপ্ট করা যায়, পাশাপাশি ওয়্যার সাইফারটেক্সট প্রিভিউ দেখা যায়।
- **এনক্রিপ্টেড ব্যাকআপ ও রিস্টোর:** **PBKDF2-HMAC-SHA256** ও **AES-256-GCM** দিয়ে পাসওয়ার্ড-সুরক্ষিত ব্যাকআপ ফাইল Storage Access Framework-এর মাধ্যমে ডিভাইসে এক্সপোর্ট এবং প্রয়োজনে রিস্টোর করা যায়।
- **দ্বিভাষিক ইন্টারফেস ও অ্যাডাপ্টিভ UI:** সম্পূর্ণ **বাংলা ও ইংরেজি** ভাষা সুইচ, ডার্ক/লাইট থিম এবং মোবাইল ও ট্যাবলেট স্ক্রিনের জন্য অ্যাডাপ্টিভ নেভিগেশন (`NavigationBar` / `NavigationRail`)।

---

## ড্যাশবোর্ড ও নেভিগেশন কাঠামো

| সেকশন / ট্যাব | কাজ |
| :--- | :--- |
| **Messaging** | অফলাইন SIM চ্যাট থ্রেড, রিং অ্যালার্ট ও দ্রুত পিয়ার অ্যাক্সেস |
| **Push-to-Talk** | Walkie-Talkie চ্যানেল ব্রডকাস্ট সিমুলেটর ও Direct Peer PTT |
| **SIM Signal** | ডুয়াল-সিম স্ট্যাটাস, সিগন্যাল dBm এবং RF ব্যান্ড/ফ্রিকোয়েন্সি টেলিমেট্রি |
| **Directory & Dialer** | অফলাইন পিয়ার কনট্যাক্ট ম্যানেজমেন্ট, ডায়ালপ্যাড ও কল লগ |
| **Radio Settings** | ভাষা (বাংলা/English), থিম, E2EE কী ম্যানেজমেন্ট ও এনক্রিপ্টেড ব্যাকআপ |

---

## প্রযুক্তিগত স্ট্যাক (Tech Stack)

- **ভাষা ও UI:** Kotlin, Jetpack Compose, Material Design 3, Navigation Compose
- **আর্কিটেকচার:** MVVM (`ViewModel` + `StateFlow` + `collectAsStateWithLifecycle`)
- **লোকাল ডেটাবেস ও সেটিংস:** Room Database (KSP), Jetpack DataStore Preferences, Moshi JSON
- **অ্যান্ড্রয়েড টেলিফোনি ও অডিও:** `TelephonyManager`, `SubscriptionManager`, `SmsManager`, `BroadcastReceiver`, `AudioRecord`, `AudioTrack`, `SpeechRecognizer`, `TextToSpeech`
- **ক্রিপ্টোগ্রাফি ও সিকিউরিটি:** Java Cryptography Architecture (`AES/GCM/NoPadding`, `ECDH P-256`, `PBKDF2WithHmacSHA256`)

---

## প্রজেক্ট স্ট্রাকচার (Project Structure)

```text
app/src/main/java/com/example/
├── MainActivity.kt
├── data/
│   ├── SimTalkRepository.kt        # অফলাইন মেসেজ, কল লগ ও কনট্যাক্ট ম্যানেজমেন্ট
│   ├── local/                      # Room DAO, Entity ও Database
│   └── preferences/                # DataStore ব্যবহারকারী সেটিংস
├── sim/
│   ├── SimTelephonyEngine.kt       # ডুয়াল-সিম ডিটেকশন, কল ও SMS ট্রান্সপোর্ট
│   ├── SimSmsReceiver.kt           # ইনকামিং অফলাইন প্রটোকল রিসিভার
│   ├── CellularBandCalculator.kt   # RF ফ্রিকোয়েন্সি, ARFCN ও ব্যান্ড বিশ্লেষক
│   ├── WalkieAudioSimulator.kt     # PCM অডিও ক্যাপচার, কোডেক ফিল্টারিং ও প্লেব্যাক
│   ├── OfflineVoiceEngine.kt       # অফলাইন Speech-to-Text ও Text-to-Speech
│   ├── SimCryptoEngine.kt          # AES-256-GCM এবং ECDH P-256 এনক্রিপশন ইঞ্জিন
│   └── SimBackupManager.kt         # পাসওয়ার্ড-সুরক্ষিত ব্যাকআপ এক্সপোর্ট ও রিস্টোর
└── ui/
    ├── SimTalkApp.kt               # মেইন নেভিগেশন শেল ও পারমিশন হ্যান্ডলার
    ├── SimTalkViewModel.kt         # অ্যাপ স্টেট ও বিজনেস লজিক সমন্বয়ক
    ├── AppStrings.kt               # বাংলা ও ইংরেজি স্ট্রিং কনফিগারেশন
    ├── components/                 # ডিরেক্টরি, এনক্রিপশন, ব্যাকআপ ও ওয়াকি UI কম্পোনেন্ট
    ├── screens/                    # ড্যাশবোর্ড ট্যাব, ডায়ালার, চ্যাট ও সেটিংস স্ক্রিন
    └── theme/                      # Material 3 কালার, টাইপোগ্রাফি ও থিম
```

---

## প্রয়োজনীয় অনুমতি (Permissions)

| অনুমতি | ব্যবহারের কারণ |
| :--- | :--- |
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | ডুয়াল-সিম তথ্য, অপারেটর ও RF সিগন্যাল টেলিমেট্রি পড়ার জন্য |
| `SEND_SMS`, `RECEIVE_SMS` | ইন্টারনেটবিহীন SIM প্রটোকল প্যাকেট পাঠানো ও গ্রহণের জন্য |
| `CALL_PHONE` | সরাসরি সিম নেটওয়ার্কে ভয়েস কল করার জন্য |
| `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` | ওয়াকি-টকি অডিও ক্যাপচার ও পুশ-টু-টক ভয়েস ইনপুটের জন্য |
| `VIBRATE`, `POST_NOTIFICATIONS` | ইনকামিং মেসেজ, রিং অ্যালার্ট ও চ্যানেল নোটিফিকেশনের জন্য |

---

## বিল্ড এবং টেস্ট (Build & Test)

অ্যাপটি লোকালি বিল্ড এবং প্রটোকল ও ক্রিপ্টো ইউনিট টেস্ট চালানোর জন্য নিচের কমান্ডগুলো ব্যবহার করুন:

```bash
# ডিবাগ APK বিল্ড করতে
./gradlew assembleDebug

# প্রটোকল, E2EE, ব্যাকআপ এবং ওয়াকি কোডেক ইউনিট টেস্ট চালাতে
./gradlew :app:testDebugUnitTest --tests com.example.SimProtocolUnitTest
```

---

## গিটহাব থেকে APK রিলিজ (GitHub APK Release)

এই প্রজেক্টে **GitHub Actions** দিয়ে স্বয়ংক্রিয়ভাবে APK বিল্ড ও **GitHub Releases**-এ প্রকাশ করার ব্যবস্থা যুক্ত করা হয়েছে (`.github/workflows/release-apk.yml`)।

### পদ্ধতি ১: ট্যাগ পুশ করে অটো রিলিজ
```bash
git tag v1.0.0
git push origin v1.0.0
```
`v*` দিয়ে শুরু হওয়া যেকোনো ট্যাগ পুশ করলেই GitHub Actions টেস্ট চালিয়ে APK + SHA-256 ফাইলসহ নতুন রিলিজ তৈরি করবে।

### পদ্ধতি ২: GitHub থেকে এক ক্লিকে ম্যানুয়াল রিলিজ
1. GitHub রিপোজিটরির **Actions** ট্যাবে যান।
2. বাম পাশ থেকে **Build & Release APK** নির্বাচন করুন।
3. **Run workflow** বাটনে ক্লিক করে চাইলে ভার্সন ট্যাগ (যেমন `v1.0.0`) ও ভ্যারিয়েন্ট (`auto` / `release` / `debug`) দিয়ে চালান।

### প্রোডাকশন সাইনড রিলিজ APK-এর জন্য (ঐচ্ছিক)
ডিফল্ট `auto` মোডে আলাদা কী-স্টোর ছাড়াই সরাসরি ইনস্টলযোগ্য সাইনড Debug APK রিলিজ হবে। তবে নিজস্ব **Release Keystore** দিয়ে সাইন করতে চাইলে GitHub Repository **Settings → Secrets and variables → Actions**-এ নিচের ৩টি Secret যোগ করুন:

| Secret Name | বিবরণ |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | `upload` অ্যালায়াসসহ `.jks` ফাইলের Base64 টেক্সট (`base64 -w 0 my-upload-key.jks`) |
| `STORE_PASSWORD` | Keystore পাসওয়ার্ড |
| `KEY_PASSWORD` | Key পাসওয়ার্ড |

