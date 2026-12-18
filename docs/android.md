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
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | The direct "Let app always run in background?" request | Keep Saakshi running → Turn off battery optimisation | Falls back to the battery-optimisation list if the request can't open |
| `ACCESS_BACKGROUND_LOCATION` | **Not requested** | — | Not needed: the service starts while the app is visible |
| `ACTIVITY_RECOGNITION` | **Not requested** | — | We use raw accelerometer and gyroscope, which need no permission |
| `INTERNET` | **`demo` and `prod`: not requested** | — | Models are loaded from a folder the user picks. Only `src/dev/AndroidManifest.xml` adds INTERNET, for model download. `demo`/`prod` remove `INTERNET` and `ACCESS_NETWORK_STATE` merged in by libraries (`tools:node="remove"`) |

### Lender role (verifier)
- `CAMERA` (QR scan), asked from the Check tab's **Allow camera** button. `android.hardware.camera.any` is declared `required="false"`, so phones without a camera can still install and open files. No internet needed to verify.
- In `demo` and `prod` the manifest removes `INTERNET` and `ACCESS_NETWORK_STATE` that ML Kit merges in (`tools:node="remove"`).

### All roles
- `USE_BIOMETRIC`: switching role opens the system BiometricPrompt (fingerprint, or the device PIN, pattern or password). With no screen lock set, switching is refused.

### Payout Sim (Tester role)
- `POST_NOTIFICATIONS`, asked from the **Allow notifications** button on the Payout Sim screen.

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
<uses-feature android:name="android.hardware.camera.any" android:required="false"/>

<service
    android:name=".shift.ShiftService"
    android:exported="false"
    android:foregroundServiceType="location"/>

<service
    android:name=".earnings.PayoutListener"
    android:exported="true"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService"/>
    </intent-filter>
</service>
```

## 3. Sensors and battery

- Register the accelerometer and gyroscope with `samplingPeriodUs = 40_000` (25 Hz) and `maxReportLatencyUs = 10_000_000`. The sensor hub buffers events, and the app wakes every ~10 s.
- The logger (debug screen) records at **50 Hz** for training data. The production service runs at **25 Hz**; training downsamples to match.
- GPS: 10 s interval while VEHICLE, 60 s otherwise. Stop GPS entirely when the shift is off.
- Hold a `PARTIAL_WAKE_LOCK` while a shift or logger session runs: non-wakeup sensors stop when the CPU sleeps.
- The service is `START_NOT_STICKY` and persists the shift state. Wrap `startForeground` in try/catch.
- Run inference in batches when each sensor batch arrives, not per sample.
- The LLM loads lazily on the first pending notification and unloads after 2 min idle.
- Measure: battery % at start and end of a ≥ 60 min logged walk or ride, screen off. Report %/h.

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
- **Delete my data** in Settings wipes the rider database and the signing key. It keeps the chosen role.
- The Lender check history (last 200 checks: time, verdict, passport ID, weekly median, demo flag) is a `checks` table in the same encrypted database (DB v3). Delete my data and Forget trusted keys leave it; Lender Settings → Clear check history removes it.
- Lender role: **Forget trusted keys** clears the set of subjects proven by a full `.saakshi` file (`passport.md` §5).

## 8. Build flavours

| Flavour | INTERNET | Debug screens (logger, replay, HUD toggle) | Use |
|---|---|---|---|
| `dev` | yes | yes | Day-to-day development |
| `demo` | no | logger hidden; replay and HUD visible | Round 2 release APK and Final demo |
| `prod` | no | no | Future |

- INTERNET comes only from `src/dev/AndroidManifest.xml`.
- All flavours use the same applicationId, `in.saakshi.rider` (no suffix); the verifier checks it in the attestation.
- `BuildConfig.TOOLS` is true in `dev` and `demo`: the Tester role, Payout Sim and the bundled `samples/notifications.json` exist only there. Prod offers Rider and Lender only.
- Payout Sim is in the default earnings allowlist only in `dev` and `demo`.

## Added 18 Dec
- **App lock** (Settings → Lock Saakshi, any role): asks for fingerprint or the screen lock when the app opens or returns after 30 s in the background; turning it off needs the lock; dropped if the phone has no screen lock. The background time is saved with the activity state so a process kill does not skip it.
- **Fake location** (Tester role, Payout Sim screen; `dev` and `demo` only): a GPS test provider. `ACCESS_MOCK_LOCATION` is declared only in the `dev` and `demo` manifests. Works only after Saakshi is chosen as the mock location app, and only while the phone's location is on.
- **Location off warning** on the Shift tab: with the phone's location off a shift gets no GPS, so speed and fake-location checks see nothing; the tab says so and links to location settings.
- **Earnings chart**: net income per IST week for the 13-week passport period, drawn with Canvas; weeks with demo payouts are striped.
