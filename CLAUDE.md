# CLAUDE.md: guidance for Claude Code in this repo

## Project
**Saakshi**: an Android app that turns a gig rider's phone sensors and payout notifications into a signed, worker-owned **Income Passport** that lenders verify by QR. Built for the iQOO Builders Cup 2026 (FinTech and Commerce). Read `README.md`, `PRD.md`, `ARCHITECTURE.md`, `BUILD_PLAN.md` first.

## Hard rules
1. **On-device first.** The core loop (classification, parsing, scoring, signing, voice) must work in **airplane mode**. Cloud may only be an optional fallback, never required.
2. **The LLM never decides money.** Scoring is deterministic Kotlin with unit tests. The LLM only (a) parses notification text into a strict JSON schema and (b) explains numbers it is given.
3. **Raw data stays on the phone.** Only the signed passport summary is shared, and only via an explicit user action.
4. **All code is written during the Cup window** (from 15 Dec 2026). Don't copy code from the team's older projects. Public libraries are fine, with attribution in `ATTRIBUTION.md`.
5. **Battery and thermals matter** (HackTracker scores them): batch sensors (`maxReportLatencyUs`), duty-cycle GNSS, keep the LLM idle unless a notification arrives, prefer NPU/NNAPI delegates with a CPU fallback.
6. No real personal data in the repo. Sample notifications and sensor logs must be ours and anonymised. Raw logs are gitignored.

## Stack
- Kotlin, Jetpack Compose, minSdk 29. Two apps: `app-rider`, `app-verifier`; shared module `shared` (passport schema, canonical JSON, signature verification, test vectors).
- Room (+ SQLCipher or EncryptedFile) for the event store.
- LiteRT (TFLite) for the activity classifier, with an NNAPI/QNN delegate.
- On-device LLM: Qualcomm Genie (Llama 3.2 1B) or LiteRT-LM (Gemma 3n E2B), as decided in the spike (record the decision in `ARCHITECTURE.md`).
- STT: sherpa-onnx + AI4Bharat IndicConformer (ta, hi); TTS: Android TextToSpeech.
- Crypto: Android Keystore EC P-256, ECDSA SHA-256, StrongBox when available, key attestation.
- QR: ML Kit barcode scanning + ZXing for generation.
- ML training in `/ml` (Python, PyTorch/scikit-learn) → int8 TFLite export.

## Conventions
- Small, typed modules. No god classes.
- Every scoring output keeps the IDs of the source events it came from.
- Passport JSON is canonicalised (sorted keys, no whitespace) before signing; keep test vectors in `shared/test-vectors/`.
- Write unit tests for: scoring, canonical JSON, sign/verify, the tamper check, mock-location detection logic.
- Log inference latency, tokens/s, CPU %, battery temperature to an in-app telemetry HUD.

## Priorities (do in this order)
1. P0: sensor logger + activity classifier + live timeline
2. P0: event store + deterministic scoring
3. P0: Keystore signing + passport QR + verifier app
4. P0: integrity layer (mock GPS → refuse to sign)
5. P0: notification → JSON parser (regex prefilter + on-device LLM), user confirm
6. P1: voice query (Tamil/Hindi/English), LLM explanation, telemetry HUD and the NPU/CPU toggle
7. P2: consent log, key attestation in the verifier, PDF statement import

## Demo acceptance test
Airplane mode on → walk with the phone in a pocket → timeline shows riding/walking/waiting → a sample payout notification is parsed → generate the passport → the second phone verifies it → edit one byte → INVALID → enable a fake-GPS app → passport refuses to sign.
