# Android implementation notes

## 1. Permissions

One app (`in.saakshi.rider`) with three roles (`architecture.md` D39). Rider permissions are asked only in a role that rides (Rider, Tester); the Lender role asks only for the camera. The role is chosen in first-run setup (step 2, after language). When a role that rides is used for the first time (for example after switching from Lender), the rider permission steps run then. Installs set up before roles existed start as Rider.

### Rider and Tester roles

| Permission | Why | When asked | Notes |
|---|---|---|---|
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | GNSS speed, the spoof checks | On first **Start shift** | Needed before the location-type foreground service starts |
| `FOREGROUND_SERVICE` | Shift recording keeps running | Normal (manifest only) | |
| `FOREGROUND_SERVICE_LOCATION` | Android 14+ requires a type-specific permission | Normal (manifest only) | |
| `POST_NOTIFICATIONS` | The ongoing shift notification (Android 13+) | On first **Start shift** | |
| Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE` on the service) | Reading payout alerts | From the Earnings screen; opens `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` | Explain clearly: "We read only amounts from the apps you choose. Text is never saved." If the switch is greyed out (Android 13+ sideload): Settings → Apps → Saakshi → ⋮ → Allow restricted settings |
| `RECORD_AUDIO` | Voice questions | First tap on the mic | |
| `WAKE_LOCK` | `PARTIAL_WAKE_LOCK` during a shift or logger session | Normal (manifest only) | |
| `HIGH_SAMPLING_RATE_SENSORS` | **Not declared** | — | Android 12+ needs it only above 200 Hz; the shift samples at 25 Hz and the logger at 50 Hz |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | The direct "Let app always run in background?" request | Keep Saakshi running → Turn off battery optimisation | Falls back to the battery-optimisation list if the request can't open |
| `BIND_QUICK_SETTINGS_TILE` (on the `shift.Tile` service) | Quick Settings **Shift** tile starts or ends a shift (D52) | Added by the rider: Settings → **Add Shift tile to Quick Settings** (Android 13+), or by editing the Quick Settings panel | Not a runtime permission; it only lets the system bind the tile. Taps open the transparent `shift.Trampoline` activity, so the service still starts while the app is visible |
| `ACCESS_BACKGROUND_LOCATION` | **Not requested** | — | Not needed: the service starts while the app is visible (also from the Shift tile, via its trampoline activity) |
| `ACTIVITY_RECOGNITION` | Optional shift start suggestion (Play services Activity Recognition Transition API, D54). The shift itself uses raw accelerometer and gyroscope, which need no permission | When **Suggest starting a shift when I start riding** is turned on (with `POST_NOTIFICATIONS` on Android 13+) | Denied: the setting stays off. Without Play services the setting is disabled |
| `RECEIVE_BOOT_COMPLETED` | Re-register the transition updates after a reboot (and `MY_PACKAGE_REPLACED` after an update) when the suggestion setting is on | Normal (manifest only) | `shift.TransitionReceiver`, not exported |
| `INTERNET` | **`demo` and `prod`: not requested** | — | Models are loaded from a folder the user picks. Only `src/dev/AndroidManifest.xml` adds INTERNET, for model download. `demo`/`prod` remove `INTERNET` and `ACCESS_NETWORK_STATE` merged in by libraries (`tools:node="remove"`) |

### Lender role (verifier)
- `CAMERA` (QR scan), asked from the Check tab's **Allow camera** button. `android.hardware.camera.any` is declared `required="false"`, so phones without a camera can still install and open files. No internet needed to verify.
- In `demo` and `prod` the manifest removes `INTERNET` and `ACCESS_NETWORK_STATE` that ML Kit merges in (`tools:node="remove"`).

### All roles
- `USE_BIOMETRIC`: switching role opens the system BiometricPrompt (fingerprint, or the device PIN, pattern or password). With no screen lock set, switching is refused.
- **App lock** (Settings → **Lock Saakshi**, off by default, any role) uses the same prompt: it asks when the app opens and when it comes back after more than 30 s in the background. Turning it off needs the lock too. If the phone no longer has a screen lock, the app lock turns itself off. The background time and the locked state are saved with the activity state, so a process kill does not skip the check. **Delete my data** keeps this setting.

How a role switch and the app lock use the screen lock (`role/Switch.kt`, `role/Lock.kt`, `MainActivity.kt`):

```mermaid
flowchart TD
    subgraph SWITCH["Switch role (Settings, Role; or the Rider-role dialog for a shared passport)"]
        A["Pick a role (Tester offered only when BuildConfig.TOOLS)"] --> B{"phone has a screen lock?"}
        B -- no --> C["Refused: set a screen lock first"]
        B -- yes --> D["BiometricPrompt: BIOMETRIC_STRONG or DEVICE_CREDENTIAL (API 30+), device credential (API 29)"]
        D -- success --> E["role saved; rider permission steps run on first use of a riding role"]
        D -- cancel or fail --> F["role unchanged"]
    end
    subgraph APPLOCK["App lock (Settings, Lock Saakshi; off by default)"]
        G["App opens, or returns after more than 30 s in the background"] --> H{"app lock on?"}
        H -- no --> OPEN["app shown"]
        H -- yes --> I{"phone still has a screen lock?"}
        I -- no --> J["app lock turns itself off"] --> OPEN
        I -- yes --> K["Locked screen: BiometricPrompt"]
        K -- success --> OPEN
    end
```

The Quick Settings tile is outside the app lock (D52): it asks for the phone's screen lock only when the phone itself is locked.

### Payout Sim (Tester role)
- `POST_NOTIFICATIONS`, asked from the **Allow notifications** button on the Payout Sim screen.
- `ACCESS_MOCK_LOCATION`, declared only in `src/dev/AndroidManifest.xml` and `src/demo/AndroidManifest.xml`, for the **Fake location** switch (`sim/Mock.kt`). It adds a GPS test provider that reports a fixed public coordinate once a second. It works only after Saakshi is chosen in Developer options → Select mock location app, and only while the phone's location is on.

## 2. Manifest snippets (rider)

```xml
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION"/>
<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
<uses-permission android:name="android.permission.RECORD_AUDIO"/>
<uses-permission android:name="android.permission.WAKE_LOCK"/>
<uses-permission android:name="android.permission.CAMERA"/>
<uses-permission android:name="android.permission.USE_BIOMETRIC"/>
<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"/>
<uses-permission android:name="android.permission.ACTIVITY_RECOGNITION"/>
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>
<uses-feature android:name="android.hardware.camera.any" android:required="false"/>

<service
    android:name=".shift.ShiftService"
    android:exported="false"
    android:foregroundServiceType="location"/>
<service
    android:name=".logger.LogService"
    android:exported="false"
    android:foregroundServiceType="location"/>

<!-- Quick Settings shift tile (D52); taps go through the no-history Trampoline activity -->
<service
    android:name=".shift.Tile"
    android:exported="true"
    android:permission="android.permission.BIND_QUICK_SETTINGS_TILE">
    <intent-filter>
        <action android:name="android.service.quicksettings.action.QS_TILE"/>
    </intent-filter>
</service>
<activity
    android:name=".shift.Trampoline"
    android:exported="false"
    android:noHistory="true"
    android:excludeFromRecents="true"
    android:taskAffinity=""
    android:theme="@android:style/Theme.Translucent.NoTitleBar"/>

<service
    android:name=".earnings.PayoutListener"
    android:exported="true"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService"/>
    </intent-filter>
</service>

<!-- Shift suggestion (D54): transition results, notification actions, boot and update -->
<receiver
    android:name=".shift.TransitionReceiver"
    android:exported="false">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED"/>
        <action android:name="android.intent.action.MY_PACKAGE_REPLACED"/>
    </intent-filter>
</receiver>
```

`MainActivity` also takes `QS_TILE_PREFERENCES` (long-press on the tile) and the VIEW and SEND filters for shared passports (`passport.md` §5).

What starts each component:

```mermaid
flowchart LR
    U["User taps Start shift"] --> MA["MainActivity (Compose UI)"]
    MA --> SS["ShiftService (foreground, location)"]
    QS["Quick Settings tap"] --> TILE["shift.Tile (TileService)"] --> TR["shift.Trampoline (transparent activity)"] --> SS
    PS["Play services activity transition"] --> RX["shift.TransitionReceiver"] --> N["Start your shift? notification"]
    N -- "Start shift tap" --> RX2["TransitionReceiver: START"] --> SS
    BOOT["BOOT_COMPLETED, MY_PACKAGE_REPLACED"] --> RX3["TransitionReceiver: re-register"]
    NL["Other apps' notifications"] --> PL["earnings.PayoutListener (NotificationListenerService)"] --> DB[("EventStore")]
    SIM["Payout Sim (in-app, saakshi.sim extra)"] --> PL
    LOG["Logger screen (dev)"] --> LS["logger.LogService (foreground, location)"]
    SHARE["Shared .saakshi or text"] --> MA
    SS --> DB
```


## 3. Sensors and battery

- Register the accelerometer and gyroscope with `samplingPeriodUs = 40_000` (25 Hz) and `maxReportLatencyUs = 10_000_000`. The sensor hub buffers events, and the app wakes every ~10 s.
- The logger (debug screen) records at **50 Hz** for training data. The production service runs at **25 Hz**; training downsamples to match.
- GPS: 10 s interval while VEHICLE, 60 s otherwise. Stop GPS entirely when the shift is off.
- With the phone's location off, a shift still records motion but gets no GPS fixes, so the speed and fake-location checks see nothing. The Shift tab shows a warning with a **Turn on location** button (`Settings.ACTION_LOCATION_SOURCE_SETTINGS`).
- Hold a `PARTIAL_WAKE_LOCK` while a shift or logger session runs: non-wakeup sensors stop when the CPU sleeps.
- The service is `START_NOT_STICKY` and persists the shift state. Wrap `startForeground` in try/catch.
- Run inference in batches when each sensor batch arrives, not per sample.
- The LLM loads lazily on the first pending notification and unloads after 2 min idle.
- The shift start suggestion (D54) uses Play services activity transitions, not our sensors, so nothing of ours runs until a transition arrives. Each wake-up is written to `files/telemetry/telemetry.csv` (dev and demo builds) as source `wake_vehicle` or `wake_bicycle`, so its battery cost can be measured on a phone. Not measured yet.
- Measure: battery % at start and end of a ≥ 60 min logged walk or ride, screen off. Report %/h. Not done yet. So far there is only an Android batterystats estimate on the Moto g32 (≈ 55 mAh/h ≈ 1.4 %/h, Saakshi only, 20 min, screen excluded, indoors; README "Proof").

## 4. OEM background limits (vivo / iQOO OriginOS, Xiaomi, Oppo, Realme, Samsung)

These Android skins kill background services aggressively. Add a **"Keep Saakshi running"** screen:
1. **Turn off battery optimisation** opens the direct "Let app always run in background?" request (`Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), falling back to the list (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`).
2. Show OEM-specific steps (auto-start, background activity, lock the app in recents) with screenshots per brand. See dontkillmyapp.com for each brand's steps.
3. Detect gaps: if no sensor batch arrives for > 2 min during a shift, show "Recording paused by the phone" in the timeline instead of silently losing time.
4. After a kill, on the next app open: record the gap and offer **Resume shift**.

## 5. Notifications

- Payout Sim is inside the app. It posts from the app's own package under fictional channel ids (`com.quickbite.partner` etc.), with the boolean extra `saakshi.sim = true`.
- The listener ignores the app's own notifications unless that flag is set and `BuildConfig.TOOLS` is true; flagged ones get source id `in.saakshi.payoutsim` (shown as "Payout Sim") and are always `demo = true`.
- The listener filters by the source allowlist before doing anything.
- Use `sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)` and `EXTRA_TEXT` / `EXTRA_BIG_TEXT`.
- Dedupe on `(package, sbn.key, notification.when, title+text hash)`, not `postTime`: an update or repost gets a new `postTime` and would double-count.

## 6. Keystore

```kotlin
val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
    .setDigests(KeyProperties.DIGEST_SHA256)
    .setAttestationChallenge(challengeBytes)      // see passport.md
    .apply { if (hasStrongBox) setIsStrongBoxBacked(true) }
    .build()
KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
    .apply { initialize(spec) }.generateKeyPair()
```
- `hasStrongBox = packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)`. If StrongBox key generation throws `StrongBoxUnavailableException`, retry without it.
- Read the attestation chain with `keyStore.getCertificateChain(ALIAS)`.
- One key per install. Uninstalling destroys it, which is intended: a new install is a new identity.

## 7. Storage and privacy

- Room with SQLCipher; the database key is wrapped by a separate Keystore AES key.
- Store: activity segments, a GNSS summary per segment (median speed in km/h, median accuracy in m, fix count; no coarse cell), payout entries, integrity events (MOCK_FIX and TELEPORT go here), passports issued.
- Don't store: raw coordinates, notification text, audio.
- **Delete my data** (Settings, roles that ride) deletes the rider tables (segments, payouts, integrity events, passports, consents), then runs a WAL checkpoint and `VACUUM` so deleted rows do not stay in free pages. It also deletes the signing key, the shared passport files and the `logs`, `telemetry` and `eval` folders, and resets settings. It also turns off the shift suggestion and clears any suggestion on screen (D54). It keeps the chosen role, first-run setup and the app lock setting. It holds the same lock as backup and restore (`Graph.records`), so it never runs in the middle of one.
- Segments carry `distanceM` (DB v4, migration `MIGRATE_3_4`, default 0): metres between accepted GPS fixes, never the coordinates (D49).
- Segments, payouts and integrity events carry `origin` (DB v5, `MIGRATE_4_5`, default empty): the subject of the backup key a restored row came from (D53).
- The Lender check history is a `checks` table in the same encrypted database (DB v3, migration `MIGRATE_2_3`). Each completed check (not unreadable input) stores the time, status, reason, passport ID (at most 64 characters), weekly income median in paise (none for INVALID, since that figure could be forged, and none for a BAND passport, which has no exact figure), the demo flag and, from DB v5 (`MIGRATE_4_5`), `restoredWeeks`; the newest 200 are kept. Delete my data and Forget trusted keys leave it. Settings → **Clear check history** (roles that verify, after a confirm) removes it.
- **Back up records** (Settings, roles that ride) writes a `.saakshibak` file through the system file picker (`ACTION_CREATE_DOCUMENT`); **Restore records** reads one through `ACTION_OPEN_DOCUMENT` (at most 32 MB either way). No storage permission is needed. The file is picked first and the passphrase asked after, so it never waits across another activity, and is not kept in saved instance state; cancelling deletes the empty file. The work runs in an app-scoped `Dispatchers.IO` job (`Graph.vault`) with a progress bar, so rotating or leaving Settings neither cancels it nor loses the result. Both are disabled while a shift, replay or the logger is running, so a backup never holds a shift still being re-segmented. Format and checks: D53. The key's certificate chain is judged at restore time; the backup's signed `createdAt` stands in only for a certificate that has expired since, and only when `createdAt` is at most 365 days back. A backup dated more than 1 day ahead of the phone's clock is refused.
- Lender role: **Forget trusted keys** clears the set of subjects proven by a full `.saakshi` file (`passport.md` §5). It does not touch the check history.

## 8. Build flavours

| Flavour | INTERNET | Debug screens (logger, replay, HUD toggle) | Use |
|---|---|---|---|
| `dev` | yes | yes | Day-to-day development |
| `demo` | no | logger hidden; replay and HUD visible | Round 2 release APK and Final demo |
| `prod` | no | no | Future |

- INTERNET comes only from `src/dev/AndroidManifest.xml`.
- All flavours use the same applicationId, `in.saakshi.rider` (no suffix); the verifier checks it in the attestation.
- `BuildConfig.TOOLS` is true in `dev` and `demo`: the Tester role, Payout Sim (with Fake location) and the bundled `samples/notifications.json` exist only there. Prod offers Rider and Lender only, and its manifest has no `ACCESS_MOCK_LOCATION`.
- Payout Sim is in the default earnings allowlist only in `dev` and `demo`.

## 9. UI notes

- **Earnings chart** (`earnings/Chart.kt`, `Ledger.kt` `bars()`): net confirmed income per IST week for the 13-week passport period, drawn with Canvas. Weeks with demo payouts are striped; a negative week is drawn at zero with a red mark. TalkBack reads a one-line summary (weeks, highest week, notes).
- The passport screen shows weekly active time as "X h Y min". Below 60 min of median weekly active time it does not show earnings per active hour ("Not enough recorded work to compute"), and the explanation and the LLM facts leave the per-hour figure out (`passport/Explain.kt` `rated()`). The signed payload and scoring are unchanged.
- Tapping the open tab again returns it to its top screen.
- The HUD's Force CPU row is a switch and the logger's label buttons report their selected state, for TalkBack.
- The DEMO DATA watermark uses the theme's error colour, so it stays readable in the dark theme.

## 10. Flows

### 10.1 Quick Settings shift tile (D52)

```mermaid
sequenceDiagram
    actor R as Rider
    participant QS as System UI
    participant T as shift.Tile
    participant TR as shift.Trampoline
    participant SS as ShiftService
    participant MA as MainActivity
    R->>QS: tap the Shift tile
    QS->>T: onClick()
    opt phone locked
        T->>QS: unlockAndRun (phone's screen lock)
    end
    T->>TR: startActivityAndCollapse (PendingIntent on API 34+, Intent before)
    TR->>TR: onResume: Toggle.tap(rider, running, located, gpsOn)
    alt running
        TR->>SS: stop
    else role cannot ride, or onboarding not finished
        TR->>MA: open the app
    else location permission missing
        TR->>MA: open the Shift tab (it asks)
    else phone location off
        TR->>SS: start
        TR->>MA: open the Shift tab (D46 warning)
    else
        TR->>SS: start
    end
    TR->>TR: finish()
    SS->>T: requestListeningState on start and end
    T->>QS: ACTIVE (On shift), INACTIVE (Off shift) or UNAVAILABLE
```

The trampoline runs in `onResume`, so the app counts as visible and Android 14+ lets it start the location foreground service without background location.

### 10.2 Shift start suggestion (D54)

```mermaid
sequenceDiagram
    participant PS as Play services
    participant RX as TransitionReceiver
    participant TS as Transitions
    participant SG as Suggest.now (shared)
    actor R as Rider
    participant SS as ShiftService
    Note over TS: sync() registers IN_VEHICLE and ON_BICYCLE ENTER when the setting is on, the role rides and permissions are granted. Called on app open (setting on), boot, app update, role change and setting change
    PS->>RX: transition result
    RX->>TS: wake(result)
    TS->>TS: log wake_vehicle or wake_bicycle to the telemetry CSV
    TS->>SG: enabled, role rides, not running, 30 min since last?
    alt yes
        TS->>R: notification "Looks like you're riding. Start your shift?"
        alt Start shift, location granted
            R->>RX: START
            RX->>TS: setting on and role rides?
            RX->>SS: start
        else Start shift, no location permission
            R->>R: app opens
        else Not now
            R->>RX: DISMISS: notification cleared
        end
    else no
        TS->>TS: nothing shown
    end
```

Turning the setting off, switching to Lender, and Delete my data call `sync()`, which removes the updates and clears a suggestion on screen. Not tested on a phone yet; battery cost not measured.

### 10.3 Backup and restore (D53)

```mermaid
sequenceDiagram
    actor R as Rider
    participant UI as Settings
    participant V as backup.Vault
    participant ST as EventStore
    participant B as Backup (shared)
    participant K as Keystore key
    R->>UI: Back up records
    UI->>R: system file picker (ACTION_CREATE_DOCUMENT), then passphrase twice
    UI->>V: save(uri, passphrase)
    V->>V: take Graph.records lock
    V->>ST: tables(): segments, payouts, integrity events, consents
    V->>B: seal(tables, createdAt)
    B->>K: sign canonical {v, createdAt, tables}
    K-->>B: signature, public key, attestation chain
    B->>B: AES-256-GCM, PBKDF2-HMAC-SHA256 600,000 iterations, random salt and IV
    B-->>V: .saakshibak bytes
    V->>R: written to the picked file
    R->>UI: Restore records
    UI->>R: system file picker (ACTION_OPEN_DOCUMENT), then passphrase
    UI->>V: restore(uri, passphrase)
    V->>V: take Graph.records lock
    V->>B: open(bytes)
    B->>B: decrypt (wrong passphrase or edited file fails here)
    B->>B: verify signature
    B->>B: Verifier.genuine: chain, this package and cert, dates at createdAt
    alt key not genuine and not a TOOLS build
        B-->>V: refused with the reason
    else genuine, or TOOLS build (rows marked demo)
        B-->>V: tables, demo flag, signer subject
        V->>ST: restore: one transaction, overlaps trimmed, duplicates skipped, origin set
        ST-->>V: added counts
        V->>UI: "Added N segments, N payouts, N integrity events"
    end
```

