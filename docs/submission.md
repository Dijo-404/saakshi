# Submission checklist: Round 2 and the Finale

Status on 20 Dec 2026, build v0.4.0 (first submitted as v0.3.1 earlier the same day). Each row says what in Saakshi answers a judging criterion, where the evidence is, and what is still missing. "Emulator" and "host" numbers are not phone numbers. "Synthetic" means generated data, not real rides.

The Round 2 criteria come from the Cup site. The submission form needs a login, so its fields are not known here. We plan for the usual: repo link, APK, demo video, deck, README. `docs/round2.md` has the five links and the daily checklist.

## Round 2 (prototype, 16 to 20 Dec)

| Criterion | Points | What answers it | Evidence | Still missing |
|---|---:|---|---|---|
| Technical merit and feasibility | 35 | Offline core loop: shift witness, payout parsing, deterministic scoring, a Keystore-signed passport, a verifier with key attestation. Tampering, expiry and fake GPS are caught. | `shared/` unit tests (`./gradlew test`); test vectors in `shared/test-vectors/` (`tampered-amount.qr.txt`, `tampered-v2.qr.txt`, `expired-v2.qr.txt`, `unknown-field-v2.qr.txt`, `wrong-key.qr.txt`); `docs/scoring.md`, `docs/passport.md`; decisions D1 to D55 in `docs/architecture.md`; README "Proof": passport 156 ms and verification 25 to 54 ms on a Moto g32; regex parser 29/30 | Real-data activity model F1 (only a synthetic model exists, and it is not committed; the app uses its heuristic classifier). LLM parser on a phone (17/30 on an emulator with a stand-in model). Any iQOO number |
| Innovation | 20 | Worker-owned income proof from the phone's own sensors and payout alerts. No platform cooperation. Income range disclosure, expiry, fuel and net income, a loan guide for lenders | README "How it works"; `docs/prd.md` F21 to F29; `docs/passport.md` (v2 payload, BAND) | Nothing to build. The deck must say it clearly |
| Business viability | 20 | Free for riders. Lenders pay ₹25 to 50 per verified check (our assumption, to test). Offline JSON export for lender systems. Loan affordability guide on the lender screen | README "Why lenders care"; `docs/pitch.md` slide 8 and Judge Q&A; `docs/prd.md` F24 and F29 | No lender conversation yet. The price is untested |
| Phone readiness | 15 | Android 10+ (minSdk 29), arm64-v8a. Works in airplane mode: `demo` and `prod` have no INTERNET permission. Foreground service, batched sensors, duty-cycled GPS, force-CPU toggle, OEM background guidance | `scripts/manifest.sh`; `docs/android.md`; README "Proof": Moto g32 ≈ 1.4 %/h Saakshi only (a batterystats estimate over 20 min, not a measured drain), 31 °C, thermal status 0 | Measured battery drain over at least 1 h. iQOO numbers. Native-speaker review of the Tamil and Hindi text (a non-native review made 116 fixes) |
| Presentation (team video) | 10 | Script in `docs/video.md`. The older 60 to 120 s cut is in `docs/pitch.md` | `docs/video.md` | Filming and editing. The portal's real time limit |

## Finale (26 to 27 Dec, Bengaluru, 30 hours on the iQOO 16)

HackTracker records battery, heat, memory, CPU and GPU load, frame rate, phone features used and AI agent behaviour.

| Criterion | Points | What answers it | Evidence | Still missing |
|---|---:|---|---|---|
| Working solution on the iQOO 16 | 30 | The demo acceptance test in `CLAUDE.md` (9 steps), run on the iQOO 16 in airplane mode | `docs/setup.md` §7 (judge quick test); `CLAUDE.md` "Demo acceptance test" | Never run on an iQOO 16. The green VALID needs a phone with hardware key attestation; on an emulator the QR shows yellow KEY NOT VERIFIED and the full `.saakshi` file reads INVALID (the attestation chain does not reach a Google root) |
| Use of AI and the phone | 20 | On-device activity classifier (LiteRT, CPU or GPU). LLM payout parser (LiteRT-LM) with the regex parser as fallback. Voice questions with sherpa-onnx speech-to-text and Android TTS in Tamil, Hindi and English. Sensors, GPS, notification listener, hardware Keystore, key attestation, camera QR scan, Quick Settings tile | `docs/ml.md`; `ml/REPORT.md`; `docs/models.txt`; HUD (`rider/.../telemetry/`) | Real-data model. LLM and speech-to-text numbers on a phone. NPU path not measured. The planned Gemma model not yet run anywhere (Qwen2.5-1.5B stood in on the emulator) |
| HackTracker performance and integrity | 10 | Batched sensors, duty-cycled GPS, LLM loaded only when needed, accelerator toggle with CPU fallback, HUD and a telemetry CSV under the app files directory. Rule 2: the LLM never computes money | `docs/android.md`; `CLAUDE.md` hard rules 2 and 7; telemetry CSV header `time,source,latency_ms,accelerator,tokens_per_s,cpu_pct,battery_c,thermal_status` | All iQOO measurements. Frame rate and memory not logged by the HUD |
| Innovation and track fit | 15 | FinTech and Commerce: income proof for thin-file gig riders, verified by a lender offline | README; `docs/pitch.md` | Nothing to build |
| Business viability | 15 | As Round 2, plus the lender JSON export and loan guide | README "Why lenders care"; `docs/prd.md` F24, F29 | A lender pilot or letter of interest |
| Pitch | 10 | 3-minute pitch outline and judge Q&A | `docs/pitch.md` "Final pitch" and "Judge Q&A" | Rehearsal with the live iQOO demo |

## Open items (in priority order)

1. iQOO 16 numbers: classifier latency on CPU and GPU or NPU, LLM tokens/s, speech-to-text latency, passport time.
2. Real-data activity model and its F1 on held-out riders. Today: synthetic F1 1.000, which says nothing about real rides.
3. LLM parser on a phone, with the planned Gemma 3 1B int4 model.
4. Measured battery drain over at least 1 h of shift.
5. Native-speaker review of the Tamil and Hindi strings.
6. Shift start suggestion (F28) tested on a phone; its battery cost.
7. Play Integrity (F15): not built. Needs a Play Console project and a server.

## Before the finale on the iQOO 16

Measure with HackTracker in mind. Log every number to the HUD CSV and copy it into README "Proof" and `ml/REPORT.md`, with the phone named.

- [ ] Install the release build signed with the team key (`scripts/release.sh`). Riders and lenders must run the same signed APK, or the verifier cannot pin the key (D41).
- [ ] If a real-data activity model exists, copy it into the APK before the release build (`ml/pipeline.py --install`). Without it the app uses the heuristic classifier.
- [ ] Load the LLM and the three speech packs on the phone (`docs/models.txt`, Settings → Models).
- [ ] Battery: a full 1 h shift, screen off, phone location on, outdoors. Record start and end percent and mAh. Target ≤ 3 %/h.
- [ ] Thermals: battery temperature and thermal status every 10 min during that hour, and during 10 LLM parses in a row.
- [ ] Accelerator: run the classifier and the LLM parser eval twice, once on the accelerator and once with the HUD's Force CPU switch on. Record latency, tokens/s and CPU % for each. Note which backend LiteRT actually picked (NPU, GPU or CPU fallback).
- [ ] Memory and CPU load during a shift and during an LLM parse (Android Studio profiler or `dumpsys meminfo`). The HUD does not log memory.
- [ ] Frame rate: scroll the timeline and the earnings chart with the HUD on, and check for dropped frames (`dumpsys gfxinfo in.saakshi.rider`).
- [ ] Speech-to-text latency for a 5 s question in each of English, Tamil and Hindi. English done on the Moto g32 (about 2.0 s for a 6.6 s clip, fed to the recogniser); Tamil and Hindi open.
- [ ] Run the demo acceptance test (`CLAUDE.md`, all 9 steps) in airplane mode, with a second phone in the Lender role. Run step 8 (fake location) last.
- [ ] Check the green VALID on the second phone after it has opened the `.saakshi` file once.
- [ ] Charge both phones, turn off auto-updates and notifications from other apps.

## Submission assets

| Asset | Where |
|---|---|
| Code repository | https://github.com/Dijo-404/saakshi |
| Release (APK, `demo-ride.csv`, `models-README.txt`) | https://github.com/Dijo-404/saakshi/releases/tag/v0.4.0 (v0.3.1 stays up: https://github.com/Dijo-404/saakshi/releases/tag/v0.3.1) |
| Website, browser demo and browser verifier | https://saakshi-passport.vercel.app |
| Demo video | TODO: link (unlisted, "Anyone with the link") |
| Team video | TODO: link. Script: `docs/video.md` |
| Pitch deck | Outline in `docs/pitch.md`. TODO: Slides or PDF link |
| README | https://github.com/Dijo-404/saakshi#readme |
| Changelog | `CHANGELOG.md` |

`scripts/release.sh` writes `dist/saakshi-round2.apk`. The release tag is `v0.4.0` everywhere (`docs/setup.md` §6, `docs/round2.md`, README, this file).

## Portal notes (v2)

For the portal's notes field, under 900 characters (`wc -m`: 875). Paste as is.

```
Updated after our first submission today. New in v0.4.0:
- Not only delivery: six kinds of gig work (delivery, rides, logistics, home services, care and domestic, online freelance).
- Try it in a browser, no install: https://saakshi-passport.vercel.app. It signs a DEMO passport and checks a QR or .saakshi file (yellow at best: the key chain is checked only in the app).
- Bank match: the worker shares a bank credit SMS and Saakshi links it to a payout by exact amount. No SMS permission.
- Soft anomaly flags (backdated entry, payout with no shift, income jump). They never block a passport.
- Tests: 10,000 random histories through scoring, 352 JVM tests, 13/13 on-phone tests on a Moto g32, held-out parser baseline (33/45).
Limits: the activity model is trained only on synthetic data, so the APK uses a heuristic. No iQOO numbers yet. Demo data is always marked DEMO.
```
