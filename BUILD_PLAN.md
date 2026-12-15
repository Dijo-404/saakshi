# Saakshi: build plan

Team Horizon. Roles:
- **Dijo**: ML (activity classifier, data pipeline, integrity checks, on-device inference/NPU)
- **Divesh**: core app (scoring engine, ledger, Keystore signing, passport, verifier app)
- **Hemhalatha**: voice (IndicConformer STT + TTS), UI/UX, demo video, pitch deck

## Key dates (IST)

| Date | Milestone |
|---|---|
| Tue 15 Dec, 23:59 | Round 1 idea submitted |
| Wed 16 Dec | Shortlist (~100 teams) |
| 16–20 Dec | **Round 2 build**: prototype + repo + team video (confirm the exact submission time in the portal) |
| Tue 22 Dec | Top 15 announced → RSVP 22–23 Dec |
| Sat 26 – Sun 27 Dec | 30-hour Final in Bengaluru on the iQOO 16 |

## Before the shortlist (now → 16 Dec)

- [ ] **Start logging data today**: a simple sensor-logger app (or an existing logger app for the first days) on every teammate's phone; label rides, walks, waiting, still. Target 5+ days.
- [ ] **Spike**: one on-device LLM (Genie Llama 3.2 1B vs LiteRT-LM Gemma 3n) on our best Android phone; record tokens/s, latency and temperature.
- [ ] **Spike**: sherpa-onnx IndicConformer Tamil + Hindi on the phone.
- [ ] Collect 30 sample payout notification texts (written by us; no real personal data).

## Round 2 (16–20 Dec)

| Day | Dijo (ML) | Divesh (core) | Hemhalatha (voice/UI) |
|---|---|---|---|
| **16 Wed** | Logger app → labelled CSVs; feature baseline (GBT) | Android project skeleton (rider + verifier), Room DB schema, event model | Compose UI shell: timeline, ledger, passport screens |
| **17 Thu** | 1D-CNN → TFLite int8; on-device inference + smoothing; live timeline | Scoring engine + unit tests; Keystore key + signing | STT spike → integrated voice query (English + Tamil) |
| **18 Fri** | Integrity layer (mock location, GNSS-vs-IMU, Play Integrity) | Passport JSON + QR; verifier app scan + verify | Notification parser UI + confirm flow; Hindi voice |
| **19 Sat** | Notification → LLM JSON parser on-device; NPU vs CPU toggle; telemetry HUD | End-to-end integration; tamper tests | Polish UI, Tamil/Hindi strings, record demo footage |
| **20 Sun** | Accuracy report, battery/thermal measurements | Bug bash, APK builds, README update | **90 s team video**, submit |

**Round 2 rubric**: technical merit 35 · innovation 20 · business viability 20 · phone readiness 15 · video 10.

### Round 2 definition of done
- Rider APK + verifier APK install and run on any Android phone.
- Live activity classification on a real walk.
- Payout notification parsed offline.
- Signed passport → verified on the second phone; tampered → INVALID.
- Fake GPS → refuses to sign.
- Voice query in Tamil or Hindi works offline.
- Measured numbers in the README: classifier F1, LLM tokens/s, latency, battery %/hour, temperature.

## Team video (90 s)
1. 0–15 s: Rider story: 10 hours a day, the ₹61,456 shock, the moneylender.
2. 15–60 s: Live demo in airplane mode: walk → timeline → notification → passport → lender scan → fake GPS blocked.
3. 60–75 s: Numbers: on-device latency, tokens/s, battery.
4. 75–90 s: Who pays: lenders per verified pull; free for riders.

## Final (26–27 Dec, iQOO 16, 30 hours)
- Hour 0–3: port to the iQOO 16; benchmark NPU vs CPU; fix delegates.
- Hour 3–15: stretch features: LLM explanation in Tamil/Hindi, key attestation in the verifier, consent log.
- Hour 15–24: HackTracker hygiene (batching, idle LLM, no thermal spikes); stability.
- Hour 24–30: rehearse the pitch **on the phone**; a recorded fallback video; freeze.

**Final rubric**: working on the iQOO 16 30 · AI + phone 20 · innovation/track fit 15 · business 15 · HackTracker 10 · pitch 10.

## Rules to respect
- All code written during the Cup window; reuse only public libraries (with attribution) and our skills, **not old repos** (no Paisa Pandi/BotFolio code paste).
- Don't sign into personal accounts on the loaner iQOO 16; don't post about the pre-launch device (NDA).
- Don't tamper with HackTracker.
