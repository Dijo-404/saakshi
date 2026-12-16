# Setup, builds and releases

## 1. Tools
| Tool | Version | Notes |
|---|---|---|
| Android Studio | Latest stable | With the Android SDK for the latest API level and Platform-Tools (adb) |
| JDK | 17 | Bundled with Android Studio |
| Gradle | Wrapper in the repo | Kotlin DSL (`build.gradle.kts`), version catalogue `gradle/libs.versions.toml` |
| Python | 3.11 | For `/ml`. `pip install -r ml/requirements.txt` |
| A real Android phone | Android 10+ | Sensors and Keystore don't behave realistically on emulators |

## 2. Main dependencies (pin versions in `libs.versions.toml`)
- Jetpack Compose (BOM), Navigation, Lifecycle, Room, WorkManager (not for the shift service)
- SQLCipher for Android
- LiteRT (TensorFlow Lite runtime) for the activity model
- LiteRT-LM Kotlin for the LLM
- sherpa-onnx Android AAR for speech-to-text
- CameraX + ML Kit Barcode Scanning (verifier); ZXing core (QR generation)
- kotlinx-serialization, kotlinx-coroutines
- JUnit, Robolectric, Compose UI tests
- ML: torch, ai-edge-torch, numpy, pandas, scikit-learn, lightgbm, matplotlib

## 3. Clone and build
```bash
git clone https://github.com/Dijo-404/saakshi.git
cd saakshi
./gradlew :app-rider:assembleDevDebug :app-verifier:assembleDebug :tools:payout-sim:assembleDebug
adb install -r app-rider/build/outputs/apk/dev/debug/app-rider-dev-debug.apk
```

## 4. Model files (not in git)
| File | Size (approx.) | Where it goes |
|---|---|---|
| `activity_v*.tflite` + `norm.json` + `labels.json` | < 1 MB | In the APK: `app-rider/src/main/assets/models/` |
| LLM `.litertlm` (small Gemma, int4) | ~0.5–1.5 GB | Phone: `/sdcard/Android/data/in.saakshi.rider/files/models/llm/` |
| STT packs (Whisper-small ta, hi; Whisper-tiny en) | ~100–360 MB each | Phone: `.../files/models/stt/{ta,hi,en}/` |

Copy them with adb:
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
  ```
- Put the release certificate's SHA-256 (`keytool -list -v -keystore saakshi-release.jks`) into the verifier as `BuildConfig.RIDER_CERT_SHA256`.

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
2. Open **Saakshi** → choose a language → allow location and notifications.
3. **Replay a ride:** Settings → Demo → **Replay sample ride** → 10× speed. Watch the shift timeline fill with riding, drop-off and waiting. (Everything made this way is marked DEMO.)
4. **Payout:** Earnings → **Allow notification access** → enable Saakshi. Open **Payout Sim** → tap **Send sample payout**. Back in Saakshi, the payout appears; tap ✓ to confirm.
5. **Passport:** tap **Income Passport** → a QR appears with a DEMO label.
6. **Verify:** on the second phone, open **Saakshi Check** → scan. You'll see VALID with a DEMO DATA watermark. (One phone only: Share → save the file → open it in Saakshi Check.)
7. **Spoof test (optional):** install any fake-GPS app, enable it in Developer options → Mock location app, start a shift for a minute, then tap Income Passport. Saakshi refuses to sign.
8. **Voice (optional, needs the model files):** tap the mic and ask "How much did I earn this week?"

## 8. ML environment
```bash
cd ml
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
python prepare.py --raw ../data/raw --out data/windows.npz
python baseline.py && python train_cnn.py && python export.py && python evaluate.py
```
