# OpenHands Android

A chat-style Android client for OpenHands, built with Kotlin and Jetpack Compose. The UI follows the **Tangerine Paper** mockup: light paper background, tangerine and coral accents, ink outlines with hard offset shadows, and moving background blobs.

## Features

- Chat screen with user, agent, typing and code-block bubbles
- Animated background blobs, staggered message entrance, typing dots, blinking caret
- Press animations on chips, send button and attach button
- Working composer with a demo auto-reply
- Release build shrunk with R8 (`isMinifyEnabled = true`, `isShrinkResources = true`)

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
keytool -genkeypair -v -keystore release.keystore -alias openhands -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.keystore > keystore.b64
```

Copy the content of `keystore.b64` into the `ANDROID_KEYSTORE_BASE64` secret. Keep the keystore and its passwords out of git (`.gitignore` covers `*.keystore`, `*.jks` and `*.b64`).

For a local signed build, export the same values and run `gradle assembleRelease`:

```bash
export ANDROID_KEYSTORE_PATH=/path/to/release.keystore
export ANDROID_KEYSTORE_PASSWORD=your-store-password
export ANDROID_KEY_ALIAS=openhands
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
  ui/ChatScreen.kt
  ui/theme/Theme.kt
app/src/main/res/values/   colors, strings, theme
app/proguard-rules.pro     R8 keep rules
.github/workflows/         CI build
```

## Mockup

The original HTML mockup is in `docs/mockups/mockup-c.html` for reference.
