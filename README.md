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

The release build is unsigned until you add your own signing config:

```bash
gradle assembleRelease
```

Output: `app/build/outputs/apk/release/`. R8 removes unused code and resources.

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
