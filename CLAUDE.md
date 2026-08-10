# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Android real-time voice and image translation app: on-device speech recognition (Google ML Kit GenAI Speech / Android SpeechRecognizer) → local neural LLM translation (Hy-MT2 1.8B via llama.cpp on ARM CPU) → text-to-speech (Android TTS). Also includes ML Kit OCR for photo text extraction.

## Build Commands

```bash
./gradlew build                # Full build (includes lint)
./gradlew assembleDebug        # Debug APK
./gradlew installDebug         # Build and install on connected device
./gradlew assembleRelease      # Release APK (requires keystore.properties)
./gradlew bundleRelease        # Release AAB
./gradlew test                 # Run unit tests
./gradlew testDebugUnitTest    # Run debug unit tests only
```

Release builds require `keystore.properties` in the project root (not committed).

## Tech Stack

- **Language**: Kotlin (built-in AGP 9.1, Compose plugin 2.3.20), JVM 17
- **UI**: Jetpack Compose with Material 3 (Compose BOM 2026.03.01)
- **DI**: Hilt 2.59.2 with KSP 2.3.6
- **Build**: AGP 9.1.1, Gradle 9.4.1, CMake 3.22.1, NDK 28.2
- **Async**: Kotlin Coroutines + Flow/StateFlow/Channel
- **Storage**: DataStore Preferences + Room SQLite Database (`translation-history.db`)
- **HTTP**: OkHttp 5.3.2
- **ASR**: Google ML Kit GenAI Speech Recognition (`MlKitSpeechRecognizer`) + Android SpeechRecognizer fallback (`AndroidSpeechRecognizer`)
- **Offline Translation**: Hy-MT2-1.8B-i1-Q4_0.gguf via embedded `llama.cpp` (`llama-android` JNI)
- **OCR**: Google ML Kit Vision Text Recognition (Latin + Chinese)
- **Min SDK**: 29 (required for AudioPlaybackCapture)
- **Target SDK**: 36

## Architecture

MVVM with foreground service pipeline:

```
UI (Compose Screens) → ViewModels → TranslationService (foreground)
                                         ↓
                              AudioCaptureManager (mic/system)
                                         ↓
                              MlKitSpeechRecognizer (ASR)
                                         ↓
                              LlamaCppTranslator (Hy-MT2 via llama.cpp)
                                         ↓
                              TtsEngine (Android TTS with queue)
```

### Key Architectural Details

- **TranslationUiState** (`data/TranslationUiState.kt`) — singleton shared across service, ViewModels, and UI via StateFlow. Bridges foreground service and Compose UI without Activity lifecycle binding.
- **TranslationService** (`service/TranslationService.kt`) — central orchestrator. Runs as a foreground service, manages speech→translate→TTS pipeline, handles pause/resume. Sequential channel guarantees prefix caching hit rate in llama.cpp.
- **AudioCaptureManager** — two sources via `Source` enum: `MICROPHONE` (AudioRecord) and `SYSTEM_AUDIO` (MediaProjection).
- **SpeechRecognizer** interface (`asr/SpeechRecognizer.kt`) with `MlKitSpeechRecognizer` implementation in basic offline mode.
- **LlamaCppTranslator / LlamaCppEngine** (`translation/LlamaCppTranslator.kt`, `translation/LlamaCppEngine.kt`) — on-device GGUF inference powered by `llama.cpp` with ARM KleidiAI acceleration, dynamic token streaming, and KV cache prefix reuse.
- **TtsEngine** — Channel-based queue for sequential playback, audio ducking, and `isSpeaking` StateFlow.
- **TranslationHistoryRepository** — Room database storing persistent source & target translations with timestamps and search/replay capability.

### DI Structure

`di/AppModule.kt` binds `SpeechRecognizer` → `MlKitSpeechRecognizer`, and `TextTranslator` → `LlamaCppTranslator`. `di/HistoryDatabaseModule.kt` provides the Room database and DAO.

`@AndroidEntryPoint` on `MainActivity` and `TranslationService`.

### Navigation

Two Compose routes via NavHost: `"main"` (MainScreen) and `"settings"` (SettingsScreen).

## Important Conventions

- Primary offline language pair: English (`en`) <-> Chinese (`zh`)
- Audio format: 16kHz mono PCM_16BIT
- JNI: `libllama-android.so` built with 16 KB page size support (`-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON`)
- Debug builds use `.debug` applicationId suffix and `-debug` versionName suffix

