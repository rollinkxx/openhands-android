# OpenHands Android

A native Android client for **OpenHands Cloud** (API V1), built with Kotlin and Jetpack Compose. The UI uses the **Tangerine Paper** style: light paper background, tangerine and coral accents, ink outlines with hard offset shadows, and moving background blobs.

## Features

- Connect to OpenHands Cloud with your own API key. Keys are encrypted with an Android Keystore AES/GCM key and excluded from Auto Backup. Several accounts or servers can be saved side by side (**Pengaturan -> AKUN TERSIMPAN**): **Ganti** switches the active account without a logout, and each account has its own cached conversation list, drafts, prompt shortcuts and last new-conversation choices. **Keluar** removes the active account (and switches to the next saved one, if any).
- Conversation list with title search, tag filter, pagination, count, credit balance, and cards that show model, cost, tokens, tags and PRs.
- Long-press a conversation to open a new conversation in its sandbox: **New workspace in this sandbox** (fresh folder in the same sandbox) or **Same workspace** (same folder, branch and uncommitted changes). The menu also has rename, add tag, export through the Storage Access Framework, and delete with a confirmation.
- Long-press a conversation → **Jaringan agen** splits a goal into worker conversations in the same sandbox. The planner chooses how many workers and each worker's workspace (`new` or `same`). Workers start together, are tracked (with a reply box for waiting workers, retry and add-worker actions), then one merge conversation gets every changed file's diff (workers in the `same` workspace merge there and their diff is skipped), then a verification conversation runs in the merge workspace and ends with `HASIL: LULUS` or `HASIL: GAGAL`. After a failed check, **Verifikasi ulang** starts a new checker with the previous answer. The plan can be edited before start.
- Start a conversation with prompt, repository (org suggestions from git-info), branch and title. The screen remembers the last repository, branch, LLM profile, agent profile, model, sandbox size and budget per account. **Pintasan prompt** stores reusable prompts (starter prompts are included; save the current text with **Simpan pintasan**, pick one with a tap, manage them under **Kelola**). **Suara** dictates text through the device speech recognizer in both the new-conversation prompt and the chat composer. Advanced options: LLM profile, agent profile, max budget, tag, disabled skills, and secret names.
- Chat with real events: user and agent messages, compact tool chips, result blocks, and markers for interrupt and pause events. Load older messages on demand. While a chat is open it also connects directly to the agent server WebSocket (`/sockets/events/{id}`, session key in the first auth frame, never in the URL); new events arrive without waiting for the poll, and the REST cycle becomes a slow safety net and fallback. Long-press a message, or tap **Kutip** on a long message, tool block or result block, to quote it into the composer.
- File writes are merged into one summary card per agent turn ("N file berubah" with M/A/D badges). The full list lives only in the work panel (File, Perubahan, Plan) with Semua/M/A/D filters, a 5-row preview and "Lihat semua N file". Tap a row to read the file or the colored git diff. A paused sandbox shows a "Lanjutkan" banner. The panel sends the repository folder name from `repositories[].folder` (or omits it) and maps common errors to Indonesian.
- A sent message appears at once as an optimistic bubble (also while queued) and is reconciled with the server event when it arrives. A `success=false` reply from send-message is treated as an error: the app resumes a paused sandbox and retries, or restores the text and shows the reason. Chat keeps full message text (no 4000-character cut), folds long messages and tool output with "Lihat semua", and offers copy buttons. Code blocks have simple syntax highlighting. A scroll-to-bottom button shows a badge with the number of new messages; new messages auto-scroll only when the user is already at the bottom. The phone back button closes the work panel first, then returns to the conversation list.
- Chat menu adds switch effort, open in browser, stop agent (organization endpoint), and image attachment (data URL, up to 4 MB, when the agent is idle).
- New conversation screen suggests repositories, branches, PR/issue tasks, sandbox specs, and models from API V1.
- Settings adds crash report sharing, organization switch, usage and budget, recent audit events, CSV export, LLM profile management, API key management, sandbox list with delete, and server release info.
- App icon is an adaptive 3D premium icon (legacy, round, monochrome); notifications use a custom white `ic_stat_notify` PNG icon in all densities with a tangerine accent color.
- Baseline and startup profiles are measured on an Android 35 emulator in GitHub Actions and shipped in the release build through `androidx.profileinstaller`.
- While the agent works, the message box accepts up to 10 queued messages ("Antre n/10") through the pending-messages endpoint. Kitsune Maple, an original 3D fox, floats, blinks, wags its tail, waves, and does a spin-jump above the composer. Its stage is 100 × 76 dp with a transparent background and feet resting on the composer's top edge. It is the same Three.js scene as the approved mockup, pre-rendered into 104 transparent WebP frames (20 fps, 5.2 s loop, 250 × 190 px) packed into `assets/kitsune/frames.pack` and played by Compose while the agent runs. No WebView or WebGL is used on the device.
- Conversation menu: work panel, switch model, switch profile, export, pause sandbox, delete sandbox, delete conversation.
- Settings: GitHub account, credits, API key metadata (never the value), secret names with add/delete, FLAG_SECURE switch, and logout.
- Local notifications when an agent finishes or needs a decision: a foreground service polls every 30 seconds while an agent runs, and WorkManager checks every 15 minutes as a fallback. No Firebase. A high-priority **Agen butuh keputusan** notification fires once when the agent waits for approval (`waiting_for_confirmation`) or has an unanswered `ask_user` question; it opens the conversation with one tap.
- Edge-to-edge layout with a transparent status bar and dark icons (targetSdk 35). Base URL must start with `https://`.
- Release build shrunk with R8 (`isMinifyEnabled = true`, `isShrinkResources = true`).

No fake data or demo replies. The app uses these OpenHands Cloud API V1 endpoints:

- `GET /api/v1/users/me`, `GET /api/v1/users/git-info`, `GET /api/v1/users/git-organizations`
- `GET /api/v1/app-conversations/search`, `GET /api/v1/app-conversations/count`, `GET /api/v1/app-conversations?ids=...`
- `PATCH /api/v1/app-conversations/{id}`, `DELETE /api/v1/app-conversations/{id}`
- `POST /api/v1/app-conversations` (also with `source_conversation_id`, `sandbox_id` and `sandbox_workspace` = `new`/`same` to reuse a sandbox), `GET /api/v1/app-conversations/start-tasks?ids=...`
- `POST /api/v1/app-conversations/{id}/send-message`, `POST /api/v1/conversations/{id}/pending-messages`
- `POST /api/v1/app-conversations/{id}/switch_acp_model`, `POST /api/v1/app-conversations/{id}/switch_profile`
- `GET /api/v1/app-conversations/{id}/files`, `.../file`, `.../git/changes`, `.../git/diff`, `.../plan`, `.../download`
- `GET /api/v1/conversation/{id}/events/search`
- `POST /api/v1/sandboxes/{id}/resume`, `.../pause`, `DELETE /api/v1/sandboxes/{id}`
- `GET /api/agent-profiles`, `GET /api/agent-profiles/launch-options`, `GET /api/v1/settings/profiles`
- `GET /api/v1/skills/search`, `GET /api/billing/credits`, `GET /api/keys/current`
- `GET /api/v1/secrets/search`, `POST /api/v1/secrets`, `PUT /api/v1/secrets/{id}`, `DELETE /api/v1/secrets/{id}`, `POST /api/v1/app-conversations/{id}/secrets`
- `GET /api/v1/git/repositories/search`, `GET /api/v1/git/branches/search`, `GET /api/v1/git/suggested-tasks/search`, `GET /api/v1/sandbox-specs/search`, `GET /api/v1/config/models/search`, `GET /api/v1/release`
- `POST /api/v1/app-conversations/{id}/switch_acp_effort`
- `GET /api/organizations`, `POST /api/organizations/{id}/switch`, `GET /api/organizations/{id}/conversations/my-usage`, `GET /api/organizations/{id}/budgets/me`, `GET /api/organizations/{id}/audit-events`, `GET /api/organizations/{id}/conversations/export`, `POST /api/organizations/{id}/conversations/{id}/stop`
- `GET/POST /api/keys`, `DELETE /api/keys/{id}`, `GET /api/v1/sandboxes/search`, `DELETE /api/v1/sandboxes/{id}`, `GET/POST/DELETE /api/v1/settings/profiles/{name}`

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

The Kitsune mascot frames are committed in `app/src/main/assets/kitsune/frames.pack`, so the build needs no extra steps. To regenerate them after a scene change (optional, needs Node.js 18+ and Python with Pillow):

```bash
node tools/kitsune/build.mjs              # wraps the pinned three@0.160.0 and tools/kitsune/kitsune.js into build/kitsune/kitsune.bundle.js
python3 tools/kitsune/render_server.py    # then open http://127.0.0.1:3004/ in a WebGL browser and wait for the frames to post back
python3 tools/kitsune/pack_frames.py      # packs build/kitsune/frames/*.png into app/src/main/assets/kitsune/frames.pack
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

## Tests on the Android emulator

Instrumented tests live in `app/src/androidTest/`: `ApiClientTest` checks the API client against a local MockWebServer (filters, pending messages, git changes/diff, plan, secrets, start options, 409 handling), and `UiFlowTest` runs the real app UI against the same mock server (home, search/pagination, chat summary card, mascot, queue, older messages, work panel, diff, plan, pause banner, settings/logout, https validation, FLAG_SECURE).

`.github/workflows/android-emulator.yml` runs them on an Android emulator with `reactivecircus/android-emulator-runner` (API 35, `pixel_6`, KVM) and uploads the test report and screenshots from the run. Start it from **Actions -> Android Emulator Tests -> Run workflow**. Locally, with an emulator or device connected:

```bash
gradle connectedDebugAndroidTest
```

Screenshots from `UiFlowTest` are saved to the app's external files folder under `screenshots/`.

## GitHub Actions

`.github/workflows/android-build.yml` builds both APKs on every push and pull request, then uploads `openhands-debug-apk` and `openhands-release-apk` as artifacts. It signs the release APK when the four `ANDROID_*` secrets are set.

`.github/workflows/baseline-profile.yml` runs `gradle :app:generateBaselineProfile` on an Android 35 emulator with KVM and uploads the result as the `baseline-profile-results` artifact. Copy `baseline-prof.txt` and `startup-prof.txt` from the artifact into `app/src/main/generated/baselineProfiles/` to update the profiles in the repo.

## Project layout

```
app/src/main/java/dev/rollinkxx/openhands/
  MainActivity.kt
  data/OpenHandsApi.kt        OpenHands Cloud API V1 client
  data/SettingsStore.kt       accounts, encrypted keys, drafts, prompt shortcuts
  data/AgentSocket.kt         direct agent-server WebSocket event stream
  ui/App.kt                   setup, conversation list, new conversation
  ui/ChatScreen.kt            real conversation events and composer
  ui/Components.kt            shared UI pieces
  ui/theme/Theme.kt
app/src/main/res/values/      colors, strings, theme
app/src/main/generated/baselineProfiles/  generated baseline and startup profiles
baselineprofile/              Baseline Profile generator module
app/proguard-rules.pro        R8 keep rules
app/src/main/assets/kitsune/  frames.pack with the 104 pre-rendered frames of the 3D mascot
tools/kitsune/                Three.js scene source, frame renderer and pack builder for the mascot
.github/workflows/            CI build, emulator tests and baseline profile generation
```

## Mockup

The original HTML mockup is in `docs/mockups/mockup-c.html` for reference. The Kitsune frame renderer (`tools/kitsune/render.html`) is the tool that turns the Three.js scene into the app's frame pack.
