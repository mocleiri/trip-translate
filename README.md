# Travel Translator 2026

High-performance, private on-device voice and photo translation app for Android. Captures live audio from microphone or system audio, recognizes speech on-device, translates text locally via **Hy-MT2 (llama.cpp ARM NEON)**, and speaks the translation in real-time via Android TTS with pipelined clause streaming.

---

## Architecture Overview

```
Audio Input (Mic / System Audio)       Photo / Camera Input (Image OCR)
         |                                           |
Streaming Speech Recognition (ML Kit)       Granular Word/Character OCR (ML Kit)
         |                                           |
         +--------------------+----------------------+
                              |
                  Text Translation Engine
          (Hy-MT2 1.8B GGUF via llama.cpp CPU NEON)
                              |
                 Pipelined Clause Streaming
                              |
               Text-to-Speech (Android TTS)
```

Everything runs **100% locally and privately** on your device after the translation model is downloaded.

---

## Features

- **Dual Audio Capture**: Microphone and system audio (AudioPlaybackCapture / MediaProjection).
- **On-Device LLM Translation**: Powered by Tencent Hy-MT2 (GGUF format) running on optimized `llama.cpp` with ARM NEON SIMD and performance-core CPU affinity.
- **Pipelined Clause Streaming to TTS**: Speaks translated clauses as soon as commas, colons, or sentence boundaries are produced (~300ms time-to-first-voice).
- **Interactive Photo OCR Selection**:
  - **Pull Selection Box (ROI Crop Box)**: 4 draggable corner handles to pull and frame exact text regions.
  - **Word/Element-Level OCR**: Clickable bounding boxes for individual words and Chinese character groups.
  - **"Chinese Only" One-Tap Filter**: Strips non-Chinese letters, numbers, and symbols before translating.
  - **Auto-Dismiss Preview**: Tapping Translate immediately returns to the main Chinese → English stream.
- **Virtualized Room History**: Searchable, auto-scrolling translation history with auto-pruning (30-day / 500-entry retention).
- **Inactivity Watchdog**: Automatically pauses after 10 minutes of silence to prevent battery drain.
- **TTS Voice Audition & Controls**: Adjustable speed, pitch, voice profile preview, audio ducking, and mic muting during playback.
- **Per-App Language Preferences**: UI localized in English and Russian.

---

## Device Compatibility

| Device | Processor / Specs | Performance | Vulkan Required? |
| :--- | :--- | :--- | :--- |
| **Samsung Galaxy A15 (4G / 5G)** | MediaTek Helio G99 / Dimensity 6100+ (2× Cortex-A76) | **12–18 tokens/sec** (~1.2s per sentence) | **No** (CPU NEON is faster & lighter) |
| **Samsung Galaxy A53 5G** | Samsung Exynos 1280 (2× Cortex-A78) | **16–22 tokens/sec** (~0.8s per sentence) | **No** (Near-instant CPU response) |
| **Flagship ARM64 Devices** | Snapdragon 8 Gen 1/2/3, Tensor G2/G3/G4 | **25–40+ tokens/sec** | **No** |

---

## First-Time Setup on Samsung Galaxy Devices (One UI)

1. **Permissions on First Launch**:
   - **Microphone**: Allow when prompted (required for speech translation).
   - **Notifications**: Allow (required for background service controls).
   - **Camera**: Allow when taking photos for OCR.

2. **Download the Translation Model**:
   - Connect to Wi-Fi and tap **"Download (~1.1 GB)"** on the main screen to download the Hy-MT2 offline model once.

3. **Install TTS Voice Data (For Chinese Speech Playback)**:
   - Go to phone **Settings → General management → Text-to-speech → Preferred engine**.
   - Tap the **gear icon ⚙️** next to *Samsung TTS* → **Install voice data** → ensure **Chinese** and **English** voice packs are downloaded (or select *Speech Services by Google* as preferred engine).

4. **Background Battery Optimization (Optional for long sessions)**:
   - For uninterrupted translation during long meetings/videos:
   - Long-press the app icon → **App info (ⓘ)** → **Battery** → Select **Unrestricted**.

---

## How to Build an APK to Share with Others

### Option 1: Debug APK (Quickest)
```powershell
.\gradlew :app:assembleDebug
```
* **Output Location**: `app/build/outputs/apk/debug/app-debug.apk`
* Anyone can install this APK directly by enabling *"Install unknown apps"* in Android settings.

### Option 2: Optimized Release APK
1. **Generate a keystore (one-time setup)**:
   ```powershell
   keytool -genkey -v -keystore release-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias my-alias -storepass mypassword -keypass mypassword -dname "CN=VoiceTranslate, OU=App, O=Local, L=City, ST=State, C=US"
   ```
2. **Create `keystore.properties` in the project root**:
   ```properties
   storeFile=../release-key.jks
   storePassword=mypassword
   keyAlias=my-alias
   keyPassword=mypassword
   ```
3. **Build the release APK**:
   ```powershell
   .\gradlew :app:assembleRelease
   ```
* **Output Location**: `app/build/outputs/apk/release/app-release.apk`

---

## How to Publish to Google Play Store

1. **Developer Account**: Register at [Google Play Console](https://play.google.com/console/signup) ($25 one-time fee).
2. **Build Production App Bundle (`.aab`)**:
   ```powershell
   .\gradlew :app:bundleRelease
   ```
   * **Output Location**: `app/build/outputs/bundle/release/app-release.aab`
3. **Store Assets Required**:
   - **App Icon**: 512 × 512 px PNG
   - **Feature Graphic**: 1024 × 500 px JPG/PNG
   - **Screenshots**: Minimum 2 phone screenshots (e.g. 1080 × 2400 px)
4. **Privacy Policy**: Link to your hosted privacy policy stating all audio/photo data is processed 100% on-device and never transmitted to the cloud.
5. **Upload & Release**: Under **Production** or **Closed Testing**, upload `app-release.aab` and rollout.

---

## Build Performance & Caching Optimization

This project is configured with advanced caching and parallelization to enable fast, incremental builds and sub-minute unit testing.

### 1. Install `ccache` for Native C++ Build Acceleration

The native translation core (`llama.cpp`) compiles C/C++ files during build time. Installing `ccache` allows CMake to cache compiled object files across builds.

* **Windows (via WinGet)**:
  ```powershell
  winget install --id Ccache.Ccache --accept-source-agreements --accept-package-agreements
  ```
* **macOS (via Homebrew)**:
  ```bash
  brew install ccache
  ```
* **Linux (Debian/Ubuntu)**:
  ```bash
  sudo apt-get install ccache
  ```

*The root CMake configuration ([`CMakeLists.txt`](file:///C:/Users/micha/git/offline-translator/InstantVoiceTranslate/app/src/main/cpp/CMakeLists.txt)) automatically detects and hooks `ccache` into `CMAKE_C_COMPILER_LAUNCHER` and `CMAKE_CXX_COMPILER_LAUNCHER`.*

### 2. Pre-Configured Gradle Optimizations

The following performance settings are enabled in [`gradle.properties`](file:///C:/Users/micha/git/offline-translator/InstantVoiceTranslate/gradle.properties):

* **Build Cache (`org.gradle.caching=true`)**: Reuses compiled Kotlin, KSP, and Java task outputs across builds.
* **Configuration Cache (`org.gradle.configuration-cache=true`)**: Skips evaluating build scripts on subsequent runs when inputs haven't changed.
* **Parallel Execution (`org.gradle.parallel=true`)**: Runs independent tasks concurrently across CPU cores.
* **Memory & GC Tuning (`org.gradle.jvmargs=-Xmx4096m -XX:+UseParallelGC -XX:MaxMetaspaceSize=1g`)**: Allocates 4 GB heap and parallel garbage collection to eliminate GC thrashing during KSP and Kotlin compiler phases.
* **Static Debug Versioning**: Debug builds use a static `versionName` (`0.2-debug`) to prevent invalidating `BuildConfig.java` on every build. Timestamps are attached exclusively to release builds.

### 3. Tips for Fast Everyday Development

* **Run Targeted Unit Tests**:
  ```powershell
  .\gradlew :app:testDebugUnitTest --tests "ca.rivulet.triptranslate.AppSettingsTest"
  ```
* **Use Offline Mode** (when no new dependencies are being downloaded):
  ```powershell
  .\gradlew testDebugUnitTest --offline
  ```

---

## Tech Stack & Dependencies

| Component | Technology |
| :--- | :--- |
| **Language & Tooling** | Kotlin 2.x, AGP 9.1+, JVM 17 |
| **UI Framework** | Jetpack Compose + Material 3 (BOM 2026.03.01) |
| **Speech-to-Text (ASR)** | Google ML Kit On-Device Speech Recognizer |
| **Photo Text Extraction (OCR)** | Google ML Kit Vision Text Recognition (Latin + Chinese) |
| **Translation Engine** | Hy-MT2-1.8B (GGUF) via `llama.cpp` C++ JNI with ARM NEON |
| **Text-to-Speech (TTS)** | Android TextToSpeech with `StreamingTtsEmitter` |
| **Database** | Room Database (Virtualized History + FTS / Like Search) |
| **Dependency Injection** | Dagger Hilt 2.59.2 + KSP |
| **Min / Target SDK** | 29 (Android 10) / 36 (Android 16) |
| **ABI Target** | `arm64-v8a` (16 KB page-size flexible) |

