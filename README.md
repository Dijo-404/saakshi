# Saakshi — your phone is your payslip

**iQOO Builders Cup 2026 · Track: FinTech and Commerce · Team Horizon**
(Dijo S Benelen, Divesh Kumar S, Hemhalatha V R)

> A delivery rider works 10 hours a day and has nothing to show a lender. Their phone saw every minute of it.
> **Saakshi** (Hindi/Tamil: *witness*) turns the phone's own sensors into a signed, worker-owned **Income Passport** that any lender can verify in seconds — offline, on-device, and without the platform's cooperation.

---

## The problem

- India had **~1.2 crore (120 lakh) gig and platform workers in FY25** (Economic Survey 2025-26), up ~55% from FY21.
- They are **"thin-file" borrowers**: no payslip, irregular deposits, no employer verification.
- In IDinsight's 2024 survey of 2,547 delivery drivers, **over 70% had never had a formal or digital loan**. 39% had faced a financial shock averaging **₹61,456 (about four months' earnings)**, and **47% of those turned to moneylenders**.
- NITI Aayog recommends **cash-flow-based lending** for platform workers instead of collateral. The data for that exists, but it is locked inside each platform. Existing gig-lending (e.g. KarmaLife) only works through a B2B deal with the platform.

## What Saakshi does

| Step | What happens | Phone capability |
|---|---|---|
| 1. Witness the shift | An on-device classifier labels the day as **riding / waiting at pickup / walking drop-off / off-shift** | Accelerometer, gyroscope, GNSS, NPU |
| 2. Capture earnings | Payout notifications (or a statement PDF) are parsed into a local earnings ledger by a small on-device LLM | Notification listener, on-device LLM |
| 3. Prove it's real | GNSS-vs-motion consistency + Play Integrity catch mock-GPS apps and emulators | Sensors, Play Integrity |
| 4. Score it | A **deterministic** income-stability engine (not the LLM) computes weekly income, active hours, and a stability band | Local compute |
| 5. Sign it | A 90-day summary is signed with a hardware-backed **Android Keystore** key | Secure hardware |
| 6. Share by consent | The rider shows a **QR Income Passport**; the lender's verifier app checks the signature and shows verified income | Camera (lender side) |
| 7. Ask in your language | "Indha vaaram evvalavu sambadhichen?" / "Is hafte kitna kamaya?" answered by voice, offline | Mic, IndicConformer STT, TTS |

**Raw location and earnings never leave the phone.** Only the signed summary is shared, and only when the rider chooses.

## Demo in 60 seconds

1. A teammate walks a loop with the phone in a pocket; the live timeline shows *on-shift: moving → waiting → drop-off*.
2. A sample payout notification arrives in airplane mode and is parsed into the ledger.
3. Tap **Generate Income Passport** → QR → the lender app scans it and shows verified weekly income and stability band.
4. Switch on a fake-GPS app → the passport **refuses to sign**: *integrity failed*.

## Who pays

Riders use it free. **NBFCs, micro-lenders and insurers pay per verified passport pull** (target ₹25–50, to be validated), replacing costly field verification. Roadmap: consent-based sharing via Account Aggregator-style flows.

## Why it's new

- **Worker-owned, platform-independent**: it works across platform switches and for platforms with no lending partner.
- **Sensor evidence of labour**, not just platform statements.
- None of the 2026 iQOO Hackathon winners built income or credit evidence. Fintech placed but never won, and Saakshi is not another scam detector.

## Docs

- [`PRD.md`](PRD.md): product requirements, users, scope, risks
- [`ARCHITECTURE.md`](ARCHITECTURE.md): on-device stack, data flow, passport format
- [`BUILD_PLAN.md`](BUILD_PLAN.md): Round 2 build plan (16–20 Dec) and the Final plan
- [`PITCH.md`](PITCH.md): Round 1 text, demo script, team video script
- [`CLAUDE.md`](CLAUDE.md): instructions for Claude Code working in this repo

## Status

Round 1 (idea). Code is written during the Cup window as the rules require. Nothing pre-built is carried in.
