# SpeakUp – AI Spoken English Training App

SpeakUp is an Android spoken-English learning app (Jetpack Compose + Material 3, MVVM + Clean Architecture) paired with a Firebase Cloud Functions (Node.js + TypeScript) backend proxy. Learners practice real conversations through 6-step structured lessons, pronunciation scoring, spaced-repetition review cards, and open Free Talk sessions.

> **Security:** All third-party AI API keys live **exclusively** in Firebase Cloud Functions secrets / backend environment variables. The Android app contains zero third-party API keys.

---

## Architecture Overview

- **Android Client (`app/`)**
  - **UI**: Single-activity Jetpack Compose + Material 3, Navigation Compose, Vico charts (`ProgressScreen`), animated mic waveform (`SpeakUpMicButton`), light & dark themes.
  - **Architecture**: `domain` (models, repository contracts, `FluencyScorer`, `ExtraDrillGenerator`, `StreakCalculator`) / `data` (Room offline cache, DataStore user prefs, Firebase Auth & Firestore, Retrofit + OkHttp streaming client, `AudioRecord` 16 kHz mono WAV recorder, Media3 `ExoPlayer` sequential audio player, WorkManager daily reminders) / `ui` (11 screens + ViewModels).
  - **DI**: Hilt (`@HiltAndroidApp`, `@HiltViewModel`, `@HiltWorker`).
- **Backend Proxy (`functions/`)**
  - **Node.js 22 + TypeScript + Express** deployed as Firebase Cloud Functions v2 (`api`).
  - Swappable service provider interfaces (`SttProvider`, `LlmProvider`, `TtsProvider`, `PronunciationProvider`) in `functions/src/providers/`:
    - STT: Deepgram (`nova-2`, raw transcript with word timestamps)
    - LLM: Google Gemini (`gemini-2.5-flash` / `gemini-2.5-pro`, default) or Anthropic Claude (`claude-haiku-5-5` / `claude-sonnet-5-5`), swappable via `LLM_PROVIDER`
    - TTS: OpenAI TTS or ElevenLabs (`en-US` / `en-GB`, `0.8x` / `1.0x`)
    - Pronunciation: Azure Speech Pronunciation Assessment (word & phoneme scores)
  - Enforces Firebase Auth ID token verification, per-user rate limiting, 10-minute/day free-plan voice quota, prompt JSON schema validation + 1 automatic retry, content safety filtering, and immediate in-memory audio cleanup.

---

## Prerequisites

- **Android Studio** (Ladybug or newer) with **JDK 17+** (tested with Android Studio JBR 21)
- **Android SDK** Platform 35, Build-Tools 35.0.0 (`minSdk 26`, `targetSdk 35`)
- **Node.js 22+** and **npm 10+**
- **Firebase CLI**: `npm install -g firebase-tools`

---

## 1. Firebase Project Setup

1. Create a Firebase project in the [Firebase Console](https://console.firebase.google.com/).
2. Enable **Authentication** → Sign-in methods:
   - **Email/Password**
   - **Google** (add your app's SHA-1 fingerprint from `./gradlew signingReport`)
3. Enable **Cloud Firestore** in production or test mode.
   - *(Optional)* Seed a `curriculum` collection with documents `B1-1`, `B1-2`, `B1-3` containing `{ "payloadJson": "<LessonUnit JSON>" }`. The Android app also includes built-in Room seed data for `B1-1`, `B1-2`, `B1-3` (plus sample `A1`, `A2`, `B2`, `C1` units) so it works offline immediately.
4. Register an Android app in Firebase with package name **`com.speakup.app`**.
5. Download `google-services.json` and replace the placeholder at:
   ```
   app/google-services.json
   ```

---

## 2. Backend Secrets Setup

Third-party API keys are stored in **Firebase Secret Manager** for deployed Cloud Functions (never in Android).

```powershell
firebase login
firebase use <your-firebase-project-id>

firebase functions:secrets:set DEEPGRAM_API_KEY
firebase functions:secrets:set GEMINI_API_KEY
firebase functions:secrets:set ANTHROPIC_API_KEY
firebase functions:secrets:set OPENAI_API_KEY
firebase functions:secrets:set ELEVENLABS_API_KEY
firebase functions:secrets:set AZURE_SPEECH_KEY
firebase functions:secrets:set AZURE_SPEECH_REGION
```

For local development without deploying, copy `functions/.env.example` to `functions/.env` and fill in your keys (or leave `USE_MOCK_PROVIDERS=true` to test the full pipeline end-to-end with zero API cost).

---

## 3. Running & Testing the Backend

### Install, Build, and Run Tests
```powershell
Push-Location functions
npm install
npm run build
npm test
Pop-Location
```

### Run Locally (Express Dev Server on port 5001)
```powershell
Push-Location functions
Copy-Item .env.example .env -ErrorAction SilentlyContinue
npm run dev:local
```
- The Android Emulator reaches your local machine at `http://10.0.2.2:5001/` (already configured as `BuildConfig.BACKEND_BASE_URL` in `app/build.gradle.kts`).

### Run with Firebase Emulators
```powershell
Push-Location functions
npm run build
Pop-Location
firebase emulators:start --only functions,auth,firestore
```
*(If using Firebase Functions emulator URL format, update `BACKEND_BASE_URL` in `app/build.gradle.kts` to `http://10.0.2.2:5001/<project-id>/us-central1/api/`.)*

### Deploy Backend to Firebase (Blaze Plan)
```powershell
firebase deploy --only functions
```
Then update `BACKEND_BASE_URL` in `app/build.gradle.kts` (for release builds) to your deployed `https://us-central1-<project-id>.cloudfunctions.net/api/` URL.

### Free Cloud Hosting Alternative (No Credit Card Required)
You can keep Firebase on the **free Spark plan** (for Auth & Firestore) and host the Express backend in `functions/` for free on **Render** using the included `render.yaml`:
1. Push this repo to GitHub (never commit `functions/.env` — it is gitignored).
2. Create a **Free Web Service** on [render.com](https://render.com/) with Root Directory `functions`, Build Command `npm install && npm run build`, Start Command `npm start`.
3. Add `DEEPGRAM_API_KEY` and `GEMINI_API_KEY` (plus `LLM_PROVIDER=gemini`, `TTS_PROVIDER=deepgram`, `USE_MOCK_PROVIDERS=false`) in Render's Environment Variables.
4. Paste your `https://<your-service>.onrender.com/` URL into **SpeakUp → Profile → AI Tutor Server** and tap **Save & Test Connection**.

### Backend Endpoints
| Endpoint | Method | Purpose |
|---|---|---|
| `/health` | `GET` | Health check & active provider names |
| `/stt` | `POST` | Multipart/base64 audio → raw transcript, word timestamps & fluency metrics |
| `/chat` | `POST` | Streams NDJSON (`text_delta`, ordered `audio_chunk`, `done`) via Claude Haiku + TTS |
| `/tts` | `POST` | Synthesizes speech (`en-US` / `en-GB`, `0.8x` / `1.0x`) |
| `/drill-check` | `POST` | Evaluates drill answer using Claude Haiku + schema retry |
| `/feedback` | `POST` | Generates session feedback report using Claude Sonnet + error history tracking |
| `/pronunciation` | `POST` | Word & phoneme accuracy scoring via Azure Speech |
| `/placement` | `POST` | Assesses CEFR level (`A1`–`C1`) from 5 placement answers |

---

## 4. Building, Testing & Running the Android App

### Run Unit Tests, Lint & Build Debug APK
```powershell
# Point JAVA_HOME to JDK 17/21 (e.g., Android Studio JBR on Windows)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --no-daemon
```
The built APK is output to:
```
app/build/outputs/apk/debug/app-debug.apk
```

### Install on Emulator / Device
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```
On first launch, you can sign in with Email/Google (once `google-services.json` is configured) or tap **Try Demo Mode (Offline Preview)** to explore all screens immediately.
