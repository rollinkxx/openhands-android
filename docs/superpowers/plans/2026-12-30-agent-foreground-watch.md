# Agent Foreground Watch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Notify the user within ~30 seconds when a running agent task finishes, even if the app is in the background.

**Architecture:** A foreground service polls OpenHands Cloud every 30 seconds while at least one tracked conversation has `executionStatus == "running"`. ChatScreen starts the service when it sees a running conversation. A shared `AgentMonitor` object owns the tracked-id set in SharedPreferences and removes finished ids before returning them, so the service and the existing 15-minute WorkManager fallback never notify twice. The WorkManager worker stays as fallback for when the service is killed or never started.

**Tech Stack:** Kotlin, Android Service (foreground service type `specialUse`), WorkManager 2.9.1, Jetpack Compose, MockWebServer androidTest.

**Spec:** This plan implements the agreed design: foreground service polling 30 detik selama agen berjalan + WorkManager 15 menit sebagai cadangan.

## Global Constraints

- No Firebase. No new third-party libraries.
- Poll interval: `30_000` ms default. The system keeps the app process alive while the service runs; do not poll faster.
- Foreground service type: `specialUse` (Android 15 `dataSync` has a 6-hour cap).
- The service starts only from a foreground screen (`ChatScreen`). The worker never starts the service from the background.
- When a conversation is deleted or missing (`getConversation` returns null), remove it from tracked ids and do not notify.
- When a network request fails, keep the id tracked and retry on the next tick.
- Notification channels: `agent_running` (IMPORTANCE_LOW, ongoing) and `agent_done` (IMPORTANCE_DEFAULT).
- Release build keeps R8 enabled. Version becomes `versionCode = 7`, `versionName = "1.6.0"`.
- No `google-services.json` is needed.
- Commits only when the user asks.

## Review Focus

- Notification permission denied on Android 13+: service must still start and not crash; `agent_done` notifications are skipped silently (existing behavior).
- Logout while the service runs: service stops, tracked ids clear, ongoing notification disappears.
- Agent task longer than 6 hours: `specialUse` type avoids the `dataSync` cap; note Play policy if published.
- Service killed by the system: `START_STICKY` restarts it with a null intent and tracked ids from prefs.
- Two conversations running at once: one ongoing notification shows the count; each finished conversation gets its own done notification.

---

### Task 1: Shared tracker `AgentMonitor`

**Files:**
- Create: `app/src/main/java/dev/rollinkxx/openhands/AgentMonitor.kt`
- Create: `app/src/androidTest/java/dev/rollinkxx/openhands/AgentMonitorTest.kt`

**Interfaces:**
- Produces:
  - `data class FinishedAgent(val id: String, val title: String?, val notify: Boolean)`
  - `object AgentMonitor`:
    - `const val WATCH_PREFS = "openhands_agent_watch"`
    - `fun tracked(context: Context): Set<String>`
    - `fun track(context: Context, conversationId: String)`
    - `fun trackAll(context: Context, ids: Collection<String>)`
    - `fun clear(context: Context)`
    - `suspend fun check(context: Context, api: OpenHandsApi): List<FinishedAgent>`

- [x] **Step 1: Write the failing test** in `AgentMonitorTest.kt`

MockWebServer with a `Dispatcher` that serves `GET /api/v1/app-conversations?ids=c1` from a mutable `@Volatile var status` and `@Volatile var code`.

```kotlin
@Test
fun checkReturnsFinishedOnceAndClearsTracked() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AgentMonitor.clear(context)
    val api = OpenHandsApi(server.url("/").toString().trimEnd('/'), "key")
    AgentMonitor.track(context, "c1")
    status = "running"
    assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
    assertEquals(setOf("c1"), AgentMonitor.tracked(context))
    status = "finished"
    assertEquals(listOf(FinishedAgent("c1", "Judul", true)), AgentMonitor.check(context, api))
    assertEquals(emptySet<String>(), AgentMonitor.tracked(context))
    assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
}

@Test
fun checkKeepsIdOnServerError() = runBlocking {
    AgentMonitor.clear(context)
    AgentMonitor.track(context, "c1")
    code = 500
    val api = OpenHandsApi(server.url("/").toString().trimEnd('/'), "key")
    assertEquals(emptyList<FinishedAgent>(), AgentMonitor.check(context, api))
    assertEquals(setOf("c1"), AgentMonitor.tracked(context))
}

@Test
fun missingConversationIsRemovedWithoutNotify() = runBlocking {
    AgentMonitor.clear(context)
    AgentMonitor.track(context, "c1")
    missing = true
    val api = OpenHandsApi(server.url("/").toString().trimEnd('/'), "key")
    assertEquals(listOf(FinishedAgent("c1", null, false)), AgentMonitor.check(context, api))
    assertEquals(emptySet<String>(), AgentMonitor.tracked(context))
}
```

JSON fields needed: `[{"id":"c1","title":"Judul","sandbox_status":"RUNNING","execution_status":"running"}]` (match `parseConversation` in `OpenHandsApi.kt`). Missing case returns `[]`.

- [x] **Step 2: Run the test and confirm it fails**

Run: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.AgentMonitorTest` (with emulator or device connected, or the GitHub Actions emulator workflow).
Expected: compile fails because `AgentMonitor` and `FinishedAgent` do not exist.

- [x] **Step 3: Implement `AgentMonitor.kt`**

Use a private `Mutex` around the whole `check` call so the service and the worker never process the same id at once. In `check`:
- `ids = tracked(context)`; return empty if blank.
- For each id, call `api.getConversation(id)` in try/catch. Exception → keep id.
- null conversation → add `FinishedAgent(id, null, false)`, drop id.
- `executionStatus != "running"` → add `FinishedAgent(id, conv.title, true)`, drop id.
- Otherwise keep id.
- Save the remaining set once with `putStringSet`, then return the finished list.

`track` reads the current set with `toMutableSet()`, adds the id, saves. `clear` removes all entries from `WATCH_PREFS`.

- [x] **Step 4: Run the test and confirm it passes**

Run: the same command as Step 2. Expected: PASS for all 3 tests.

---

### Task 2: Foreground service, notification, manifest, ChatScreen trigger

**Files:**
- Create: `app/src/main/java/dev/rollinkxx/openhands/AgentWatchService.kt`
- Modify: `app/src/main/java/dev/rollinkxx/openhands/AgentWatchWorker.kt` (the `AgentNotifications` object and `AgentWatch` object)
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/dev/rollinkxx/openhands/ui/ChatScreen.kt`
- Test: `app/src/androidTest/java/dev/rollinkxx/openhands/UiFlowTest.kt`

**Interfaces:**
- Consumes: `AgentMonitor`, `FinishedAgent` from Task 1.
- Produces:
  - `object AgentNotifications` (existing file, kept): add `const val RUNNING_CHANNEL_ID = "agent_running"`, `const val RUNNING_NOTIFICATION_ID = 4201`, `fun runningNotification(context: Context, conversationId: String, count: Int): Notification`, and make `ensureChannel` accept channel id and name.
  - `class AgentWatchService : Service`:
    - `companion object { const val EXTRA_CONVERSATION_ID = "conversation_id"; @Volatile var pollIntervalMs: Long = 30_000; @Volatile var running: Boolean = false; fun start(context: Context, conversationId: String) }`
  - `AgentWatch.cancel(context)` also calls `context.stopService(Intent(context, AgentWatchService::class.java))`.

- [x] **Step 1: Write the failing UI test** in `UiFlowTest.kt`

Add near the other tests:

```kotlin
@Test
fun runningConversationStartsForegroundWatchAndNotifiesWhenFinished() {
    AgentWatchService.pollIntervalMs = 200
    AgentMonitor.clear(context)
    backend.setConversationFinished(false)
    launchAndLogin() // reuse the existing helper / pattern in this file
    compose.onNodeWithText("Perbaiki bug login").performClick()
    compose.waitUntil(20_000) { AgentWatchService.running }
    compose.waitUntil(20_000) { AgentMonitor.tracked(context).contains("conv1") }
    backend.setConversationFinished(true)
    compose.waitUntil(20_000) { AgentMonitor.tracked(context).isEmpty() }
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    compose.waitUntil(20_000) {
        manager.activeNotifications.any { it.notification.channelId == "agent_done" }
    }
}
```

Add `TestBackend.setConversationFinished(finished: Boolean)` that flips `executionStatus` in the `conv1` JSON from `"running"` to `"finished"`. In `@After` / teardown, reset `AgentWatchService.pollIntervalMs = 30_000`, call `context.stopService(Intent(context, AgentWatchService::class.java))`, `AgentMonitor.clear(context)`, and cancel notifications. Keep the existing `GrantPermissionRule` for `POST_NOTIFICATIONS`.

- [x] **Step 2: Run the test and confirm it fails**

Run: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.UiFlowTest#runningConversationStartsForegroundWatchAndNotifiesWhenFinished`
Expected: compile fails because `AgentWatchService` and `AgentMonitor` do not exist.

- [x] **Step 3: Implement the manifest changes**

Add permissions next to `POST_NOTIFICATIONS`:

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
```

Add service in `<application>`:

```xml
<service
    android:name=".AgentWatchService"
    android:exported="false"
    android:foregroundServiceType="specialUse">
    <property
        android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
        android:value="Polls OpenHands Cloud while an agent task runs to notify the user on completion." />
</service>
```

- [x] **Step 4: Implement `AgentNotifications` changes and `AgentWatchService`**

`AgentNotifications`:
- Extract `private fun ensureChannel(context: Context, id: String, name: String, importance: Int)`.
- `runningNotification`: channel `agent_running` with `IMPORTANCE_LOW`, `setOngoing(true)`, `setOnlyAlertOnce(true)`, title `"Agen sedang bekerja"`, text `"$count agen berjalan. Ketuk untuk membuka."`, content intent opens `MainActivity` with `EXTRA_CONVERSATION_ID` = given conversation id. No permission check: `startForeground` requires the notification object even when permission is denied.
- Keep `notifyFinished` as is (it keeps its permission check and `agent_done` channel).

`AgentWatchService`:
- `onStartCommand`: read `EXTRA_CONVERSATION_ID` if not null and call `AgentMonitor.track(this, id)`. If `AgentMonitor.tracked(this).isEmpty()` → `stopSelf(); return START_NOT_STICKY`.
- Call `startForeground(RUNNING_NOTIFICATION_ID, AgentNotifications.runningNotification(this, firstId, tracked.size))`.
- Start the poll loop once (`if (pollJob?.isActive != true) pollJob = scope.launch { pollLoop() }`), return `START_STICKY`.
- `pollLoop`: while `isActive` and tracked not empty:
  - delay `pollIntervalMs`
  - read `SettingsStore(this).load()`; if null → break
  - `finished = AgentMonitor.check(this, OpenHandsApi(baseUrl, apiKey))` (wrap the call in try/catch, on exception continue)
  - for each `FinishedAgent` with `notify == true`: `AgentNotifications.notifyFinished(this, it.id, it.title)`
  - if tracked empty → break
  - else update notification with `NotificationManagerCompat.from(this).notify(RUNNING_NOTIFICATION_ID, runningNotification(...))` (wrap in `try/catch SecurityException`)
- After the loop: `stopForeground(STOP_FOREGROUND_REMOVE)`, `stopSelf()`.
- `onCreate`: set `running = true`. `onDestroy`: set `running = false`, cancel `scope`.
- `onBind` returns null.
- `start(context, conversationId)`: build intent with extra and call `ContextCompat.startForegroundService(context, intent)`.

- [x] **Step 5: Trigger the service from `ChatScreen`**

After the existing `val running = conversation?.executionStatus == "running"`, add:

```kotlin
LaunchedEffect(running) {
    if (running) AgentWatchService.start(context, conversationId)
}
```

Do not stop the service when `running` becomes false; the service detects completion itself and keeps watching other tracked conversations.

- [x] **Step 6: Run the test and confirm it passes**

Run: `gradle connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.rollinkxx.openhands.UiFlowTest#runningConversationStartsForegroundWatchAndNotifiesWhenFinished`
Expected: PASS.

---

### Task 3: Worker fallback integration, logout cleanup, version and docs

**Files:**
- Modify: `app/src/main/java/dev/rollinkxx/openhands/AgentWatchWorker.kt`
- Modify: `app/build.gradle.kts`
- Modify: `ROADMAP.md`
- Modify: `README.md`

**Interfaces:**
- Consumes: `AgentMonitor.tracked/trackAll/check/clear`, `FinishedAgent`, `AgentWatchService`.

- [x] **Step 1: Rewrite `AgentWatchWorker.doWork` to use `AgentMonitor`**

- Load settings; null → `Result.success()`.
- Fetch `api.searchConversations(limit = 30)`; exception → `Result.retry()`.
- `AgentMonitor.trackAll(applicationContext, conversations.filter { it.executionStatus == "running" }.map { it.id })`
- `finished = AgentMonitor.check(applicationContext, api)`; for each with `notify == true` call `AgentNotifications.notifyFinished(applicationContext, it.id, it.title)`.
- Remove `WATCH_PREFS`, `KEY_RUNNING` constants and the old inline loop from the worker; the worker must not read prefs directly anymore.

- [x] **Step 2: Update `AgentWatch.cancel(context)`**

Call `AgentMonitor.clear(context)` and `context.stopService(Intent(context, AgentWatchService::class.java))` in addition to `cancelUniqueWork`. `AgentWatch.schedule` stays at 15 minutes with `ExistingPeriodicWorkPolicy.KEEP`.

- [x] **Step 3: Bump version**

In `app/build.gradle.kts`: `versionCode = 7`, `versionName = "1.6.0"`.

- [x] **Step 4: Update docs**

- `ROADMAP.md` item 1: mention foreground service polling 30 detik + WorkManager 15 menit cadangan.
- `README.md` Features: add one line: notifikasi lokal saat agen selesai (foreground service 30 detik selama agen berjalan, WorkManager 15 menit sebagai cadangan; tanpa Firebase).

- [x] **Step 5: Run the full checks**

Run: `gradle assembleDebug assembleRelease` (or the GitHub Actions **Build APK** workflow). Expected: BUILD SUCCESSFUL, release APK built unsigned or signed as before.
Run: `gradle connectedDebugAndroidTest` (emulator or GitHub Actions **Android Emulator Tests**). Expected: all tests PASS, including the new `AgentMonitorTest` and the new `UiFlowTest` case.

---

## Self-Review

- Spec coverage: 30-second foreground polling (Task 2), WorkManager 15-minute fallback (Task 3), notification tap opens conversation (already in `AgentNotifications`), logout cleanup (Task 3), no Firebase (Global Constraints).
- Type consistency: `FinishedAgent(id, title, notify)`, `AgentMonitor.tracked/trackAll/check/clear`, `AgentWatchService.start/pollIntervalMs/running`, `AgentNotifications.RUNNING_CHANNEL_ID/RUNNING_NOTIFICATION_ID` are used the same way in all tasks.
- Review Focus items each map to a test or a code rule: permission denied (no permission check in `runningNotification`, existing check in `notifyFinished`), logout (Task 3 Step 2), long task (specialUse, no time cap in code), killed service (START_STICKY null-intent handling in Task 2 Step 4), two conversations (count in ongoing notification, tested indirectly by unit-level behavior; acceptable).
