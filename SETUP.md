# Setup, builds and releases

## 1. Tools
| Tool | Version | Notes |
|---|---|---|
| Android Studio | Latest stable | With Android SDK Platform 37.2 and Platform-Tools (adb) |
| JDK | 17 | Bundled with Android Studio |
| Gradle | Wrapper 9.9.4 | Kotlin DSL (`build.gradle.kts`), version catalogue `gradle/libs.versions.toml` |
| Android Gradle Plugin | 9.5.3 | Built-in Kotlin (no separate Kotlin Android plugin) |
| Kotlin / KSP | 2.5.0 / 2.3.15 | |
| compileSdk / minSdk | 37.2 / 29 | Compose BOM 2026.12.00 needs compileSdk ≥ 37.1 |
| Python | 3.11 | For `/ml`. `pip install -r ml/requirements.txt` |
| A real Android phone | Android 10+ | Sensors and Keystore don't behave realistically on emulators |

## 2. Main dependencies (pin versions in `libs.versions.toml`)
- Jetpack Compose (BOM), Navigation, Lifecycle, Room, WorkManager (not for the shift service)
- SQLCipher for Android
- LiteRT (TensorFlow Lite runtime) for the activity model
- LiteRT-LM Kotlin for the LLM
- sherpa-onnx Android AAR for speech-to-text
- CameraX + ML Kit Barcode Scanning, the bundled `com.google.mlkit:barcode-scanning` (verifier); ZXing core (QR generation)
- kotlinx-serialization, kotlinx-coroutines
- JUnit 4, Robolectric, Compose UI tests
- ML: torch, ai-edge-torch, numpy, pandas, scikit-learn, lightgbm, matplotlib

## 3. Clone and build
```bash
git clone https://github.com/Dijo-404/saakshi.git
cd saakshi
./gradlew :app-rider:assembleDevDebug :app-verifier:assembleDebug :tools:payout-sim:assembleDebug
adb install -r app-rider/build/outputs/apk/dev/debug/app-rider-dev-debug.apk
```

## 4. Model files
| File | Size (approx.) | Where it goes |
|---|---|---|
| `activity_v*.tflite` + `norm.json` + `labels.json` | < 1 MB | **Committed** in `app-rider/src/main/assets/models/` (ships in the APK) |
| LLM `.litertlm` (small Gemma, int4) | ~0.5–1.5 GB | Phone: `/sdcard/Android/data/in.saakshi.rider/files/models/llm/` |
| STT packs (Whisper-small ta, hi; Whisper-tiny en) | ~100–360 MB each | Phone: `.../files/models/stt/{ta,hi,en}/` |

Until the activity model exists, the app runs a heuristic classifier (variance of |a| plus GNSS speed) and the HUD says so. The LLM and STT files are not in git. Copy them with adb:
```bash
adb shell mkdir -p /sdcard/Android/data/in.saakshi.rider/files/models/llm
adb push gemma.litertlm /sdcard/Android/data/in.saakshi.rider/files/models/llm/
```
Or, in the app: **Settings → Models → Load from folder** (Storage Access Framework picker). The team keeps a zip of the exact model files in Drive at `saakshi-data/models/`, linked from the release notes.

## 5. Signing keys
- **Debug:** the default debug keystore.
- **Release:** `saakshi-release.jks`. Keep it in a private place, never in git. Path and passwords go in `~/.gradle/gradle.properties`:
  ```
  SAAKSHI_KEYSTORE=/path/saakshi-release.jks
  SAAKSHI_KEYSTORE_PASSWORD=...
  SAAKSHI_KEY_ALIAS=saakshi
  SAAKSHI_KEY_PASSWORD=...
  # comma-separated hex SHA-256 of the rider release cert (keytool -list -v -keystore saakshi-release.jks)
  SAAKSHI_RIDER_CERT_SHA256=...
  ```
- A release build of the verifier fails unless `SAAKSHI_RIDER_CERT_SHA256` is set; Gradle turns it into `BuildConfig.RIDER_CERT_SHA256`. Don't edit `BuildConfig` by hand.

## 6. Making the Round 2 release
```bash
./gradlew :app-rider:assembleDemoRelease :app-verifier:assembleRelease :tools:payout-sim:assembleRelease
```
1. Rename to `saakshi-rider-round2.apk`, `saakshi-check-round2.apk`, `payout-sim-round2.apk`.
2. GitHub → Releases → **Draft a new release** → tag `round2` → attach the three APKs, `demo-ride.csv` and `models-README.txt`.
3. Paste the judge quick test (below) into the release notes.
4. Install from the release page on a phone that has never had the app, and run the quick test.

## 7. Judge quick test
Copy this section into the release notes.
**Needs:** one Android 10+ phone (two for the verifier step), about 5 minutes. No riding required.

1. Install `saakshi-rider-round2.apk`, `payout-sim-round2.apk` and, on a second phone if you have one, `saakshi-check-round2.apk`. Allow installs from your browser.
2. Open **Saakshi** → choose a language → allow location and notifications. Open **Payout Sim** once → allow notifications.
3. **Replay a ride:** Settings → Demo → **Replay sample ride** → 20× speed. Watch the shift timeline fill with riding, drop-off and waiting. (Everything made this way is marked DEMO.)
4. **Payout:** Earnings → **Allow notification access** → enable Saakshi. Open **Payout Sim** → tap **Send sample payout**. Back in Saakshi, the payout appears; tap ✓ to confirm. If the notification-access switch is greyed out (Android 13+ sideload): Settings → Apps → Saakshi → ⋮ → **Allow restricted settings**, then try again.
5. **Passport:** tap **Income Passport** → a QR appears with a DEMO label.
6. **Verify:** in Saakshi, Share the passport file (`.saakshi`) to the phone with **Saakshi Check** (or save it on the same phone) → Saakshi Check → **Open file**. You'll see VALID (green) with a DEMO DATA watermark. Then **scan** the QR: it is green too. Saakshi Check turns green only after it has checked the full file once; a QR scan before that shows yellow "SIGNATURE OK · KEY NOT VERIFIED" with the DEMO DATA watermark. (Pasting the QR text works like a scan.)
7. **Voice (optional, needs the model files):** tap the mic and ask "How much did I earn this week?"
8. **Spoof test (optional, run last):** install any fake-GPS app, enable it in Developer options → Mock location app, start a shift for a minute, then tap Income Passport. Saakshi refuses to sign. Afterwards, reset with Settings → **Delete my data**.

**Known limit:** Play Protect may block a browser install. Fallback: `adb install <apk>`.

## 8. ML environment
```bash
cd ml
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
python prepare.py --raw data/raw --out data/windows.npz
python baseline.py && python train_cnn.py && python export.py && python evaluate.py
```
