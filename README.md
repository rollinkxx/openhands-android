# OpenHands Android

A native Android client for **OpenHands Cloud** (API V1), built with Kotlin and Jetpack Compose. The UI uses the **Tangerine Paper** style: light paper background, tangerine and coral accents, ink outlines with hard offset shadows, and moving background blobs.

## Features

- Connect to OpenHands Cloud with your own API key (saved on the device)
- List your OpenHands Cloud conversations
- Start a new conversation with a prompt, optional repository, branch and title
- Read real conversation events: user messages, agent messages, tool actions and tool results
- Send follow-up messages to a running conversation (auto-resumes a paused sandbox)
- Polls the API while the agent is running
- Release build shrunk with R8 (`isMinifyEnabled = true`, `isShrinkResources = true`)

No fake data or demo replies. The app uses these OpenHands Cloud API V1 endpoints:

- `GET /api/v1/users/me`
- `GET /api/v1/app-conversations/search`
- `GET /api/v1/app-conversations?ids=...`
- `POST /api/v1/app-conversations`
- `GET /api/v1/app-conversations/start-tasks?ids=...`
- `GET /api/v1/conversation/{id}/events/search`
- `POST /api/v1/app-conversations/{id}/send-message`
- `POST /api/v1/sandboxes/{id}/resume`

## Usage

1. Create an API key at https://app.all-hands.dev/settings/api-keys
2. Open the app, enter the API key (server default: `https://app.all-hands.dev`)
3. Tap **Simpan & Uji Koneksi**
4. Pick a conversation or tap **Percakapan Baru**

## Build

You need JDK 17 and the Android SDK (compileSdk 35).

```bash
gradle assembleDebug
```

The release build is unsigned by default. It is signed when the signing environment variables are set.

Output: `app/build/outputs/apk/release/`. R8 removes unused code and resources.

## Release signing

Add these secrets in GitHub: **Settings -> Secrets and variables -> Actions**.

| Secret | Meaning |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Keystore file encoded as Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias inside the keystore |
| `ANDROID_KEY_PASSWORD` | Key password |

Create a keystore and encode it:

```bash
keytool -genkeypair -v -keystore release.keystore -alias release -keyalg RSA -keysize 4096 -validity 365250
base64 -w0 release.keystore > keystore.b64
```

Copy the content of `keystore.b64` into the `ANDROID_KEYSTORE_BASE64` secret. Keep the keystore and its passwords out of git (`.gitignore` covers `*.keystore`, `*.jks` and `*.b64`).

For a local signed build, export the same values and run `gradle assembleRelease`:

```bash
export ANDROID_KEYSTORE_PATH=/path/to/release.keystore
export ANDROID_KEYSTORE_PASSWORD=your-store-password
export ANDROID_KEY_ALIAS=release
export ANDROID_KEY_PASSWORD=your-key-password
gradle assembleRelease
```

`ANDROID_KEYSTORE_PATH` or `ANDROID_KEYSTORE_BASE64` can provide the keystore. If any required value is missing, Gradle skips signing and builds `app-release-unsigned.apk` instead. CI logs which case happened.

## GitHub Actions

`.github/workflows/android-build.yml` builds both APKs on every push and pull request, then uploads `openhands-debug-apk` and `openhands-release-apk` as artifacts.

## Project layout

```
app/src/main/java/dev/rollinkxx/openhands/
  MainActivity.kt
  data/OpenHandsApi.kt        OpenHands Cloud API V1 client
  data/SettingsStore.kt       API key and server URL storage
  ui/App.kt                   setup, conversation list, new conversation
  ui/ChatScreen.kt            real conversation events and composer
  ui/Components.kt            shared UI pieces
  ui/theme/Theme.kt
app/src/main/res/values/      colors, strings, theme
app/proguard-rules.pro        R8 keep rules
.github/workflows/            CI build
```

## Mockup

The original HTML mockup is in `docs/mockups/mockup-c.html` for reference.
