<p align="center">
  <img src="docs/appicon.png" width="120" alt="Caller logo" />
</p>

<h1 align="center">Caller</h1>

<p align="center"><b>Your phone. Your peace.</b></p>

<p align="center">
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/License-MIT-4285F4.svg"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-34A853.svg">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.1-FBBC05.svg">
  <img alt="Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose-EA4335.svg">
</p>

Caller is a privacy-first call blocker for Android. It screens incoming calls **before your phone
rings**, using Android's official `CallScreeningService` — no hacks, no dialer replacement, no
network access.

- **No INTERNET permission.** The app physically cannot send your data anywhere.
- **Two runtime permissions:** contacts, so it knows who you trust, and call-log write access,
  used *only* to erase "blocked call" rows from the system call log — whether Caller, the Phone
  app's built-in blocking, or another call blocker wrote them. Caller never reads your call log.
- **Optional app lock:** your own PIN + fingerprint/face gate the whole app, including the
  blocked-call history.
- **No dialer trace:** blocked calls leave no entry in the phone's call log — the only record
  is in Caller's own Blocked calls list.
- Everything — settings, blocked-call history, contact matching — stays on this device.

<p align="center">
  <img src="docs/screenshot_dashboard.png" width="280" alt="Caller dashboard on a real device" />
</p>

## How it works

When someone calls you, Android's Telecom layer binds Caller's `CallScreeningService` and waits
up to **five seconds** for a decision. Caller answers in well under a second: it snapshots your
settings, checks the number against your contact index, runs a pure decision engine, and either
allows or rejects the call. If anything goes wrong — timeout, revoked permission, unexpected
error — Caller **fails open** and lets the call through. A call blocker should never be the
reason you miss a real call.

### Decision precedence

Every incoming call is evaluated in this exact order:

| # | Condition | Result |
|---|-----------|--------|
| 1 | Protection not activated | Allow |
| 2 | Not an incoming call | Ignored — outgoing calls are never screened or touched |
| 3 | Emergency call (network-flagged or a known emergency short code like 112/911/999) | Always allow |
| 4 | Private / restricted caller ID | Block if **Private numbers** is on |
| 5 | Number belongs to a saved contact | **Always allow**, even if a carrier flags it |
| 6 | Carrier verification says the number **failed** STIR checks | Block if **Suspected spam** is on |
| 7 | Number is not in contacts | Block if **Unknown numbers** is on |
| 8 | Contacts unavailable (permission revoked / load timeout) | Allow (fail-open) |
| 9 | Anything else | Allow |

Blocked calls are rejected before the phone rings and produce **no missed-call notification**.
The only record is in Caller's own Blocked calls list, with the reason, protected by the app lock.

### Keeping blocked calls out of the dialer

Android writes every call rejected by a screening app into the system call log as a
`BLOCKED_TYPE` ("blocked call") entry. The `setSkipCallLog(true)` flag on
`CallScreeningService.CallResponse` does **not** prevent this for user-chosen screening apps:
Telecom's `CallScreeningServiceFilter` forces `shouldAddToCallLog` on for every package except
the carrier's (confirmed in AOSP Android 11–15 and on the test device). The Phone app's
built-in "block unknown numbers" / blocklist and other call blockers log their blocked calls the
same way — only the `block_reason` column differs (call-screening service, blocked number,
unknown number, private number, …). So Caller does what the platform leaves open:

1. It rejects the call immediately (`setDisallowCall` + `setRejectCall`), so the phone never rings.
2. A background coroutine then deletes **every** `BLOCKED_TYPE` row around that call's timestamp
   — any block reason, never matched by phone number, so private callers, number-format
   differences and other blockers' rows are handled too. It retries for a few seconds because
   Telecom writes the row asynchronously.
3. Every incoming call Android routes to `CallerScreeningService` also triggers a background
   sweep of **all** `BLOCKED_TYPE` rows (even when the call itself is allowed), without delaying
   the screening response.
4. A lightweight **periodic cleanup** (AndroidX WorkManager, every ~15 minutes, Android's minimum)
   deletes all `BLOCKED_TYPE` rows whenever call-log access is held — even if another app
   (Truecaller, the Phone app's own screener, …) is the current caller-ID & spam app. It is
   scheduled automatically when access is granted, survives reboots, and is batched by the OS;
   no foreground service or notification is involved.
5. Opening Caller (or granting call-log access) sweeps all blocked rows immediately — regardless
   of whether Caller still holds the screening role.

Caller deletes by call-log **type only** (`BLOCKED_TYPE` = 6), so rows written by any blocker
are erased — Caller's own rejected calls and those of the Phone app or another app. This needs
the `WRITE_CALL_LOG` permission — deletion only. Caller never declares `READ_CALL_LOG` and never
queries your call log. If you decline call-log access, blocked calls still work normally;
Android's "blocked call" rows simply stay in the dialer, and the dashboard keeps a reminder card
with a one-tap **Allow call-log access** button.

What this cannot do (see Known limitations): it only cleans the shared **system call log**. If
another app keeps its own private in-app history or posts its own notification, Caller cannot
see or delete that.

### The three rules

| Rule | Blocks | Never blocks |
|------|--------|--------------|
| **Unknown numbers** | Callers not saved in your contacts | Saved contacts, emergency numbers |
| **Private numbers** | Callers who hide their caller ID | Anyone with a visible number |
| **Suspected spam** | Calls where the carrier's STIR/SHAKEN verification **failed** | `PASSED`, `NOT_VERIFIED`, or unknown status |

All three are on by default; each can be toggled independently from the dashboard or settings.

### Status, not guesswork

The dashboard derives its status from the system every time it resumes:

- **Active** — Caller holds the screening role and contact access.
- **Limited** — screening works, but contact access is missing, so unknown-number blocking
  can't run (with one-tap re-grant).
- **Inactive** — Caller no longer holds the screening role (with one-tap re-enable through
  Android's system dialog). Even while Inactive, Caller keeps erasing blocked-call rows from
  the dialer as long as call-log access is granted.

Missing call-log access does not reduce screening — Caller still blocks calls — so it is shown
as a separate **"Blocked calls still show in your dialer"** card with a one-tap fix.

### Does Caller need to keep running or be opened?

No. Caller is not a foreground service and has no persistent notification, and you do not need
to open it after calls:

- **While Caller holds the call-screening role**, Android's Telecom layer binds
  `CallerScreeningService` on demand whenever a call arrives. On the OPPO CPH2239 tested here,
  after closing Caller completely from recent apps (process gone), the next unsaved call started
  Caller's process, was rejected, and left no dialer entry. The same happened even after
  **Force stop** — Telecom's binding un-stopped the package. Each screened call also sweeps any
  blocked rows left by others, so cleanup is effectively immediate.
- **When another app holds the role** (e.g. Truecaller or the Phone app's own screener), Caller
  still schedules a lightweight periodic WorkManager sweep — about every 15 minutes, batched by
  Android — that deletes any `BLOCKED_TYPE` rows the other blocker wrote. That job is re-armed
  after reboot and runs without opening Caller. OEM battery management (HyperOS/ColorOS) may
  defer it, so it is not instant in that situation; opening Caller sweeps immediately.
- **Force-stopping Caller** cancels Android's scheduled jobs until something starts Caller
  again — for example Telecom binding the screening service on the next call, or opening the
  app. There is no battery drain from a process kept alive; the periodic job is a single
  OS-batched call-log delete.

Set it up once and forget about it; open Caller again only to change rules, review blocked
calls, or manage the app lock.

### App lock

Optional, off until you enable it in **Settings → Security**:

- **Your own 4–6 digit PIN** plus **fingerprint/face** quick unlock (Android's `BiometricPrompt`).
  The PIN is stored only as a salted **PBKDF2-HMAC-SHA256** hash (120,000 iterations, random
  16-byte salt) — never in plain text.
- Five wrong PIN attempts start a 30-second cooldown that doubles with every further block of
  five, capped at 15 minutes. Counters and the cooldown are persisted, so killing the app doesn't
  reset the wait.
- The lock gates the **whole app** — dashboard recent activity, Blocked calls and settings — and
  re-engages the moment Caller leaves the foreground or the process restarts. Unlocked state
  lives only in RAM.
- Forgot the PIN? Biometrics still open the app when enabled; otherwise the only reset is
  clearing Caller's data, which also erases your blocked-call history.

## Permissions

The manifest declares **two runtime permissions**:

| Permission | Why |
|------------|-----|
| `READ_CONTACTS` | To recognize saved contacts so their calls always ring. Read into memory only; never modified, never exported. |
| `WRITE_CALL_LOG` | Used **only to delete** `BLOCKED_TYPE` rows from the system call log — rows written when Caller rejects a call and rows written when the Phone app's built-in blocking or another app blocks a call (see above). Deletion only: `READ_CALL_LOG` is not declared and the call log is never read. |

It also inherits normal (auto-granted, never prompted, no data access) permissions from its
libraries:

- AndroidX Biometric — `USE_BIOMETRIC`, `USE_FINGERPRINT` (optional app lock).
- AndroidX WorkManager — `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`,
  `FOREGROUND_SERVICE`. These let the periodic blocked-call cleanup run on schedule and survive
  reboots; the worker uses none of them to access the network or run a foreground service.
  `ACCESS_NETWORK_STATE` only reports connectivity state — there is no `INTERNET` permission.

Deliberately absent: `INTERNET`, `READ_CALL_LOG`, `READ_SMS`, location, accessibility services,
notification access, default-dialer replacement, and every other permission call blockers
usually ask for.
(`com.yash.caller.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` appears in the merged manifest —
it is an AndroidX-internal signature permission, not a real grant.)

`WRITE_CALL_LOG` is a hard-restricted permission on Android 11+. A normal install (the system
package installer from Files/Chrome, or `adb install`) whitelists restricted permissions at
install time, so Android's runtime dialog — "Allow Caller to access your phone call logs?" —
appears when Caller asks for it (onboarding asks with the others; existing installs see the
dashboard card). If an unusual installer strips restricted permissions, calls are still blocked;
only the dialer cleanup is unavailable.

Backups are disabled (`allowBackup="false"` + `dataExtractionRules`), so blocked-call history
can't leave the device via backup or device-transfer either.

## Build & install

Requirements: JDK 17+ (built with 21), Android SDK with platform 36.

```bash
# Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleDebug

# Install on a connected device
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Unit tests (70) and instrumented Compose UI tests (15, device required)
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

On first launch, Caller walks you through three system steps: contacts access, call-log cleanup
access, and the **caller ID & spam app** role. That's the whole setup — there is no account to
create. Existing installs keep their settings and permissions; if call-log access isn't granted
yet, the dashboard shows a one-tap card for it.

Prebuilt debug APKs are attached to [GitHub Releases](../../releases).

## Testing

| Suite | Tests | Covers |
|-------|-------|--------|
| `DecisionEngineTest` | 24 | Full blocking policy: precedence, fail-open, saved-contact override, spam/verification semantics |
| `ContactIndexTest` | 13 | Number matching across Indian/US/UK formats, regions, suffix fallback, freshness |
| `NumberNormalizerTest` | 5 | E.164 normalization via libphonenumber, garbage input |
| `ProtectionStatusTest` | 4 | Active / Limited / Inactive derivation |
| `EmergencyNumbersTest` | 2 | Emergency short codes are never blocked |
| `CallFormattingTest` | 4 | Display formatting of numbers and timestamps |
| `PinHasherTest` | 6 | PBKDF2 hashing: determinism, salting, constant-time verify, key length |
| `LockoutPolicyTest` | 6 | Wrong-attempt counting, doubling cooldowns, 15-minute cap, boundaries |
| `CallLogCleanupPolicyTest` | 6 | Call-log cleanup selection: type-only filter (any block reason), reject-time window, full sweep, bounded retries |
| `DashboardUiTest` *(instrumented)* | 6 | Compose UI: status, rules, toggles, callbacks, blocked list, missing call-log permission fix card |
| `LockScreenUiTest` *(instrumented)* | 9 | PIN entry/backspace, verifying state, cooldown countdown, wrong-attempt copy, biometric key visibility, PIN setup match/mismatch |

All 70 JVM tests and all 15 on-device Compose tests pass (instrumented run: OPPO CPH2239,
Android 11). The decision engine, contact matching, PIN hashing and call-log cleanup selection
are pure Kotlin with no Android dependencies, so the riskiest logic is fully unit-testable.

### Verified on a real device

On an OPPO CPH2239 (Android 11, ColorOS), with the debug builds:

**Live screening (calls placed from a second phone)**
- **Saved contact** → rang normally (`SCREENING_COMPLETED [Allow … contact exists]` from Telecom).
- **Unsaved number** → silently rejected before ringing, recorded in Caller's Blocked calls as
  "Not in contacts".
- **Hidden-ID call** (`#31#` / hide number) → rejected and recorded as "Private number" — so on
  this device restricted calls *are* delivered to the screening service (see Known limitations).
- **Outgoing call from the OPPO** → untouched; Caller never interferes with outgoing calls.
- While the app lock was enabled, incoming calls were still screened normally — the lock gates
  only the app's UI.

**Status, permission, role and settings**
- Setup through the real system flows: contacts permission, call-screening role
  (`dumpsys role`: `CALL_SCREENING holders=com.yash.caller`), dashboard **Active**.
- Contacts permission revoked via system settings → dashboard **Limited** → in-app
  "Allow contact access" path → system dialog → **Active**.
- Role removed via `cmd role remove-role-holder` → dashboard **Inactive** → in-app
  "Turn on call screening" → Android's role dialog → **Active**.
- Rule toggles persist across force-stop and cold restart (verified in the DataStore file).
- Manifest audited with `aapt2`: runtime permissions are `READ_CONTACTS` and `WRITE_CALL_LOG`;
  no `INTERNET`, no `READ_CALL_LOG`.

**Dialer call-log cleanup (v1.1.0)**
- Dashboard showed "Blocked calls still show in your dialer" → **Allow call-log access** →
  Android's dialog "Allow Caller to access your phone call logs?" → Allow → `WRITE_CALL_LOG`
  granted (`Cmd appops`: `WRITE_CALL_LOG: allow`); the card disappeared.
- The existing "blocked call" entry in the dialer (from four rejected calls) was erased right
  away; only the real missed/outgoing calls remained.
- Live call with Caller **closed completely from recent apps** (process gone): Telecom bound
  `CallerScreeningService` (`SCREENING_BOUND` → `SCREENING_COMPLETED [Reject …]`), Caller's
  history recorded the call, and the dialer list was unchanged — **no blocked entry, no new row**.
- Repeated the same call after `am force-stop com.yash.caller` (`stopped=true`): Telecom still
  started Caller, rejected the call, and left no dialer entry (the system flipped `stopped`
  back to `false` when it bound the service).
- `dumpsys telecom` still prints `[Reject, logged, …]` — that is the platform's own flag; the
  `BLOCKED_TYPE` row it writes is what Caller deletes.

**Automatic cleanup across blockers (v1.1.1)**
- Upgraded the OPPO CPH2239 in place from v1.1.0 to v1.1.1 with `adb install -r` (no uninstall):
  DataStore settings and the `READ_CONTACTS` / `WRITE_CALL_LOG` grants survived.
- At test time the call-screening role on the OPPO was held by another app
  (`com.familyonly.screener`), which made it a direct test of the non-role-holder path: opening
  Caller still scheduled the periodic work even though Caller does not hold the role.
  `dumpsys jobscheduler` listed `JOB #u0a360/1 com.yash.caller/androidx.work.impl.background.systemjob.SystemJobService`
  with the next run ~15 minutes out, and the first run executed immediately —
  `adb logcat -s CallerCleanup`: "Periodic call-log cleanup deleted 0 blocked row(s)" (no
  blocked rows were present at that moment; the type-only selection itself is covered by the
  policy unit tests).
- Manifest audited with `aapt2` for v1.1.1: runtime permissions are `READ_CONTACTS` and
  `WRITE_CALL_LOG`; normal library permissions are `USE_BIOMETRIC`, `USE_FINGERPRINT`,
  `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE`;
  no `INTERNET`, no `READ_CALL_LOG`.
- v1.1.1: 70/70 JVM unit tests and 15/15 on-device Compose tests pass. The role-holder live-call
  path (reject → delete row + sweep) was verified on v1.1.0 above and runs the same broader
  policy in v1.1.1; on this OPPO session the role was held by another app, so it was not re-run
  with a live call.

**App lock (v1.1.0)**
- Enabling stores only `app_lock_pin_salt` / `app_lock_pin_hash` in DataStore; wrong PIN shows
  "Wrong PIN. 4 attempts left." and persists `failed_attempts=1`; correct PIN unlocks.
- Cold start and returning from the background both re-lock: the system biometric prompt
  ("Unlock Caller") appears automatically, and "Use PIN" falls back to the PIN keypad.
- Change PIN works (new PIN unlocks); disabling the lock erases the hash, salt and length from
  storage and the app opens straight to the dashboard again.

To watch screening decisions on your own device:

```bash
adb shell dumpsys telecom | grep -E "SCREENING_(BOUND|COMPLETED)"   # works on all devices
adb logcat -s CallerScreening                                        # hidden on some OEM builds
```

and try: a saved contact (rings), an unsaved number (silently rejected), a hidden-ID call
(dial `#31#` before the number, or enable "Hide number" on the caller's phone), and an
outgoing call from the device itself (Caller stays silent — it never screens outgoing calls).

## Architecture

```
app/src/main/kotlin/com/yash/caller/
├── core/
│   ├── model/        ScreeningModels   — IncomingCall, decisions, reasons, ProtectionStatus
│   ├── decision/     DecisionEngine    — the entire blocking policy, pure Kotlin, no Android
│   ├── phone/        PhoneNormalizer (libphonenumber), ContactIndex (E.164 + suffix matching)
│   ├── calllog/      CallLogCleanupPolicy — type-only selection for deleting blocked-call rows
│   └── lock/         PinHasher (PBKDF2), LockoutPolicy, PinVerification — pure Kotlin
├── contacts/         ContactsRepository — ContentObserver, 30 s freshness, bounded sync refresh
├── data/
│   ├── prefs/        SettingsRepository, AppLockRepository — DataStore
│   └── db/           Room (blocked-call history)
├── screening/        CallerScreeningService (Telecom entry point, 5 s budget, fail-open),
│                     CallLogCleaner (deletes BLOCKED_TYPE rows — deletion only),
│                     CallLogCleanupWorker / Scheduler (WorkManager periodic sweep)
├── di/               AppContainer      — hand-rolled DI, no framework
└── ui/               Jetpack Compose (Material 3) — 4 screens + lock screen / PIN setup, single ViewModel
```

Design choices worth knowing:

- **The engine is pure.** `DecisionEngine.decide()` is a total function over
  `(IncomingCall, ProtectionSettings, contactsAvailable)` — trivially testable, no I/O.
- **Screening is bounded.** The service gives itself 1.5 s for settings and 1.5 s for
  contacts inside Android's 5 s deadline, then fails open.
- **Contacts are a snapshot, not a query.** Numbers are loaded into an in-memory index
  (normalized + digit-suffixed) so the screening path never does database work per call.
- **Manual DI.** One `AppContainer`; no Hilt/Dagger — the dependency graph is a handful of
  objects.
- **Background cleanup is delegated to the OS.** The periodic sweep is a WorkManager
  `CoroutineWorker` (one `contentResolver.delete` per run); no foreground service, no custom
  `AlarmManager` loop, no persistent notification.

## Design

Dark-only interface inspired by Linear and Vercel: near-black surfaces (`#050505`/`#111111`),
a single restrained accent, Inter (variable) bundled under its
[OFL license](app/src/main/assets/fonts/OFL.txt), and a four-color infinity mark generated
mathematically (Gerono lemniscate) by `tools/IconGenerator.java` — shipped as an adaptive
launcher icon with a monochrome layer for themed icons.

## Known limitations

Being honest about what a call blocker can and cannot do:

- **The spam rule needs carrier support.** Spam detection is only Android's
  `VERIFICATION_STATUS_FAILED` from STIR/SHAKEN (Android 11+, carrier-dependent). Many
  carriers — including most Indian ones — don't populate it, so the rule may rarely trigger.
  Caller never blocks on `NOT_VERIFIED` or `PASSED`, which avoids false positives at the cost
  of catching less spam.
- **Restricted calls are handled empirically, not by the book.** Android's documentation says
  calls with restricted caller ID may never reach a screening service; on the OPPO CPH2239
  tested here they *were* delivered, and Caller blocked them as "Private number". Behaviour can
  still differ across carriers and OEMs.
- **The app lock gates the UI, not the database.** It keeps the blocked-call history away from
  anyone who opens Caller, and the PIN is stored only as a salted PBKDF2 hash — but the Room
  database itself is not encrypted, so a rooted or forensically extracted device could read it.
- **Dialer cleanup is post-hoc and limited to the shared system call log.** Android always
  writes blocked calls to the call log as `BLOCKED_TYPE` for user-chosen screening apps
  (`setSkipCallLog` is ignored; confirmed in AOSP Android 11–15 and on-device) and for the
  Phone app's built-in blocking / other blockers (with different block reasons). Caller deletes
  those rows within a second or so while it holds the role, sweeps after every screened call,
  and runs the periodic WorkManager cleanup otherwise — so a row exists briefly before deletion,
  and when another app is the active blocker the periodic sweep can lag (to the next ~15-minute
  window, or longer if OEM battery management defers it). Rows logged by another app under a
  non-blocked type (for example as a missed call) cannot be safely distinguished from real
  missed calls. Other apps' private in-app history — and notifications they have already posted
  — are outside Caller's reach. Without call-log access, Android's "blocked call" entries stay
  in the dialer.
- **Screening survives closing the app, but don't disable it.** Clearing Caller from recent apps
  (and, on the tested OPPO, even Force stop) did not stop screening. If another app is made the
  caller-ID & spam app, Caller stops screening — the dashboard shows Inactive with a one-tap fix,
  while call-log cleanup continues via the periodic job and whenever Caller is opened. If you
  remove its call-screening role, revoke contacts, or disable the app, Android stops sending
  calls to it.
- **Fail-open by design.** Any error or timeout allows the call. Deliberate trade-off.
- **Android 10+ only.** The `CALL_SCREENING` role doesn't exist on older versions.
- **OEM screeners coexist.** Some skins (ColorOS, MIUI, HyperOS, …) run their own
  spam/harassment/unknown-number filters alongside the role holder; Caller only controls its own
  decisions. Caller's sweep erases the `BLOCKED_TYPE` log rows those features leave, but it
  cannot stop them from blocking calls or posting their own notifications or private history.
- **Debug builds are ~30 MB.** A release build with R8/minification shrinks this
  dramatically.

## Credits

Built with [Jetpack Compose](https://developer.android.com/compose), Room, DataStore,
[AndroidX Biometric](https://developer.android.com/jetpack/androidx/releases/biometric),
[AndroidX WorkManager](https://developer.android.com/jetpack/androidx/releases/work) and
Google's [libphonenumber](https://github.com/google/libphonenumber). Typeface:
[Inter](https://rsms.me/inter/) by Rasmus Andersson (SIL Open Font License).

## License

Code is released under the [MIT License](LICENSE). Inter is licensed separately under the
[SIL Open Font License](app/src/main/assets/fonts/OFL.txt).
