# Saakshi: product requirements

## 1. Users

| User | Need | Where they meet Saakshi |
|---|---|---|
| **Rider** (primary): two-wheeler delivery / ride-hailing worker, 20–38, Android, Tamil/Hindi/English | Prove income to get a loan, a bike EMI, a rental or insurance without a payslip | Rider app (Saakshi) |
| **Verifier**: NBFC, micro-lender or insurer field officer / underwriter | Trust a borrower's income fast and cheaply; detect fraud | Verifier app (Saakshi Check), or later an API |

## 2. Goals

1. Produce a **tamper-evident, signed proof of work and income** entirely on the phone.
2. Keep **raw data on-device**; share only a signed summary, with consent.
3. Make the **phone central**: sensors, on-device AI, secure hardware and camera do the work.
4. Be **demoable live in 60 seconds**, offline.

### Non-goals (for the Cup)

- Saakshi does not make lending decisions. The LLM never decides credit.
- No real platform integrations or scraping of platform apps; it uses notifications or a statement import only.
- No blockchain or tokens. It uses plain digital signatures.
- No real money movement.

## 3. Features and priority

| ID | Feature | Priority | Done when |
|---|---|---|---|
| F1 | **Shift witness**: IMU+GNSS activity classifier (riding / waiting / walking / still) with a live timeline | P0 | ≥85% accuracy on our held-out ride data; runs at ≤25 Hz, batched |
| F2 | **Earnings capture**: notification listener → on-device LLM → structured `{platform, amount, type, time}`; a manual add and statement-PDF import fallback | P0 | Parses our 30 sample notifications correctly, offline |
| F3 | **Integrity check**: mock-location detection, GNSS-vs-IMU consistency, Play Integrity verdict | P0 | Fake-GPS app → passport refuses to sign |
| F4 | **Stability score**: deterministic weekly income, active hours, consistency band (A/B/C) | P0 | Unit-tested; every number traceable to events |
| F5 | **Income Passport**: 90-day summary signed by an Android Keystore key → QR | P0 | The verifier validates the signature; a tampered QR fails |
| F6 | **Verifier app**: scan QR, verify signature, show summary and integrity status | P0 | Works offline with a pinned public key |
| F7 | **Voice query** in Tamil/Hindi/English via on-device STT + TTS | P1 | "How much did I earn this week?" answered offline |
| F8 | **LLM explanation** of the score in the user's language (explains only, never decides) | P1 | Explanation cites the numbers from F4 |
| F9 | **Telemetry HUD**: latency, tokens/s, CPU %, battery temperature; NPU-vs-CPU toggle | P1 | Visible in the demo; matches HackTracker |
| F10 | Consent log and revoke (which passports were shared, when, with whom) | P2 | — |

## 4. Success metrics (demo)

- Activity classifier accuracy ≥85% (macro F1 reported).
- Notification-parse accuracy ≥95% on the sample set.
- Passport generation <2 s; verification <1 s.
- Spoof detection: 100% of fake-GPS demo runs blocked.
- Battery drain from background witnessing ≤3%/hour (measured).

## 5. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Platform terms on reading notifications | Process locally, store only amounts, offer statement-PDF import instead |
| "Isn't this Anchor (2026 spoof-detector winner)?" | Spoof-checking is a guardrail, not the product. The product is income evidence and credit access |
| AI safety: the LLM hallucinating income | The LLM only parses and explains; the scoring is deterministic; every number links to source events; the user confirms parsed entries |
| Faking work by shaking the phone | Classifier trained on real ride patterns; GNSS speed and route consistency checks; anomaly flags appear on the passport |
| Battery and heat (HackTracker) | Sensor batching, GNSS duty-cycling, LLM idle except on notification events, NPU offload |
| Thin training data | Log 5+ days of real rides and walks across the team from day 1; augment; keep classes coarse |
| Lender trust in self-generated data | Hardware-backed key attestation + Play Integrity + "integrity band" on the passport; pilot pricing per pull |

## 6. Business model

- Free for riders.
- Lenders and insurers pay **per verified passport pull** (target ₹25–50, an assumption to validate) versus field verification costs.
- Later: B2B dashboard, insurer risk bands, Account Aggregator-style consent flows, and partnerships with rider unions and e-Shram facilitation centres for distribution.

## 7. Key evidence (for the pitch)

- Economic Survey 2025-26: ~120 lakh gig workers in FY25, up from 77 lakh in FY21.
- IDinsight (2024, n=2,547 drivers): >70% had no formal or digital loan; 39% faced a shock averaging ₹61,456; 47% of those borrowed from moneylenders.
- NITI Aayog (2022) policy brief: recommends cash-flow-based loans for platform workers.
- CGAP, "Putting Gig Data to Work": 90% on-time repayment for KarmaLife's gig-worker loans (requires a platform partnership, which Saakshi does not).
