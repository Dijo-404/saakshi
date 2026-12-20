# Saakshi: your phone is your payslip

**iQOO Builders Cup 2026 · FinTech and Commerce · Team Horizon**
Dijo S Benelen · Divesh Kumar S · Hemhalatha V R

---

Picture Murugan, a delivery rider in Chennai. He works ten-hour days. When his bike breaks down, the bank asks for a salary slip he has never had. A moneylender gives him the cash in an hour, at a rate that will eat months of his earnings.

Murugan is the norm. India has about 1.2 crore gig and platform workers. In IDinsight's 2024 survey of 2,547 delivery drivers, more than 70% had never borrowed from a bank or a lending app, and nearly half of those hit by a money emergency went to a moneylender.

The proof that Murugan works is already in his pocket. His phone has felt every kilometre, every wait outside a restaurant and every payout alert. No one has turned that into something a lender will accept.

**Saakshi** (Hindi and Tamil for *witness*) does.

## How it works

Saakshi runs quietly on the rider's phone and builds an income record from three things only the phone has:

1. **Motion and GPS**: a small model on the phone recognises when he is riding, walking a drop-off or waiting for an order.
2. **Payout alerts**: a small language model, also on the phone, reads payout notifications and turns them into an earnings ledger.
3. **The phone's secure chip**: it signs the record, so nobody can edit it afterwards. That includes the rider.

When he needs a loan, he shows a QR code. The lender scans it and sees verified weekly income, the hours behind it, and how steady it has been. If someone tries to cheat with a fake-GPS app, Saakshi refuses to sign.

Only the signed summary ever leaves the phone, and only when the rider chooses. It all works offline. He can ask *"indha vaaram evvalavu sambadhichen?"* ("how much did I earn this week?") in Tamil or Hindi and hear the answer.

## Why it matters now

Lenders already know gig workers repay. KarmaLife reports about 90% on-time repayment on loans to platform workers. Today that only works through a deal with each platform. Saakshi belongs to the worker and moves with him when he switches apps.

## Business

- Free for riders.
- NBFCs, micro-lenders and insurers pay **₹25–50 per verified check**. That is far cheaper than sending a field officer, and the price is our assumption to test with lenders.
- Distribution through rider unions, e-Shram facilitation centres and lenders' own field teams.

## What you can try (Round 2)

One app, **Saakshi**. You pick a role at first run; switching role later needs the phone's screen lock.

| Role | What it does |
|---|---|
| **Rider** | Shift timeline, earnings ledger with a weekly income chart, Income Passport QR, voice questions |
| **Lender** | Scans a passport (or opens the file) and shows verified income or *INVALID*; keeps a list of recent checks on the phone |
| **Tester** (test builds only) | Everything above, plus Payout Sim, which sends a sample payout notification so you can test without a delivery job, and a Fake location switch for the spoof test |

Any role can turn on **Lock Saakshi** in Settings, so the app asks for the fingerprint or screen lock when it opens.

Download `saakshi-round2.apk` from the [Releases](../../releases) page. [`docs/setup.md`](docs/setup.md#7-judge-quick-test) has a five-minute test that needs no riding.

## Build

```bash
./gradlew test :rider:assembleDevDebug
scripts/manifest.sh    # demo and prod builds have no INTERNET permission
scripts/release.sh     # signed Round 2 APK in dist/ (needs scripts/keystore.sh once)
```

Details, model files and CI: [`docs/setup.md`](docs/setup.md).

## Measured numbers

| What | Phone | Number |
|---|---|---|
| Activity classifier macro-F1 (held-out riders), real data | — | Not measured (no real sessions logged yet) |
| Activity classifier latency per window | iQOO | TBD |
| LLM payout parse latency / tokens per second | iQOO | TBD |
| Speech-to-text latency (5 s question) | iQOO | TBD |
| Battery drain per hour of shift | iQOO | TBD |
| Battery temperature after 1 h shift | iQOO | TBD |
| Activity classifier latency per window (int8, 40 KB; trained on synthetic data, so accuracy is not meaningful) | Moto g32 (Snapdragon 680) | CPU < 1 ms; GPU median 8 ms, p95 12 ms (67 windows) |
| Passport generation / verification | Moto g32 | 156 ms / 25–54 ms |
| Battery per hour of shift, Saakshi only | Moto g32 | ≈ 55 mAh/h ≈ 1.4 %/h of 3901 mAh, GPS 93 % of it. Android batterystats estimate over 20 min, screen excluded, indoors with no GPS fix; not a measured drain |
| Battery temperature / thermal status during tests | Moto g32 | 31 °C, status 0 |
| Activity classifier macro-F1 on **SYNTHETIC** data (held-out synthetic person P3; proves the pipeline runs, says nothing about real rides) | Host (Linux x86_64, Intel Core Ultra 9 185H), not a phone | GBT 1.000; float CNN 1.000; int8 LiteRT 1.000 (`ml/REPORT.md`, run `57879a27bfb2`) |
| Activity classifier latency per window (the same synthetic-trained int8 model, sample ride replayed at 20×) | Emulator (x86_64, android-36), not a phone | CPU < 1 ms (35 logged windows, all 0 ms at the HUD's 1 ms resolution); GPU not available: LiteRT's OpenGL delegate fails to compile the model under SwiftShader, so it ran on CPU |
| Passport generation | Emulator (x86_64, android-36), not a phone | Median 12 ms of 5 (10–16 ms). The emulator's Keystore is software, not a phone's TEE |
| LLM payout parse (Settings → Earnings → Parser eval, 30 samples), Qwen2.5-1.5B-Instruct q8 `.litertlm` (1.6 GB, Apache 2.0; a stand-in, not the planned Gemma) | Emulator (x86_64, android-36), not a phone, CPU, 4 cores | LLM path 17/30; regex 29/30 (handles 80 %); regex + LLM 29/30 (recomputed from the emulator run with the merge rule; 26/30 before it, when the LLM answer replaced every non-confident regex result); median 11.7 s per notification. The app's own tokens/s figure reads 0 (characters ÷ 4 over the whole call, rounded down) |
| LLM speed, same model, LiteRT-LM 0.20.1 `litert-lm benchmark` (256 prefill, 64 decode tokens, 3 runs) | Host (Linux x86_64, Intel Core Ultra 9 185H), not a phone, CPU, 4 threads | Decode 23.7 tokens/s; prefill 207 tokens/s |

## Repository guide

| File | What's in it |
|---|---|
| [`docs/prd.md`](docs/prd.md) | Users, features, priorities, success metrics, risks |
| [`docs/architecture.md`](docs/architecture.md) | Components, data flow, tech decisions |
| [`docs/android.md`](docs/android.md) | Permissions, services, battery and OEM notes, security |
| [`docs/ml.md`](docs/ml.md) | Sensor logging, labelling, training, export, evaluation |
| [`docs/scoring.md`](docs/scoring.md) | Exact income and stability formulas |
| [`docs/passport.md`](docs/passport.md) | Passport format, signing, QR encoding, verification |
| [`docs/setup.md`](docs/setup.md) | Dev setup, builds, model files, releases, judge quick test |
| [`docs/plan.md`](docs/plan.md) | Day-by-day plan and owners |
| [`docs/round2.md`](docs/round2.md) | The five Round 2 links, specs and checklist |
| [`docs/pitch.md`](docs/pitch.md) | Pitch deck outline, video scripts, judge Q&A |
| [`CLAUDE.md`](CLAUDE.md) | Rules and priorities for Claude Code |
| [`docs/sources.md`](docs/sources.md) | Links for every number we quote |
| [`ATTRIBUTION.md`](ATTRIBUTION.md) | Open-source libraries and models we use |
| [`samples/`](samples) | Sample payout notifications with expected parses |

## Status

Round 1 idea shortlisted. The Round 2 prototype is being built from 16 to 20 Dec 2026. As the Cup rules require, all code is written during the Cup; we use only public libraries, credited in `ATTRIBUTION.md`.

Still open for Round 2:
- The activity model is trained on synthetic data only, so there is no real F1 yet. No model is committed, and the app uses its heuristic classifier until a real-data model exists. `demo-ride.csv` and `ml/REPORT.md` are synthetic and say so.
- The iQOO numbers, a measured battery drain over ≥ 1 h, and the LLM and speech-to-text numbers on a phone (those models are not on a test phone yet). The LLM rows above come from an emulator and this Linux host, not a phone.
- The Tamil and Hindi text has been reviewed by a non-native speaker; a native-speaker check is still to do.
- Play Integrity (F15) is not built: it needs a Play Console project and a server.
