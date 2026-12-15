# Saakshi: architecture

## Overview

```
┌──────────────────────── Rider phone (Android, all on-device) ────────────────────────┐
│                                                                                     │
│  Sensors (IMU 25 Hz, GNSS duty-cycled) ──► Activity classifier (1D-CNN, LiteRT/NPU) ─┐│
│                                                                                     ││
│  NotificationListenerService ──► Earnings parser (Llama 3.2 1B / Gemma 3n, local) ──┤│
│  Statement PDF import ──────────► (same parser)                                     ││
│                                                                                     ▼│
│  Integrity layer: mock-location flag, GNSS-vs-IMU speed check, Play Integrity ──► Event store (Room/SQLite, encrypted)
│                                                                                     ││
│                                              Deterministic scoring engine (Kotlin) ◄┘│
│                                                         │                            │
│                                  Passport builder ──► Android Keystore sign (EC P-256, StrongBox if available)
│                                                         │                            │
│  Voice: IndicConformer STT (sherpa-onnx) ─► intent ─► answer from DB ─► Android TTS   │
│                                                         ▼                            │
│                                                    QR code                           │
└─────────────────────────────────────────────────────────┼────────────────────────────┘
                                                          ▼
                       Verifier app: scan QR ─► verify signature + attestation ─► show summary
```

## Components

### 1. Shift witness (Dijo, ML)
- **Input**: accelerometer + gyroscope at 25 Hz (batched via `SensorManager` with `maxReportLatencyUs`), GNSS speed/bearing every 10–30 s.
- **Windows**: 5 s windows, 50% overlap; features: magnitude stats, FFT band energy, jerk, GNSS speed.
- **Model**: small 1D-CNN (or GRU) → classes `RIDING`, `WAITING`, `WALKING`, `STILL`. Train in PyTorch → export TFLite (int8) → run via LiteRT with the NNAPI/QNN delegate when available, CPU fallback.
- **Baseline first**: gradient-boosted trees on hand features (fast to ship), then the CNN.
- **Smoothing**: HMM / majority filter over windows → shift segments.
- **Data**: our own logged rides and walks (CSV: `t, ax, ay, az, gx, gy, gz, lat, lon, speed, label`). Logger app built on day 1.

### 2. Earnings capture
- `NotificationListenerService` filters known payout-style notifications (configurable package list, no hard-coded platform scraping).
- On-device LLM with a **strict JSON schema** prompt → `{platform, amount_inr, kind: payout|incentive|tip|deduction, timestamp}`.
- Regex pre-filter for amounts; the LLM only for ambiguous text. The user confirms each new entry (one tap).
- Fallback: manual add, or PDF statement import (text extraction + same parser).
- Runtime options: Qualcomm Genie / QNN (Llama 3.2 1B w4a16, ~50+ tok/s on 8 Elite class), or LiteRT-LM (Gemma 3n E2B). Pick one in the day-1 spike.

### 3. Integrity layer
- `Location.isMock()` (API 31+) / `isFromMockProvider()`.
- GNSS speed vs IMU activity: e.g. 30 km/h GNSS speed with a `STILL` IMU → flag.
- Teleport check: implausible jumps between fixes.
- Play Integrity API verdict (device + app integrity); the verdict is recorded into the passport.
- Any hard fail → passport generation is blocked and the UI shows the reason.

### 4. Scoring engine (Divesh)
- Pure Kotlin, deterministic, unit-tested. No LLM.
- Outputs per week: `active_hours`, `riding_hours`, `earnings_total`, `earnings_per_active_hour`, `days_worked`.
- 90-day: median weekly income, coefficient of variation → **stability band** A (CV<0.25) / B (<0.5) / C.
- Every output keeps references to the event IDs it was computed from.

### 5. Income Passport
```json
{
  "v": 1,
  "subject": "pseudonymous-id (hash of keystore public key)",
  "period": {"from": "2026-09-18", "to": "2026-12-17"},
  "weekly_income_median_inr": 5400,
  "active_hours_per_week_median": 52,
  "days_worked": 74,
  "stability_band": "B",
  "integrity": {"mock_location_events": 0, "play_integrity": "MEETS_DEVICE_INTEGRITY"},
  "issued_at": "2026-12-17T10:30:00+05:30",
  "pubkey": "<base64 EC P-256>",
  "attestation_chain": "<optional, key attestation>",
  "sig": "<base64 ECDSA over canonical JSON>"
}
```
- Canonical JSON → ECDSA P-256 via Android Keystore (non-exportable key, StrongBox where present).
- QR: compressed (deflate + base45) to fit; if too big, the QR carries a short summary and the full JSON is shared via the Android share sheet.

### 6. Verifier app
- Scan QR (CameraX + ML Kit barcode) → decode → verify signature → (optional) verify key attestation chain → render summary + integrity badges.
- Works offline. A tampered byte → "INVALID".

### 7. Voice
- STT: AI4Bharat IndicConformer via sherpa-onnx (int8, ~190 MB per language); English via Whisper tiny/base.
- Intent: small rule-based / LLM intent → query the DB → answer via Android TTS (ta-IN, hi-IN, en-IN).

### 8. Telemetry HUD
- Overlay showing inference latency, tokens/s, CPU %, battery temperature (`BatteryManager`), memory.
- NPU vs CPU toggle for the classifier and LLM.

## Tech choices

| Area | Choice |
|---|---|
| App | Kotlin, Jetpack Compose, minSdk 29, targetSdk latest |
| Storage | Room + SQLCipher (or EncryptedFile) |
| ML training | Python, PyTorch, scikit-learn → TFLite int8 |
| On-device ML | LiteRT (TFLite) + NNAPI/QNN delegate; Qualcomm AI Hub assets |
| LLM | Qualcomm Genie (Llama 3.2 1B) or LiteRT-LM (Gemma 3n E2B), decided in the spike |
| STT | sherpa-onnx + IndicConformer; Whisper for English |
| Crypto | Android Keystore, ECDSA P-256, key attestation |
| QR | ZXing / ML Kit |

## Repo layout (planned)

```
/app-rider        Android app (Saakshi)
/app-verifier     Android app (Saakshi Check)
/ml               data logger exports, training notebooks, export scripts
/ml/data          (gitignored raw logs) + small sample set
/shared           passport schema, canonical JSON, test vectors
/docs             these docs
```
