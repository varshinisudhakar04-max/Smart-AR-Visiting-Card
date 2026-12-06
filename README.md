# Smart AR Visiting Card – Scan Once, Connect Instantly

A complete Java-based Android application (college mini-project) that scans any physical visiting or business card using **CameraX**, extracts structured contact and social media details on-device with **Google ML Kit Text Recognition (OCR)**, and renders an interactive, sensor-tracked **Augmented Reality (AR) glassmorphic HUD** over the live camera preview.

---

## 1. Project Objective

Physical visiting cards are easy to misplace and slow to type into a phone. **Smart AR Visiting Card** bridges physical networking and instant digital connection:
1. Point the camera at **any arbitrary visiting card** (not restricted to pre-registered ARCore reference images).
2. Extract contact details and social links using **on-device ML Kit OCR** + structured regex/layout parsing.
3. Display the contact card as a floating, translucent **3D-tilting AR overlay** over the live camera feed.
4. Connect in one tap via **Call, Email, WhatsApp, Website, LinkedIn, Instagram, Facebook**, save locally in **SQLite**, or export to **Phone Contacts** after confirmation.

---

## 2. Key Features & Screens

All 8 screens are fully implemented in Java & XML:

1. **Splash Screen (`SplashActivity`)** – Animated dark navy-to-purple gradient launch screen with glowing AR logo and tagline.
2. **Home Screen (`HomeActivity`)** – Hero branding, *Scan Visiting Card*, *My Saved Cards* (with live card count badge), *About Project*, and feature highlights.
3. **Camera Scanning Screen (`CameraScanActivity`)** – Live CameraX preview, visiting-card alignment guide with animated laser sweep, tap-to-focus, flashlight toggle, gallery import fallback, manual entry shortcut, and graceful camera permission handling.
4. **Scanning / Processing Screen (`ScanningProcessingActivity`)** – Runs Google ML Kit Latin Text Recognition on-device, parses fields with `CardParser`, and handles unclear/empty OCR results gracefully (retake or manual entry).
5. **AR Information Display Screen (`ArDisplayActivity`)** – Translucent glassmorphic AR overlay floating above the live CameraX feed (with Snapshot toggle & Recenter AR), ARCore availability check (`ArCoreSupportManager`), 3D rotation-vector spatial parallax, clickable contact rows, Call/Email/WhatsApp/Website buttons, social profile buttons, local save, edit, and confirmation-gated *Add to Phone Contacts*.
6. **Edit Contact Details Screen (`EditCardActivity`)** – Material Design form for all 11 fields (`Full Name`, `Designation`, `Company`, `Phone`, `Email`, `Website`, `Office Address`, `WhatsApp`, `LinkedIn`, `Instagram`, `Facebook`), input validation (`InputValidator`), and an expandable **View Raw OCR Text** reference viewer.
7. **Saved Visiting Cards Screen (`SavedCardsActivity`)** – Local SQLite list with real-time search across name, company, role, phone, and email, plus quick *View in AR*, *Call*, *Edit*, and *Delete* (with confirmation).
8. **About Project Screen (`AboutActivity`)** – College mini-project presentation view covering objectives, tech stack, system workflow, privacy model, and sample card format.

---

## 3. Technology Stack

- **Language:** Java (100% Java application source, no Kotlin)
- **UI & Design:** XML Layouts, Material Design 3, ViewBinding, dark navy & purple gradient theme with cyan & violet accents
- **Camera:** AndroidX CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`)
- **OCR:** Google ML Kit Text Recognition (`com.google.mlkit:text-recognition`) — works on-device without internet
- **AR:** Google ARCore SDK (`com.google.ar:core`, configured as `optional` so the app installs and runs on all Android devices) + `SensorManager` rotation-vector 3D HUD tracking
- **Local Database:** Android `SQLiteOpenHelper` (`CardDatabaseHelper`)

---

## 4. Software & SDK Requirements

Before building and running the project, ensure you have:

- **Android Studio** (Ladybug / Meerkat / Otter or newer)
- **JDK:** Java 17 or newer (Android Studio's bundled JBR works out of the box)
- **Android SDK:**
  - `compileSdk`: **36** (Android 16)
  - `targetSdk`: **36**
  - `minSdk`: **24** (Android 7.0 Nougat)
  - Android SDK Build-Tools `36.0.0`
- **Gradle:** `9.6.0` with Android Gradle Plugin `9.5.3`
- **Physical Android Phone** (recommended for live camera + AR sensors, Android 7.0+ with Google Play Services)

---

## 5. Project Structure

```text
SmartARVisitingCard/
├── build.gradle
├── settings.gradle
├── gradle.properties
├── README.md
├── SAMPLE_VISITING_CARDS.md
└── app/
    ├── build.gradle
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/smartar/visitingcard/
        │   │   ├── ar/ArCoreSupportManager.java
        │   │   ├── data/CardDatabaseHelper.java
        │   │   ├── model/VisitingCard.java
        │   │   ├── ocr/CardParser.java
        │   │   ├── ui/
        │   │   │   ├── SplashActivity.java
        │   │   │   ├── HomeActivity.java
        │   │   │   ├── CameraScanActivity.java
        │   │   │   ├── ScanningProcessingActivity.java
        │   │   │   ├── ArDisplayActivity.java
        │   │   │   ├── EditCardActivity.java
        │   │   │   ├── SavedCardsActivity.java
        │   │   │   ├── SavedCardAdapter.java
        │   │   │   └── AboutActivity.java
        │   │   └── util/
        │   │       ├── ContactIntentHelper.java
        │   │       ├── InputValidator.java
        │   │       └── TransitionHelper.java
        │   └── res/
        │       ├── anim/
        │       ├── drawable/
        │       ├── layout/
        │       ├── mipmap-anydpi/ & mipmap-anydpi-v26/
        │       ├── values/
        │       └── xml/
        └── test/java/com/smartar/visitingcard/
            └── CardParserTest.java
```

---

## 6. How to Run the Project

### Option A: Using Android Studio (Recommended)
1. Open **Android Studio** -> **Open** -> select the `SmartARVisitingCard` folder.
2. Wait for **Gradle Sync** to finish (first sync downloads CameraX, ML Kit, and ARCore dependencies).
3. Verify `local.properties` points to your local Android SDK (`sdk.dir=...`). Android Studio sets this automatically.
4. Select your connected Android phone in the device dropdown and click **Run ▶** (`Shift + F10`).

### Option B: Building the Debug APK from Terminal
From the `SmartARVisitingCard` directory (with `JAVA_HOME` pointing to Android Studio's JBR or JDK 17+):
```powershell
gradle testDebugUnitTest assembleDebug
```
The generated APK will be located at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## 7. How to Connect an Android Phone for Testing

### Method 1: USB Debugging
1. On your Android phone, go to **Settings -> About phone**.
2. Tap **Build number** 7 times until *"You are now a developer!"* appears.
3. Go to **Settings -> System -> Developer options** and enable **USB debugging**.
4. Connect the phone to your PC via a data-capable USB cable.
5. On the phone, accept the **"Allow USB debugging?"** RSA prompt (check *Always allow from this computer*).
6. Verify your device appears in Android Studio or via `adb devices`, then click **Run ▶**.

### Method 2: Wireless Debugging (Android 11+)
1. Connect your PC and phone to the same Wi-Fi network.
2. Enable **Wireless debugging** under **Developer options**.
3. In Android Studio's device dropdown, choose **Pair Devices Using Wi-Fi** and scan the QR code or enter the pairing code.

---

## 8. Testing Notes & Tips

- See [`SAMPLE_VISITING_CARDS.md`](SAMPLE_VISITING_CARDS.md) for sample visiting cards you can display on a monitor or print out to scan with your phone camera.
- You can also test without a physical card on an emulator by tapping **Gallery** in the Camera Scanning screen and selecting a saved card image.
- Note on Google Play Services: ML Kit's bundled Latin text recognizer (`com.google.mlkit:text-recognition`) works offline on standard Android devices.
