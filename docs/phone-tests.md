# Tests that run on the phone

The JVM tests (`./gradlew test`) cover `shared` and the rider's pure logic. These instrumented tests cover what only a real phone has: the Android Keystore, the phone's own location stack, and SQLCipher's native library. They live in `rider/src/androidTest` and are not part of CI, because CI has no phone.

| Test | What it proves on the device |
|---|---|
| `passport.SignerTest` (6) | The app's Keystore key (`KeySigner`) signs a demo passport and the shared `Verifier` says VALID. With the attestation chain and Google's roots it is VALID and `attestedNow`. A changed amount gives INVALID · TAMPERED, a swapped public key gives INVALID, and the QR and `.saakshi` encodings round-trip. The test uses the app's own key and never resets it. |
| `passport.VectorsTest` (4) | The files in `shared/test-vectors`, bundled as test assets, give the same verdicts on the phone's runtime as in `shared`'s JVM `VerifierTest`: valid, demo, tampered, wrong key, attested-to-a-test-root (INVALID · CHAIN against Google's roots), and v2 valid, band, restored, tampered and unknown field. |
| `shift.MockTest` (1) | A fix from the phone's `LocationManager` test provider (the Payout Sim's Fake location, `sim/Mock.kt`) is flagged as mock by Android, the integrity monitor records `MOCK_FIX`, and the signing gate refuses with `MOCK_LOCATION_RECENT`. It is skipped, with a message, when phone location is off or Saakshi is not the mock location app. |
| `data.StoreTest` (2) | The SQLCipher-encrypted Room store round-trips segments, payouts (dedupe, pending and confirmed) and integrity events, "Delete my data" empties it, and the file on disk is not plain SQLite. It uses its own `store-test.db`, so the app's `saakshi.db` is untouched. |

Last run: moto g32, Android 13 (API 33), 20 Dec 2026: **13 tests, 13 passed** in 5.2 s.

## Run them

Use JDK 17 and a phone with USB debugging on. The `dev` debug build has no `applicationIdSuffix`, so the app id is `in.saakshi.rider` and the test app is `in.saakshi.rider.test`.

```sh
export JAVA_HOME=$HOME/.local/opt/jdk-17.0.21.1+2 PATH=$HOME/.local/opt/jdk-17.0.21.1+2/bin:$HOME/Android/Sdk/platform-tools:$PATH
adb devices                                   # the phone must say "device", not "unauthorized"

./gradlew :rider:installDevDebug :rider:installDevDebugAndroidTest
adb shell appops set in.saakshi.rider android:mock_location allow   # for MockTest
adb shell cmd location set-location-enabled true                    # for MockTest
adb shell am instrument -w -r in.saakshi.rider.test/androidx.test.runner.AndroidJUnitRunner
```

`installDevDebug` replaces any `in.saakshi.rider` already on the phone. A release-signed install has a different signature, so uninstall it first, and its data goes with it.

One class only: add `-e class saakshi.rider.shift.MockTest` before the runner name.

The Gradle way also works, but it uninstalls the app and the test app when it finishes, and the mock location grant cannot be given between install and run, so `MockTest` is skipped:

```sh
./gradlew :rider:connectedDevDebugAndroidTest
```

Report: `rider/build/reports/androidTests/connected/`.

`MockTest` opens the app for a moment, because Android gives location only to an app in use. Keep the screen unlocked while it runs. Afterwards, turn location back off if you turned it on, and clear the mock app grant with `adb shell appops set in.saakshi.rider android:mock_location deny`.

## Compile only (no phone)

```sh
./gradlew :rider:assembleDevDebugAndroidTest :rider:ktlintCheck
```
