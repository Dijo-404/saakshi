# Android implementation notes

## 1. Permissions

### Saakshi (rider)

| Permission | Why | When asked | Notes |
|---|---|---|---|
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | GNSS speed, the spoof checks | On first **Start shift** | Needed before the location-type foreground service starts |
| `FOREGROUND_SERVICE` | Shift recording keeps running | Normal (manifest only) | |
| `FOREGROUND_SERVICE_LOCATION` | Android 14+ requires a type-specific permission | Normal (manifest only) | |
| `POST_NOTIFICATIONS` | The ongoing shift notification (Android 13+) | On first **Start shift** | |
| Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE` on the service) | Reading payout alerts | From the Earnings screen; opens `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` | Explain clearly: "We read only amounts from the apps you choose. Text is never saved." |
| `RECORD_AUDIO` | Voice questions | First tap on the mic | |
| `ACCESS_BACKGROUND_LOCATION` | **Not requested** | — | Not needed: the service starts while the app is visible |
| `ACTIVITY_RECOGNITION` | **Not requested** | — | We use raw accelerometer and gyroscope, which need no permission |
| `INTERNET` | **Release build: not requested** | — | Models are loaded from a folder the user picks. The debug flavour may add INTERNET for model download |

### Saakshi Check (verifier)
- `CAMERA` (QR scan). Nothing else. No internet needed to verify.

### Payout Sim
- `POST_NOTIFICATIONS`.

## 2. Manifest snippets (rider)

```xml
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION"/>
<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
<uses-permission android:name="android.permission.RECORD_AUDIO"/>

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
- Run inference in batches when each sensor batch arrives, not per sample.
- The LLM loads lazily on the first pending notification and unloads after 2 min idle.
- Measure: battery % at start and end of a ≥ 60 min logged walk or ride, screen off. Report %/h.

## 4. OEM background limits (vivo / iQOO OriginOS, Xiaomi, Oppo, Realme, Samsung)

These Android skins kill background services aggressively. Add a **"Keep Saakshi running"** screen:
1. Ask for "Ignore battery optimisation" via `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (a settings deep link, not the direct-request permission).
2. Show OEM-specific steps (auto-start, background activity, lock the app in recents) with screenshots per brand. See dontkillmyapp.com for each brand's steps.
3. Detect gaps: if no sensor batch arrives for > 2 min during a shift, show "Recording paused by the phone" in the timeline instead of silently losing time.

## 5. Notifications

- Payout Sim posts with its own package name, so the listener sees a real cross-app notification.
- The listener filters by the package allowlist before doing anything.
- Use `sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)` and `EXTRA_TEXT` / `EXTRA_BIG_TEXT`.
- Dedupe on `(package, postTime, text hash)` so updated or repeated notifications don't double-count.

## 6. Keystore

```kotlin
val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
    .setDigests(KeyProperties.DIGEST_SHA256)
    .setAttestationChallenge(challengeBytes)      // see PASSPORT_SPEC.md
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
- Store: activity segments, a GNSS summary per segment (median speed, accuracy, isMock count, a coarse cell), payout entries, integrity events, passports issued.
- Don't store: raw coordinates, notification text, audio.
- **Delete my data** in Settings wipes the database and the signing key.

## 8. Build flavours

| Flavour | INTERNET | Debug screens (logger, replay, HUD toggle) | Use |
|---|---|---|---|
| `dev` | yes | yes | Day-to-day development |
| `demo` | no | logger hidden; replay and HUD visible | Round 2 release APK and Final demo |
| `prod` | no | no | Future |
