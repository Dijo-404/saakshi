<p align="center"><img src="docs/media/readme/banner.svg" width="100%" alt="Saakshi: your phone is your payslip. iQOO Builders Cup 2026, FinTech and Commerce, Team Horizon."></p>

<p align="center">
  <b>An offline Android app that turns a gig worker's phone sensors and payout alerts into a signed Income Passport a lender checks by QR.</b>
</p>

<p align="center">
  <a href="#try-it-in-two-minutes">Try it</a> ·
  <a href="https://saakshi-passport.vercel.app">Browser demo</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#proof">Proof</a> ·
  <a href="#whats-real">What's real</a> ·
  <a href="#why-lenders-care">Why lenders care</a> ·
  <a href="#run-from-source">Run from source</a> ·
  <a href="#repo-map">Repo map</a>
</p>

<p align="center">
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-111111">
  <img alt="Kotlin and Compose" src="https://img.shields.io/badge/Kotlin-Compose-C8460D">
  <img alt="No INTERNET permission in demo and prod" src="https://img.shields.io/badge/demo%20%26%20prod-no%20INTERNET%20permission-13862E">
  <img alt="On-device AI" src="https://img.shields.io/badge/AI-on%20device-F08048">
  <img alt="Demo data labelled" src="https://img.shields.io/badge/demo%20data-labelled%20DEMO-FED54A">
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-F4F2ED"></a>
</p>

**Judging? Two minutes, no gig job, no internet.** No Android phone? Try the [browser demo](https://saakshi-passport.vercel.app): it signs a DEMO passport in your browser and checks it, nothing to install.

1. Install the APK from [the latest release](https://github.com/Dijo-404/saakshi/releases/latest) (v0.4.0) on an Android 10+ phone with a screen lock. Airplane mode can stay on the whole time.
2. Open Saakshi, pick a language, then pick the **Tester** role and allow location and notifications.
3. **Settings → Replay sample ride → 20×.** The Shift tab fills with RIDING, DROP_OFF and WAITING segments, all marked DEMO.
4. **Earnings → Allow notification access**, then **Settings → Payout Sim → Send sample payout (n01)**. A pending ₹1,240.50 DEMO payout appears on Earnings. Tap **Confirm**.
5. **Passport → Generate Income Passport.** A QR appears with a DEMO label.
6. **Share full passport → Saakshi.** The Check tab shows VALID (green) with a DEMO DATA watermark. On a second phone in the **Lender** role, scanning the QR first gives yellow "SIGNATURE OK · KEY NOT VERIFIED", and green once that phone has opened the `.saakshi` file.

The full release checklist is the [demo acceptance test in CLAUDE.md](CLAUDE.md#demo-acceptance-test-must-pass-before-release) (adds voice, the fake-location refusal and role switching). Ready-made good and bad passports are in [`shared/test-vectors/`](shared/test-vectors): `tampered-amount.qr.txt` must read INVALID. Green VALID needs a real phone: an emulator's key attestation does not chain to Google's root, so the verifier rejects it, as designed.

## What it does

<table>
<tr>
<td width="33%" valign="top"><img src="docs/media/readme/timeline.png" alt="Shift tab with riding, drop-off and waiting segments, each marked DEMO"><br><b>Shift witness.</b><br>Motion and GPS feed an activity classifier and a rule-based segmenter, which build the day's timeline on the phone.</td>
<td width="33%" valign="top"><img src="docs/media/readme/earnings-pending.png" alt="Earnings tab with a pending ₹1,240.50 DEMO payout and Confirm button"><br><b>Earnings capture.</b><br>A notification listener reads payout alerts. Regex first, the on-device LLM for the rest, and the rider confirms every entry.</td>
<td width="33%" valign="top"><img src="docs/media/readme/passport-qr.png" alt="Passport tab with validity choice, income range switch and a QR marked DEMO"><br><b>Income Passport.</b><br>13 weeks of income and hours, signed by a Keystore key. Valid for 7, 30 or 90 days. Shared as a QR or a <code>.saakshi</code> file.</td>
</tr>
<tr>
<td width="33%" valign="top"><img src="docs/media/readme/lender-key-not-verified.png" alt="Lender Check tab showing yellow SIGNATURE OK, KEY NOT VERIFIED with DEMO DATA watermark"><br><b>Lender check.</b><br>Signature, key attestation and expiry, checked offline. A QR from a key the phone has not verified yet shows yellow, not green.</td>
<td width="33%" valign="top"><img src="docs/media/readme/loan-guide.png" alt="Loan guide with tenure buttons, interest field, largest safe EMI and the loan it repays"><br><b>Loan guide.</b><br>The largest safe monthly EMI and the loan it repays, from net income after fuel. Labelled "Guide only: your lending policy decides".</td>
<td width="33%" valign="top"><img src="docs/media/readme/expired.png" alt="Lender Check tab showing EXPIRED in orange"><br><b>Expiry.</b><br>After its validity window a passport reads EXPIRED, and the lender is told to ask for a new one.</td>
</tr>
<tr>
<td width="33%" valign="top"><img src="docs/media/readme/income-range.png" alt="Lender result showing weekly income as a range ₹5,000 to ₹6,000"><br><b>Income range.</b><br>The rider can share a band such as ₹5,000–₹6,000 a week instead of exact figures. The lender sees that the rider chose a range.</td>
<td width="33%" valign="top"><img src="docs/media/readme/coach-tamil.png" alt="Passport tab in Tamil with the loan-readiness card and the Who saw my passport log"><br><b>Coach, in Tamil.</b><br>Up to three rule-based tips toward a loan-ready passport, and a log of who saw it. English, Tamil and Hindi.</td>
<td width="33%" valign="top"><img src="docs/media/readme/shift-tile.png" alt="Android Quick Settings panel with the Saakshi Shift tile showing On shift"><br><b>Shift tile.</b><br>Start or end a shift from Quick Settings. An opt-in notification can also suggest starting one when riding begins.</td>
</tr>
</table>

All nine screenshots are from an Android emulator (x86_64, android-36), test build, with sample data marked DEMO, on 20 Dec 2026. They are not from a phone.

**Not only delivery.** At setup (or in Settings) the worker picks one of six kinds of work, and the kind picks how a shift is captured:

| Kind of work | Capture mode | What the phone records |
|---|---|---|
| Delivery, rides, logistics | MOTION | Motion and GPS, as above: riding, drop-off, waiting |
| Home services, care and domestic work | VISITS | The same timeline; still time reads "At a job" and counts as work time |
| Online freelance work | PAYOUT_ONLY | GPS off. Income comes from confirmed payouts; a shift is still needed for work time |

The choice stays on the phone and is not in the signed passport, so a lender sees the same fields for every kind of work. The regex parser also reads ride fares, porter trips, job payouts, transfers and milestones in English, Hindi, Hinglish and Tamil. Details and limits: [docs/gig-types.md](docs/gig-types.md).

Also built:
- **Integrity checks.** Mock location, impossible jumps and speed-versus-motion mismatch. A recent mock location makes the passport refuse to sign (`MOCK_LOCATION_RECENT`). Three soft anomaly flags, shown on the Passport tab and in the passport's explanation with the events behind them, never blocking and not signed: BACKDATED (a payout stored after one dated more than 48 h later), PAYOUT_WITHOUT_SHIFT (an earning with no shift in the 12 h before it; skipped for online freelance work) and INCOME_JUMP (a week above 3× the median of at least 3 earlier weeks). See [docs/anomaly.md](docs/anomaly.md).
- **Bank-matched payouts.** The worker shares or pastes a bank credit SMS into Saakshi. It matches a confirmed payout on the exact amount, from the payout day to 3 days after, one to one, and the payout gets a Bank-matched badge. No SMS permission (no `READ_SMS`): only messages the worker hands over are read, and only the amount, day, last 4 account digits and a hash of the reference are kept. The count shows on the phone; the signed payload is unchanged. See [docs/bank-sms.md](docs/bank-sms.md).
- **Lender tools.** VALID, KEY NOT VERIFIED (yellow), EXPIRED and INVALID verdicts; Recent checks history (newest 200, encrypted); PDF report. A [browser verifier](https://saakshi-passport.vercel.app) checks a `.saakshi` file or QR text without installing the app.
- **Rider tools.** Offline JSON export of the passport for lender systems (Passport tab); fuel cost per km and net income; encrypted backup and restore (`.saakshibak`); voice questions in English, Tamil and Hindi; app lock with fingerprint or screen lock; roles (Worker, Lender, Tester) with the screen lock needed to switch.
- **Privacy.** The core loop runs offline. The `demo` and `prod` builds have no INTERNET permission, checked in CI by `scripts/manifest.sh`. Raw coordinates, notification text and audio are not stored. Only the signed summary leaves the phone, and only when the rider shares it.

## Try it in two minutes

Download the APK from [Releases](https://github.com/Dijo-404/saakshi/releases/latest) and follow the six steps above. The longer version, with fixes for greyed-out notification access on Android 13+ sideloads, is [docs/setup.md §7](docs/setup.md#7-judge-quick-test).

No Android phone to hand: [the browser demo](https://saakshi-passport.vercel.app) replays a sample week, signs a DEMO passport with WebCrypto and checks it on the same page. It shows the format, not the app: no sensors, no Keystore and no key attestation. The browser does not check the attestation chain, so its best result for any passport, including a real phone's, is yellow KEY NOT VERIFIED. Everything it signs is marked DEMO.

<details>
<summary>Optional: voice and the on-device LLM</summary>

The APK works without extra files: payouts use the regex parser and voice is off. To try voice questions or the LLM parser, copy the model files to the phone as described in [docs/models.txt](docs/models.txt). Nothing is downloaded by the app.
</details>

## How it works

```mermaid
flowchart TB
  subgraph phone["Rider's phone (offline)"]
    S["Motion sensors + GPS"] --> C["Activity classifier<br/>(LiteRT model or heuristic)"]
    C --> SG["Shift segmenter<br/>riding · drop-off · waiting"]
    S --> IM["Integrity monitor<br/>mock location · jumps · speed vs motion"]
    N["Payout notifications"] --> P["Regex parser,<br/>then on-device LLM"]
    P --> R["Rider confirms"]
    SG --> DB[("Encrypted event store")]
    R --> DB
    IM --> DB
    DB --> SC["Scoring engine<br/>(deterministic Kotlin)"]
    SC --> K["Keystore signs<br/>Income Passport"]
    IM -. "recent mock location: refuse" .-> K
  end
  K --> Q["QR code"]
  K --> F[".saakshi file"]
  subgraph lender["Lender's phone (offline)"]
    V["Verifier<br/>signature · key attestation · expiry"]
    V --> OUT["VALID / KEY NOT VERIFIED /<br/>EXPIRED / INVALID<br/>+ loan guide"]
  end
  Q --> V
  F --> V
```

```mermaid
sequenceDiagram
  autonumber
  actor Rider
  participant RA as Saakshi (Rider role)
  participant LA as Saakshi (Lender role)
  actor Lender
  Rider->>RA: Work shifts, confirm each payout
  Rider->>RA: Generate Income Passport (7, 30 or 90 days, exact or range)
  RA->>RA: Integrity gate, score 13 weeks, sign with Keystore key
  RA-->>Rider: QR + .saakshi file + JSON export
  Rider->>LA: Share the .saakshi file once
  LA->>LA: Check signature and key attestation, remember the key
  LA-->>Lender: VALID (green)
  Rider->>LA: Show the QR next time
  LA->>LA: Check signature against the remembered key, check expiry
  LA-->>Lender: VALID, or KEY NOT VERIFIED (yellow) if the file was never seen
  Lender->>LA: Pick tenure and rate
  LA-->>Lender: Loan guide, PDF, Recent checks
```

1. **Witness the work.** A foreground service reads batched motion sensors and duty-cycled GPS. The classifier labels each window VEHICLE, WALKING or STATIONARY, and the segmenter turns that into riding, drop-off and waiting.
2. **Capture the money.** Payout notifications from apps the rider picks go through a regex parser, then the on-device LLM if regex misses. The LLM only fills a fixed schema. The rider confirms each entry; the text is thrown away.
3. **Score it the same way every time.** Plain Kotlin computes weekly income, hours, days worked and a stability band ([docs/scoring.md](docs/scoring.md)). Money is in paise, time in minutes: no floats in signed data. Each number keeps the IDs of the events behind it.
4. **Sign it.** The passport is canonical JSON signed by a key in the phone's Keystore, with a key attestation chain in the full file ([docs/passport.md](docs/passport.md)). If the integrity monitor saw a mock location recently, signing is refused.
5. **Check it.** The verifier is in the same app, in the Lender role. It trusts only keys attested as made by this app's package and signing certificate. A QR alone proves the data was not changed; the full file proves which app made the key.

## Proof

Every number below is copied from [docs/prd.md §4](docs/prd.md#4-success-metrics-measured-and-reported-in-readme-and-deck), and [ml/REPORT.md](ml/REPORT.md) (emulator and host table, synthetic-data F1). The Moto g32 figures come from prd.md §4, [docs/ml.md §6](docs/ml.md) and the Moto g32 tables in ml/REPORT.md. Each row says where it was measured.

**On a phone: Moto g32 (Snapdragon 680), 18–19 Dec**

| What | Result |
|---|---|
| Activity classifier latency per window (int8, 40 KB, trained on synthetic data, so only speed means anything) | CPU < 1 ms; GPU median 8 ms, p95 12 ms (67 windows) |
| Passport generation / verification | 156 ms / 25–54 ms |
| Spoof test, in-app Fake location with phone location on | 1 of 1 run blocked (`MOCK_LOCATION_RECENT`) |
| Battery, Saakshi only | ≈ 55 mAh/h ≈ 1.4 %/h of 3901 mAh, GPS 93 % of it. An Android batterystats estimate over 20 min, screen excluded, indoors with no GPS fix. Not a measured drain |
| Battery temperature / thermal status during tests | 31 °C, status 0 |
| On-phone test suite (`rider/src/androidTest`), 20 Dec, Android 13 | 13/13 passed: Keystore sign then verify VALID (hardware-attested), changed amount or swapped key INVALID, QR and `.saakshi` round trips, `shared/test-vectors` same verdicts as on the JVM, fake GPS fix refused (`MOCK_LOCATION_RECENT`), SQLCipher store encrypted at rest ([docs/phone-tests.md](docs/phone-tests.md)) |

**Moto g32 (Snapdragon 680, Android 13) benchmarks, 20 Dec, debug build of v0.3.1 (main at 8d074a1) with a timing hook; v0.4.0 adds only a nesting-depth check to the verifier and the anomaly and bank checks next to the passport. Details: [ml/REPORT.md](ml/REPORT.md)**

| What | Result |
|---|---|
| Activity classifier per window, heuristic (what the APK ships) | median 14 µs, p95 133 µs (289 windows, replay at 20×) |
| Activity classifier per window, int8 CNN, CPU / GPU | CPU median 0.44 ms, p95 0.74 ms; GPU median 2.6 ms, p95 12.7 ms (289 windows; synthetic-trained model, speed only; no NPU, so CPU wins) |
| Passport generation (TEE-signed) / verification of a full `.saakshi` | median 286 ms of 5 (283–345 ms) / 52 ms (1 run), VALID + DEMO DATA |
| Speech-to-text, Whisper tiny int8 (en) | about 2.0 s for 6.6 s of audio (0.30× real time) after a 2.7 s first load; transcript exact in 4 of 4 runs; audio fed to the app's `Stt` class, not the live mic |
| LLM payout parse on the phone | **Not measured.** Qwen2.5-1.5B (1.6 GB): low-memory kill while loading. Qwen3-0.6B: loaded, but no reply in 11 min. Gemma 4 E2B: on the GPU every call failed with an OpenCL work-group error (now falls back to CPU); the CPU file crashed LiteRT while loading. Gemma 3 1B int4: Hugging Face access not yet granted. Regex alone stays at 29/30 |
| Battery / temperature / thermal status during the run | 13 → 12 % on a 500 mA charger, 30.0 → 33.0 °C, thermal status 0 |

**On an emulator (x86_64, android-36), 20 Dec. Not a phone.**

| What | Result |
|---|---|
| Activity classifier latency per window (same synthetic int8 model, replay at 20×) | CPU < 1 ms (35 windows). GPU not available: LiteRT's OpenGL delegate fails under SwiftShader |
| Passport generation | Median 12 ms of 5 (10–16 ms). Software Keystore, not a phone's TEE |
| Payout parsing, 30 samples (`samples/notifications.json`) | Regex 29/30 (handles 80 %); LLM path 17/30; regex + LLM 29/30 with the merge rule, recomputed from the recorded run (26/30 before it). On the Moto g32 (21 Dec, Qwen3-0.6B): LLM 19/30, regex + LLM 30/30, 43 s per notification |
| LLM time per notification (Qwen2.5-1.5B-Instruct q8, a stand-in for the planned Gemma; CPU) | Median 11.7 s |

**On the build host (Linux x86_64, Intel Core Ultra 9 185H), 20 Dec. Not a phone.**

| What | Result |
|---|---|
| Activity classifier macro-F1, held-out person, **SYNTHETIC data** | GBT 1.000; float CNN 1.000; int8 LiteRT 1.000 (run `57879a27bfb2`). This proves the pipeline runs. It says nothing about real rides |
| LLM speed, same Qwen model, LiteRT-LM 0.20.1 benchmark, CPU 4 threads | Decode 23.7 tokens/s; prefill 207 tokens/s |
| JVM tests (`:shared:test` + `:rider:testDevDebugUnitTest`) | 352 tests, 0 failures |
| Property and fuzz tests | 10,000 seeded random histories through `ScoringEngine`, each week recomputed from the raw events (totals, source event IDs, minutes, distance, DEMO and restored marks; a shuffled copy gives the same score); 5,000 random JSON trees round-trip through canonical JSON; 3,000 single-field changes to signed passports all INVALID; 14,000 damaged QR and `.saakshi` texts never crash; parser and segmenter fuzzed with 20,000 inputs each. Found and fixed a crash on deeply nested `.saakshi` files |
| Payout parser baseline ([docs/baseline.md](docs/baseline.md)) | Regex alone: 29/30 (97 %) on the 30 texts it was tuned on, but 33/45 (73 %) on 45 held-out texts nobody tuned on (precision 82 %, recall 77 %, amount right in 23/23 detected). Regex + LLM: 29/30 on the tuned set with the emulator replies, 30/30 with the Moto g32 replies (Qwen3-0.6B); not measured on the held-out set |
| Activity: heuristic vs a plain speed threshold, **SYNTHETIC data**, 9 sessions | With GPS: macro F1 1.000 vs 0.997 (a tie). With no GPS: heuristic 1.000, speed-only 0.13. Says nothing about real rides |

**Not measured yet**
- Activity classifier macro-F1 on real riding data (no real sessions logged yet).
- Any number on the iQOO phone.
- LLM and speech-to-text latency on a phone (those models are not on a test phone yet).
- Regex + LLM on the held-out parser set.
- Battery drain measured over at least 1 hour.
- Verification time on the emulator; battery cost of the shift-start suggestion.

## What's real

| | Status | Detail |
|---|---|---|
| Passport signing and verifier | **Built, unit-tested, phone-tested** | `shared` JVM tests cover canonical JSON, scoring, the verifier and every test vector, plus property tests over 10,000 random histories. 13/13 on-phone tests pass on a Moto g32: sign, verify, tamper → INVALID |
| Key attestation (green VALID) | **Built, needs a phone** | Needs a phone's hardware attestation. On an emulator the full file reads INVALID, as designed |
| Fake-location refusal | **Phone-tested** | 1 of 1 manual run and an on-phone test on a Moto g32, both refused. With phone location off no GPS reaches the app, so the Shift tab warns that checks cannot run |
| Anomaly flags (BACKDATED, PAYOUT_WITHOUT_SHIFT, INCOME_JUMP) | **Built, unit-tested** | Fixed rules with boundary tests in `shared/integrity`. Shown on the Passport tab and in the explanation; never refuse a passport and are not signed. Not yet checked on a phone |
| Bank credit SMS cross-check | **Built, unit-tested** | Share or paste, no `READ_SMS`. Tested only on fictional samples (`samples/bank_sms.json`), not real bank messages, and not yet on a phone. Cleared by Delete my data; not in `.saakshibak` backups, so re-share after a restore |
| Six kinds of gig work (MOTION, VISITS, PAYOUT_ONLY) | **Built, unit-tested** | Delivery, rides, logistics, home services, care and domestic, online freelance. Only delivery (MOTION) has been tried on a phone. Online freelance turns GPS off, so mock-location checks do not run there |
| Website, browser demo and verifier | **Deployed** | [https://saakshi-passport.vercel.app](https://saakshi-passport.vercel.app). Signs and checks a DEMO passport with WebCrypto; checks `.saakshi` files and QR text. No attestation chain check, so its best result is yellow |
| Parser and classifier baselines | **Host-measured** | Held-out parser set and heuristic vs speed threshold, in [docs/baseline.md](docs/baseline.md) |
| Activity classifier | **Heuristic in the APK** | The LiteRT pipeline is built, but the only trained model uses synthetic data, so no model is committed. `ml/export.py --install` refuses synthetic-trained models |
| LLM payout parser | **Emulator-verified** | Optional model file. Tested with a Qwen2.5 stand-in; the planned Gemma 3 1B needs a licence click-through. Regex alone handles the sample set at 29/30 |
| Voice (en, ta, hi) | **Built, needs model files** | Offline sherpa-onnx speech-to-text, rule-based intents, Android text-to-speech. English Whisper tiny on a Moto g32: about 2.0 s for a 6.6 s clip fed to the recogniser (not the live mic); Tamil and Hindi not measured |
| Passport v2: expiry, income range, fuel and net income, restored-weeks note | **Emulator-verified** | Unit-tested; v1 passports still verify |
| Loan guide, coach, Recent checks, PDF, JSON export | **Emulator-verified** | Coach and loan guide are fixed rules with unit tests. No LLM involved |
| Quick Settings tile, shift-start suggestion, encrypted backup | **Emulator-verified** | Suggestion not yet tested on a phone; its battery cost is not measured |
| Tamil and Hindi text | **Built** | Reviewed by a non-native speaker. A native-speaker check is still to do |
| Play Integrity | **Not built** | Needs a Play Console project and a server |
| Account Aggregator / DigiLocker | **Not built** | Needs regulatory onboarding and the internet, so never in `demo` or `prod` |

Hard rules the code keeps: the LLM never decides or computes money; no floats in signed data; anything from Replay, sample history or Payout Sim is marked DEMO on the passport and in the verifier.

## Why lenders care

- About 1.2 crore people did gig and platform work in FY25 ([Economic Survey 2025-26, via PIB](https://www.pib.gov.in/PressReleasePage.aspx?PRID=2219940&reg=3&lang=1)). Most have no payslip.
- In IDinsight's survey of 2,547 delivery drivers, over 70 % had never had a formal or digital loan, and 47 % of those hit by a money shock borrowed from moneylenders ([IDinsight, 2024–25](https://www.idinsight.org/wp-content/uploads/2025/02/DERII-India_-Descriptive-Study-Report.pdf)).
- NITI Aayog recommends cash-flow-based loans for platform workers ([NITI Aayog, 2022](https://www.niti.gov.in/sites/default/files/2023-06/Policy_Brief_India's_Booming_Gig_and_Platform_Economy_27062022.pdf)).
- KarmaLife reports about 90 % of loans to gig workers repaid on time, but only through a partnership with each platform ([CGAP](https://www.cgap.org/sites/default/files/publications/Putting%20Gig%20Data%20To%20Work.pdf)). Saakshi belongs to the worker and does not need the platform.

The model: free for riders. Lenders and insurers pay per verified check. Our target of ₹25–50 a check is an assumption to test in pilot talks, set against the cost of a field verification visit. Distribution through rider groups and one NBFC or microfinance pilot. More in [docs/prd.md §6](docs/prd.md#6-business-model); every figure's source is in [docs/sources.md](docs/sources.md).

## Run from source

Needs JDK 17 and the Android SDK with platform 37.2 and build-tools 37.0.0 (compileSdk 37.2, minSdk 29). These are the CI commands:

```bash
git clone https://github.com/Dijo-404/saakshi.git && cd saakshi
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

./gradlew --console=plain ktlintCheck test \
  :rider:assembleDevDebug :rider:assembleDemoDebug \
  :rider:processProdDebugManifest :rider:lintDemoDebug
scripts/manifest.sh          # fails if demo or prod asks for INTERNET
uvx ruff@0.17.8 check ml && python -m pytest ml/tests -q -m "not slow"   # ml job, needs ml/requirements.txt

adb install rider/build/outputs/apk/demo/debug/rider-demo-debug.apk
```

Flavours: `dev` (has INTERNET, for development), `demo` (the release APK, Payout Sim bundled) and `prod`. Test sensors, Keystore and notifications on a real phone, not only an emulator.

<details>
<summary>Signed release APK</summary>

```bash
scripts/keystore.sh          # once: makes the release keystore (kept out of git)
scripts/release.sh           # builds, checks the signature, writes dist/saakshi-round2.apk
```

Details: [docs/setup.md](docs/setup.md).
</details>

<details>
<summary>ML pipeline (activity model)</summary>

From `ml/`, with Python 3.12 and uv. Specs in [docs/ml.md](docs/ml.md), commands in [ml/README.md](ml/README.md).

```bash
cd ml
uv venv --python 3.12 .venv && source .venv/bin/activate
uv pip install --torch-backend cpu -r requirements.txt
python -m pytest tests -q

python pipeline.py --synthetic   # SYNTHETIC smoke test: prepare, baseline, train, export, evaluate
python pipeline.py               # real logged data
python export.py --install       # copy the model into the app (refuses synthetic-trained models)
```

Results go to [ml/REPORT.md](ml/REPORT.md).
</details>

<details>
<summary>Test vectors</summary>

[`shared/test-vectors/`](shared/test-vectors) holds passports signed with a test key, made by `Vectors.kt` and checked by `VerifierTest.kt`. Paste one into Check → Paste in the app:

| File | Expect in the app |
|---|---|
| `tampered-amount.qr.txt`, `tampered-v2.qr.txt`, `wrong-key.qr.txt` | INVALID |
| `valid.qr.txt`, `valid-v2.qr.txt`, `demo.qr.txt` | Yellow KEY NOT VERIFIED (the test key is not this app's key) |
| `expired-v2.qr.txt` | EXPIRED |
| `band-v2.qr.txt` | Income shown as a range |
| `restored-v2.qr.txt` | Notes weeks restored from a backup |
| `unknown-field-v2.qr.txt` | Rejected as unsupported |
</details>

## Repo map

| Part | Where |
|---|---|
| The app: Worker, Lender and Tester roles, Compose UI, shift service, payout listener, Keystore signer, verifier, Payout Sim | [`rider/`](rider) |
| Pure Kotlin, no Android: canonical JSON, passport model, verifier, scoring, segmenter, regex parser, voice intents | [`shared/`](shared) |
| Activity model: prepare, baseline, train, export, evaluate | [`ml/`](ml) |
| Sample payout notifications, the held-out parser set, sample bank SMS and the parser contract | [`samples/`](samples) |
| Landing site, browser demo and browser verifier (Vercel) | [`web/`](web) |
| Manifest check, keystore, release | [`scripts/`](scripts) |
| Design docs: PRD, architecture decisions, passport format, scoring, Android notes, baselines ([baseline.md](docs/baseline.md)), anomaly flags ([anomaly.md](docs/anomaly.md)), kinds of gig work ([gig-types.md](docs/gig-types.md)), on-phone tests ([phone-tests.md](docs/phone-tests.md)), website ([site.md](docs/site.md)) | [`docs/`](docs) (index: [docs/README.md](docs/README.md)) |
| Project rules and the demo acceptance test | [`CLAUDE.md`](CLAUDE.md) |
| Libraries and models we use | [`ATTRIBUTION.md`](ATTRIBUTION.md) |

## Team

**Team Horizon**, iQOO Builders Cup 2026, FinTech and Commerce.

| Who | Role |
|---|---|
| Dijo S Benelen ([@Dijo-404](https://github.com/Dijo-404)) | Lead, ML: logger, dataset, activity model, shift service, integrity checks, HUD |
| Divesh Kumar S | Core: project setup, event store, scoring, Keystore signing, passport and QR, verifier, Payout Sim, parser, releases |
| Hemhalatha V R | Voice, UX and story: Compose UI, voice assistant, Tamil and Hindi strings, videos, pitch deck |

All code was written during the Cup, from 16 Dec 2026. Public libraries only, credited in [ATTRIBUTION.md](ATTRIBUTION.md).

## License

[MIT](LICENSE). Third-party libraries and models keep their own licences: see [ATTRIBUTION.md](ATTRIBUTION.md).
