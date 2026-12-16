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
| Python | 3.12 | For `/ml`. `uv pip install -r ml/requirements.txt --extra-index-url https://download.pytorch.org/whl/cpu` |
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
- ML: torch (CPU), litert-torch, ai-edge-litert, numpy, pandas, scikit-learn, lightgbm, matplotlib

## 3. Clone and build
```bash
git clone https://github.com/Dijo-404/saakshi.git
cd saakshi
./gradlew :rider:assembleDevDebug :check:assembleDebug :sim:assembleDebug
adb install -r rider/build/outputs/apk/dev/debug/rider-dev-debug.apk
```

## 4. Model files
| File | Size (approx.) | Where it goes |
|---|---|---|
| `activity_v*.tflite` + `norm.json` + `labels.json` | < 1 MB | **Committed** in `rider/src/main/assets/models/` (ships in the APK) |
| LLM `.litertlm` (Gemma 3 1B IT, int4) | ~0.6 GB | Phone: `/sdcard/Android/data/in.saakshi.rider/files/models/llm/` |
| STT packs (Whisper-small ta, hi; Whisper-tiny en) | ~100–360 MB each | Phone: `.../files/models/stt/{en,ta,hi}/` |

Until the activity model exists, the app runs a heuristic classifier (variance of |a| plus GNSS speed) and the HUD says so. The LLM and STT files are not in git. [`models.txt`](models.txt) says where to download them and how to load them, with **Settings → Models → Load from folder** or `adb push`; it ships in the release as `models-README.txt`. The team keeps a zip of the exact model files in Drive at `saakshi-data/models/`, linked from the release notes.

## 5. Signing keys
- **Debug:** the default debug keystore.
- **Release:** `saakshi-release.jks`, kept outside the repo and never in git. Create it once:
  ```bash
  scripts/keystore.sh
  ```
  It asks for a password, writes `~/.saakshi/saakshi-release.jks` (override with `SAAKSHI_KEYSTORE=/path`), and prints the certificate SHA-256 and the lines to add to `~/.gradle/gradle.properties`:
  ```
  SAAKSHI_KEYSTORE=/home/you/.saakshi/saakshi-release.jks
  SAAKSHI_KEYSTORE_PASSWORD=...
  SAAKSHI_KEY_ALIAS=saakshi
  SAAKSHI_KEY_PASSWORD=...
  SAAKSHI_RIDER_CERT_SHA256=<64 hex chars; comma-separate several>
  ```
  Back up the keystore and its password privately: a rider build signed with any other key fails the verifier's pin.
- A release build of the verifier fails unless `SAAKSHI_RIDER_CERT_SHA256` is set; Gradle turns it into `BuildConfig.RIDER_CERT_SHA256`. Don't edit `BuildConfig` by hand.

## 6. Making the Round 2 release
```bash
scripts/release.sh
```
It builds `:rider:assembleDemoRelease :check:assembleRelease :sim:assembleRelease`, runs `scripts/manifest.sh`, verifies each APK signature with `apksigner` (build-tools 37.0.0), checks that the verifier pins the rider APK's signing certificate, and fills `dist/` (git-ignored):

| `dist/` file | From |
|---|---|
| `saakshi-rider-round2.apk` | rider `demoRelease` |
| `saakshi-check-round2.apk` | check `release` |
| `payout-sim-round2.apk` | sim `release` |
| `demo-ride.csv` | `ml/data/sample/demo-ride.csv` |
| `models-README.txt` | `docs/models.txt` |

Then:
1. GitHub → Releases → **Draft a new release** → tag `round2` → attach the five files from `dist/`.
2. Paste the judge quick test (below) into the release notes.
3. Install from the release page on a phone that has never had the app, and run the quick test.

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
uv venv --python 3.12 .venv
uv pip install -r requirements.txt --extra-index-url https://download.pytorch.org/whl/cpu
.venv/bin/python pipeline.py --synthetic          # smoke test on SYNTHETIC data (~30 s)
.venv/bin/python prepare.py --raw data/raw --report data/coverage.md   # daily coverage check
.venv/bin/python pipeline.py                      # real data: prepare, baseline, train, export, evaluate, gates
.venv/bin/python pipeline.py --install            # copy the shipped model into rider/src/main/assets/models/
```
Stages are cached by input hash; `--force` reruns everything. `ml/README.md` has the details.

## 9. CI
`.github/workflows/ci.yml` runs on every push and pull request:
- **android:** JDK 17, SDK platform 37.2 and build-tools 37.0.0, then `./gradlew test`, the dev/demo rider, check and sim debug APKs, `:rider:lintDemoDebug`, and `scripts/manifest.sh` (rider demo/prod and check have no `INTERNET` or `ACCESS_NETWORK_STATE`; rider dev has `INTERNET`). The sherpa-onnx AAR is cached, keyed on its SHA-256.
- **ml:** Python 3.12 with uv, `ml/requirements.txt` with CPU-only torch, then `pytest ml/tests -q -m "not slow"`.

Run the manifest check locally after a build:
```bash
./gradlew :rider:processDevDebugManifest :rider:processDemoDebugManifest :rider:processProdDebugManifest :check:processDebugManifest
scripts/manifest.sh
```
