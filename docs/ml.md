# Data and ML: the shift witness model

Owner: Dijo. Goal: an int8 LiteRT model that labels 5-second windows as **VEHICLE, WALKING or STATIONARY** with macro F1 ≥ 0.85 on sessions it has never seen.

## 1. Logger (build first, 16 Dec morning)

A debug screen in the rider app (`dev` flavour).

**Screen:**
- Three large buttons: **VEHICLE · WALKING · STATIONARY**. The active one is highlighted. Tapping switches the label from that moment.
- A position picker: **POCKET · HOLDER (handlebar) · BAG · HAND**.
- Mode picker for VEHICLE: **BIKE · SCOOTER · AUTO/CAR · BUS**.
- **Start / Stop** session, then **Export** (share sheet → Drive/WhatsApp to yourself).

**Recording:** accelerometer and gyroscope at 50 Hz (20 000 µs), GPS every 5 s, a foreground service so the screen can be off.

**File:** one CSV per session, named `{phoneId}_{yyyyMMdd_HHmmss}.csv`, plus a `.json` sidecar.

```csv
t_ms,ax,ay,az,gx,gy,gz,speed_mps,acc_m,is_mock,label,position,vehicle
1797481800123,0.12,9.71,0.33,0.01,-0.02,0.00,,,,STATIONARY,POCKET,
1797481800143,0.15,9.69,0.31,0.01,-0.01,0.00,0.0,6.5,0,STATIONARY,POCKET,
```
- No lat/lon: raw coordinates are never written.
- GPS columns are filled only on rows where a fix arrived; elsewhere they're empty.
- Sidecar: `{ "phoneId": "dijo-redmi", "model": "...", "android": 14, "person": "P1", "notes": "Anna Nagar ride" }`.
- **Raw files never go into git** (see `.gitignore`). Put them in the team Drive folder `saakshi-data/raw/`.

## 2. Labelling protocol

1. Choose the label **before** the activity starts, tap it, then do the activity.
2. At each change (parking, getting off, starting to walk), tap the new label as soon as it starts. Training ignores 3 s around each change, so a little lateness is fine.
3. **STATIONARY** covers sitting, standing and waiting outside a shop, with the phone in the chosen position. Include fidgeting and checking the phone.
4. **WALKING** includes stairs and walking into buildings (like a drop-off).
5. **VEHICLE** includes traffic stops. Don't switch to STATIONARY at signals shorter than about 1 minute. Real riders stop constantly, and the shift logic handles it.
6. One position per session. To change position, stop and start a new session.
7. Write anything odd in the sidecar notes ("phone fell", "auto not bike").

## 3. Data targets (by Fri 18 Dec, 12:00)

Check daily with `ml/.venv/bin/python ml/prepare.py --raw <dir> --report ml/data/coverage.md` (PASS/SHORT per target; a phone, position or vehicle counts once it has ≥ 15 min of a class).

| Class | Minimum total | Spread |
|---|---|---|
| VEHICLE | 6 h | ≥ 3 phones, POCKET and HOLDER both ≥ 1.5 h, ≥ 2 vehicle types |
| WALKING | 2 h | ≥ 3 phones, ≥ 2 positions |
| STATIONARY | 3 h | ≥ 3 phones, all positions |

Everyday commuting counts. Log every ride to college and back.

## 4. Preparation (`ml/prepare.py`)

1. Load the CSVs; sort by `t_ms`; drop duplicate timestamps.
2. Resample the accelerometer and gyroscope to **25 Hz** by linear interpolation on a uniform grid.
3. Add channels `|a| = sqrt(ax²+ay²+az²)` and `|g|`.
4. Drop 3 s on each side of every label change (position and vehicle changes count too), and the first and last 5 s of a session.
5. Windows: 125 samples (5 s), stride 62 (2.5 s). A window's label is the label of all its samples; skip mixed windows.
6. Attach the **median GNSS speed** of non-mock fixes in each window (or NaN) for the GBT baseline and for evaluation only. The CNN uses IMU only, because GPS is duty-cycled in production.
7. **Split by session, never by window**, to prevent leakage:
   - `test`: all sessions from one person (leave-one-person-out), rotating P1/P2/P3 for the report
   - `val`: 15% of the remaining sessions
   - `train`: the rest

Resampling and windowing are implemented twice, in `ml/core/signal.py` and `shared/.../shift/{Resampler,Windower}.kt`; `ParityTest.kt` and `ml/tests/test_signal.py` check both against `ml/tests/fixtures/parity.{csv,json}`.

## 5. Models

### 5.1 Baseline: gradient-boosted trees (`ml/baseline.py`)
Per window, for each of the 8 channels: mean, std, min, max, p10, p50, p90, zero-crossing rate; FFT energy in bands 0–1, 1–3, 3–6 and 6–12.5 Hz on |a| and |g|. Plus GNSS median speed when present. LightGBM or sklearn `HistGradientBoostingClassifier`. Report macro F1. This sets the bar the CNN must beat.

### 5.2 Production: 1D-CNN (`ml/train_cnn.py`, PyTorch)
```mermaid
flowchart TD
    IN["Input [B, 8, 125]"] --> C1["Conv1d 8 to 32, k=5, BN, ReLU, MaxPool(2)"]
    C1 --> C2["Conv1d 32 to 64, k=5, BN, ReLU, MaxPool(2)"]
    C2 --> C3["Conv1d 64 to 64, k=3, BN, ReLU"]
    C3 --> GAP["GlobalAvgPool"] --> DO["Dropout(0.3)"] --> FC["Linear 64 to 3: VEHICLE, WALKING, STATIONARY"]
```
- Per-channel standardisation; save the means and stds into `ml/export/norm.json` (the app applies the same).
- **Augmentation:** a random 3D rotation applied to the (ax, ay, az) and (gx, gy, gz) triplets together (makes it orientation-invariant); Gaussian jitter σ = 0.05; magnitude scaling 0.9–1.1; time shift.
- Class weights for imbalance. AdamW, lr 1e-3, cosine decay, 40 epochs, early stopping on val macro F1 (val loss breaks ties). Fixed seeds and deterministic algorithms; every hyperparameter is in `ml/config.json`.
- Each run writes `model.pt`, `norm.json` and `metrics.json` to `ml/runs/<run-id>/`.

### 5.3 Export (`ml/export.py`)
- PyTorch → float32 LiteRT with **litert-torch** (`litert_torch.convert`, formerly AI Edge Torch). The float32 model must match torch (max logit difference ≤ 1e-3, argmax agreement ≥ 0.98 on val).
- Post-training **int8** (static, ~500 representative training windows) with **litert-quantizer**, keeping float32 input and output. litert-torch's own PT2E int8 path makes the input and output int8, which `Cnn.kt` cannot feed.
- Every model is checked with the LiteRT interpreter: one float32 input `[1, 8, 125]` (already standardised), one float32 output `[1, 3]`.
- Ship int8 if its val macro F1 is within 0.02 of float32, else float32. `export/export.json` records which.
- Output: `activity_v{N}.tflite`, `norm.json`, `labels.json` → `ml/export/`. `--install` copies them to `rider/src/main/assets/models/` and refuses a model trained on synthetic data unless `--allow-synthetic`. This model is small (< 200 KB; the current int8 export is 40 KB), is committed to git and ships inside the APK. So far only a synthetic-trained model exists, so none is committed and the app runs its heuristic classifier.

### 5.4 Pipeline (`ml/pipeline.py`)
One command: `synth` (only with `--synthetic`) → `prepare` → coverage check → `baseline` → `train` → `export` → `evaluate` → gates (→ `install` with `--install`).

```mermaid
flowchart TD
    RAW[("data/raw: logger CSVs")] --> PREP
    SYN["synth.py (only with --synthetic)"] --> SRAW[("data/synthetic")] --> PREP["prepare.py: resample 25 Hz, windows, split by session"]
    PREP --> COV{"coverage check against the section 3 targets"}
    COV -- "too few windows in a split, or a target short (real data)" --> FAIL
    COV -- "passed, with --coverage" --> STOP["stop (daily check)"]
    COV -- passed --> BASE["baseline.py: GBT on handcrafted features"]
    BASE --> TRAIN["train_cnn.py: 1D-CNN, runs/run-id"]
    TRAIN --> EXPORT["export.py: float32 and int8 LiteRT, pick int8 if within 0.02"]
    EXPORT --> EVAL["evaluate.py: held-out person, LOPO, end to end, REPORT.md"]
    EVAL --> GATES{"shipped macro F1 at least 0.85 and at least the GBT?"}
    GATES -- "no, real data" --> FAIL["exit non-zero"]
    GATES -- "yes, or synthetic (warn only)" --> OK["done"]
    OK -- "--install" --> INST["export.py --install: copy into rider assets (refuses synthetic unless --allow-synthetic)"]
```

A stage is skipped when the hash of its inputs, code and config section is unchanged. It exits non-zero when a stage fails, a class has too few windows in a split, or (on real data only) a §3 coverage target is short, the shipped model's test macro F1 is below 0.85, or the shipped model scores below the GBT. `--coverage` stops after the coverage check (the daily check).

## 6. Evaluation (`ml/evaluate.py`) → `ml/REPORT.md`
- Macro F1, per-class precision and recall, a confusion matrix (PNG in `ml/figures/`), for the GBT, the float CNN and the shipped LiteRT model, on the held-out person.
- Leave-one-person-out results for each person, plus the mean (GBT and CNN retrained per fold).
- **End-to-end:** on the longest held-out session, minutes per motion class: labelled, predicted, and predicted after the 5-window majority vote the app's `Smoother` uses.
- The generated part of `REPORT.md` sits between `<!-- generated:start -->` and `<!-- generated:end -->`. The on-device table below it (latency per accelerator from the HUD, parser accuracy, LLM tokens/s, battery) is filled in by hand and survives regeneration.
- On-device latency so far (Moto g32, Snapdragon 680; the 40 KB int8 model trained on synthetic data, so only its speed means anything): CPU < 1 ms per window; GPU median 8 ms, p95 12 ms over 67 windows (18 Dec). On 20 Dec over 289 windows: CPU median 0.44 ms, p95 0.74 ms; GPU median 2.6 ms, p95 12.7 ms; the shipped heuristic median 14 µs (ml/REPORT.md). For a model this small the CPU is faster than the GPU. The app still tries NPU → GPU → CPU by default (CLAUDE.md hard rule 7); the HUD's Force CPU switch compares them. The iQOO numbers and the LLM latency and tokens/s are still open (no LLM model on a test phone yet).
- A report from synthetic data carries a SYNTHETIC banner.

## 7. Replay sample
Pick one clean 15–20 min session (ride, walk, wait, ride) and save it as `ml/data/sample/demo-ride.csv`. Ship the same file in the Release for judges.
- Until a real recording exists, `ml/synth.py` generates a synthetic ride at that path, labelled as synthetic.
- The rider APK bundles `ml/data/sample/` as a Gradle assets srcDir (no second copy).
- Replay uses data time: every timestamp t becomes t − t_last + replayStart. Speed (1×–20×) only changes the feed rate.
- Replay resamples the IMU to 25 Hz by linear interpolation (one implementation in `shared`). `label`, `position` and `vehicle` are ignored; `speed_mps`, `acc_m` and `is_mock` feed the fix path; the teleport check is skipped.

## 8. LLM parser evaluation
- `samples/notifications.json` has inputs and the expected JSON.
- Run each through the regex path and the LLM path on-device (an instrumented test). Report: accuracy per path, % handled by regex, LLM median latency, tokens/s. Enter them in the on-device table of `ml/REPORT.md`.
- Prompt and schema are in `samples/README.md`.
