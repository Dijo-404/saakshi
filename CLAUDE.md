# CLAUDE.md: guidance for Claude Code in this repo

## What we're building
**Saakshi**: an Android app that turns a gig rider's phone sensors and payout notifications into a signed, worker-owned **Income Passport** that lenders verify by QR. iQOO Builders Cup 2026, FinTech and Commerce, Team Horizon. **Round 2 deadline: Sun 20 Dec 2026, 23:59 IST.**

## Read before coding
1. `docs/prd.md`: features and priorities (P0/P1/P2)
2. `docs/architecture.md`: components and **decisions D1–D17** (follow them; record any change there)
3. `docs/android.md`: permissions, services, Keystore, flavours
4. `docs/scoring.md`: exact formulas and required unit tests
5. `docs/passport.md`: payload, canonical JSON, signing, QR, verification
6. `docs/ml.md`: logger format, training, export
7. `samples/README.md`: parser contract and prompt
8. `docs/plan.md` and `docs/round2.md`: who does what, by when

## Hard rules
1. **Offline first.** The core loop works in airplane mode. The rider app's `demo` and `prod` flavours have **no INTERNET permission**.
2. **The LLM never decides or computes money.** It only (a) parses notification text into the schema in `samples/README.md` and (b) explains numbers it is given. Scoring is deterministic Kotlin.
3. **No floats in signed data.** Paise, minutes, epoch ms, per-mille.
4. **Raw data stays on the phone.** Don't store raw coordinates, notification text or audio. The logger CSV has no lat/lon.
5. **Demo data is always labelled.** Anything from Replay mode or sample history, and any payout from `in.saakshi.payoutsim`, has `demo = true`, and the passport and verifier must show it.
6. **All code is written now** (from 16 Dec 2026). No copying from the team's older projects. Public libraries only; add each one to `ATTRIBUTION.md` in the same commit.
7. **Battery and thermals matter.** Batched sensors, duty-cycled GPS, the LLM loaded only when needed, an accelerator with CPU fallback.
8. **No secrets in git.** The keystore, passwords and the LLM and STT model files are kept out by `.gitignore`. The small activity model is committed.
9. **Real devices.** Sensor, Keystore and notification code must be tested on a phone, not only an emulator.

## Module map
| Module | Package (applicationId) | Contains |
|---|---|---|
| `shared` | `saakshi.shared` | Pure Kotlin/JVM: canonical JSON, passport model, `Verifier`, `ScoringEngine`, `ShiftSegmenter`, `RegexParser`, voice intents. **No Android imports**, so it's unit-testable on the JVM |
| `rider` | `saakshi.rider` (`in.saakshi.rider`) | Compose UI, ShiftService, PayoutListener, ActivityClassifier (LiteRT), LLM parser (LiteRT-LM), VoiceAssistant (sherpa-onnx + TTS), KeystoreSigner, EventStore (Room + SQLCipher), ReplayEngine, TelemetryHUD |
| `check` | `saakshi.check` (`in.saakshi.check`) | CameraX + ML Kit scan, file open, attestation check, result screen |
| `sim` | `saakshi.sim` (`in.saakshi.payoutsim`) | Posts notifications from `samples/notifications.json` (bundled as an asset) under fictional channel names |
| `ml/` | Python | prepare, baseline, train_cnn, export, evaluate, synth |

Packages drop `in` because it is a Kotlin keyword (D17). Paths: `shared/<pkg>/X.kt` means `shared/src/main/kotlin/saakshi/shared/<pkg>/X.kt`; tests in `shared/src/test/kotlin/...`; JSON and certs in `shared/src/main/resources/<pkg>/`. Source file names are 1–2 words (`Scoring.kt`, `RegexParser.kt`); comments minimal.

## Build order (do in this order; each step ends with tests passing)
1. Gradle skeleton: four modules, `dev`/`demo` flavours for the rider, a version catalogue, CI (`.github/workflows/ci.yml`: tests, builds, lint, `scripts/manifest.sh`; ML tests)
2. Logger debug screen + foreground service + CSV export (`docs/ml.md` §1). **Needed on day 1.**
3. `shared`: canonical JSON → passport model → scoring → segmenter → regex parser, all with unit tests
4. Keystore signer + QR generation + `.saakshi` export; `shared` Verifier + test vectors; Saakshi Check app
5. ShiftService with the activity classifier (load the `.tflite` from assets; a heuristic classifier until Dijo's model lands) + live timeline
6. IntegrityMonitor + signing gate
7. Payout Sim + PayoutListener + confirm flow
8. ReplayEngine + demo tagging
9. LLM parser (LiteRT-LM) for regex misses
10. Voice: sherpa-onnx STT → intents → TTS
11. Telemetry HUD + accelerator toggle
12. P1/P2 items in `docs/prd.md` order, if time allows

## Conventions
- Kotlin, coroutines + Flow, Hilt or manual DI (keep it simple), Compose Material 3.
- One feature per package: `shift/`, `earnings/`, `passport/`, `voice/`, `integrity/`, `replay/`, `telemetry/`, `settings/`.
- All user-visible text in `strings.xml` with `values-ta` and `values-hi`.
- Each scoring output keeps the IDs of the events it came from (for the "why" screen).
- Log performance numbers to the HUD and to a CSV under the app files directory for `ml/REPORT.md`.
- Small commits with clear messages; one feature per PR or branch when two people touch the same module.

## Demo acceptance test (must pass before release)
1. Airplane mode on.
2. Replay `demo-ride.csv` at 20×: the timeline shows RIDING, DROP_OFF and WAITING segments.
3. Payout Sim sends n01: a pending ₹1,240.50 PAYOUT appears; confirm it.
4. Generate the passport: a QR with the DEMO label.
5. Saakshi Check opens the `.saakshi` file first: VALID (green) with the DEMO DATA watermark. Then it scans the QR: green too. In release builds (with the pin), the verifier turns green only after it has checked the full `.saakshi` file once; a first QR-only scan shows yellow "SIGNATURE OK · KEY NOT VERIFIED" with the DEMO DATA watermark.
6. `shared/test-vectors/tampered-amount.qr.txt` → INVALID.
7. Voice (en): "How much did I earn this week?" → spoken answer matching the ledger.
8. With a mock-location app active, start a shift and wait 1 min → the passport refuses, with reason `MOCK_LOCATION_RECENT`. Run this step last; reset afterwards with Settings → Delete my data.
