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
- **One permission total:** contacts, so it knows who you trust.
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

Blocked calls are rejected before the phone rings, still written to the system call log
(marked as blocked), produce **no missed-call notification**, and are recorded in Caller's own
Blocked calls list with the reason.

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
  Android's system dialog).

## Permissions

The manifest declares **exactly one runtime permission**:

| Permission | Why |
|------------|-----|
| `READ_CONTACTS` | To recognize saved contacts so their calls always ring. Read into memory only; never modified, never exported. |

Deliberately absent: `INTERNET`, `READ_CALL_LOG`, `READ_SMS`, location, accessibility services,
default-dialer replacement, and every other permission call blockers usually ask for.
(`com.yash.caller.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` appears in the merged manifest —
it is an AndroidX-internal signature permission, not a real grant.)

Backups are disabled (`allowBackup="false"` + `dataExtractionRules`), so blocked-call history
can't leave the device via backup or device-transfer either.

## Build & install

Requirements: JDK 17+ (built with 21), Android SDK with platform 36.

```bash
# Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleDebug

# Install on a connected device
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Unit tests (52) and instrumented Compose UI tests (device required)
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

On first launch, Caller walks you through two system dialogs: contacts access and the
**caller ID & spam app** role. That's the whole setup — there is no account to create.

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
| `DashboardUiTest` *(instrumented)* | 5 | Compose UI: status, rules, toggles, callbacks, blocked list |

All 52 JVM tests and all 5 on-device Compose tests pass (instrumented run: OPPO CPH2239,
Android 11). The decision engine and contact matching are pure Kotlin with no Android
dependencies, so the riskiest logic is fully unit-testable.

### Verified on a real device

On an OPPO CPH2239 (Android 11, ColorOS), with the release-candidate debug build:

- Fresh install → onboarding → real system dialogs → role held (`dumpsys role`:
  `CALL_SCREENING holders=com.yash.caller`), contacts granted, dashboard **Active**.
- Layout verified at 1.15× font scale — onboarding fits above the fold.
- Denying contacts through system settings → dashboard flips to **Limited** with an in-app
  "Allow contact access" path → granting through the system dialog restores **Active**.
- Removing the screening role via `cmd role remove-role-holder` → dashboard flips to
  **Inactive** with a "Turn on call screening" path → Android's role dialog restores **Active**.
- Rule toggles persist across force-stop and cold restart (verified in the DataStore file).
- Manifest audited with `aapt2`: exactly `READ_CONTACTS`, no `INTERNET`, adaptive + themed
  (monochrome) icons present.

To verify screening decisions live, watch the service log while calling the device:

```bash
adb logcat -s CallerScreening
# -> "allowed reason=SAVED_CONTACT in 34ms"
# -> "blocked reason=NOT_IN_CONTACTS in 61ms"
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
│   └── phone/        PhoneNormalizer (libphonenumber), ContactIndex (E.164 + suffix matching)
├── contacts/         ContactsRepository — ContentObserver, 30 s freshness, bounded sync refresh
├── data/
│   ├── prefs/        SettingsRepository — DataStore (toggles + activation)
│   └── db/           Room (blocked-call history)
├── screening/        CallerScreeningService — Telecom entry point, 5 s budget, fail-open
├── di/               AppContainer      — hand-rolled DI, no framework
└── ui/               Jetpack Compose (Material 3) — 4 screens, single ViewModel
```

Design choices worth knowing:

- **The engine is pure.** `DecisionEngine.decide()` is a total function over
  `(IncomingCall, ProtectionSettings, contactsAvailable)` — trivially testable, no I/O.
- **Screening is bounded.** The service gives itself 1.5 s for settings and 1.5 s for
  contacts inside Android's 5 s deadline, then fails open.
- **Contacts are a snapshot, not a query.** Numbers are loaded into an in-memory index
  (normalized + digit-suffixed) so the screening path never does database work per call.
- **Manual DI.** One `AppContainer`; no Hilt/Dagger — the dependency graph is six objects.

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
- **Restricted calls behave inconsistently across OEMs.** Android's documentation says
  calls with restricted caller ID may never reach a screening service; in practice AOSP
  delivers them with an empty number, which Caller's Private rule catches. Verify on your
  own device with a hidden-ID call.
- **Fail-open by design.** Any error or timeout allows the call. Deliberate trade-off.
- **Android 10+ only.** The `CALL_SCREENING` role doesn't exist on older versions.
- **OEM screeners coexist.** Some skins (ColorOS, MIUI, …) run their own spam/harassment
  filters alongside the role holder; Caller only controls its own decisions.
- **Debug builds are ~30 MB.** A release build with R8/minification shrinks this
  dramatically.

## Credits

Built with [Jetpack Compose](https://developer.android.com/compose), Room, DataStore, and
Google's [libphonenumber](https://github.com/google/libphonenumber). Typeface:
[Inter](https://rsms.me/inter/) by Rasmus Andersson (SIL Open Font License).

## License

Code is released under the [MIT License](LICENSE). Inter is licensed separately under the
[SIL Open Font License](app/src/main/assets/fonts/OFL.txt).
