# Team video script (Presentation, 10 points)

**Assumed length: about 3 minutes.** The portal's real limit is not known here (it needs a login). `docs/round2.md` plans the team video at 60 to 120 s and the demo video at 2 to 4 min. Check the portal and cut to its limit. For a 2-minute cut, drop the rows marked *cut first*.

## Rules for the shoot

- Film the app on a real phone, with the status bar visible, so airplane mode shows.
- Every number said aloud must match README "Proof". Say which phone it came from. Do not quote emulator or synthetic numbers as phone numbers.
- Replay, sample history and Payout Sim data are demo data. The app labels them DEMO and the verifier shows a DEMO DATA watermark. Keep the label in frame and say it once.
- The green VALID needs a real phone that has opened the `.saakshi` file. On an emulator the QR shows yellow KEY NOT VERIFIED and the full `.saakshi` file reads INVALID (the attestation chain does not reach a Google root).
- Voice questions need the speech model files on the phone (`docs/models.txt`). Test them before filming.
- Before filming, paste `expired-v2.qr.txt` and `tampered-amount.qr.txt` on the Lender phone and check they show EXPIRED and INVALID.
- Our own footage only. Murugan is an illustrative rider; say so in a caption.

## Flow

```mermaid
flowchart LR
    A[Problem<br/>0:00-0:25] --> B[Phone as witness<br/>0:25-0:40]
    B --> C[Live demo, airplane mode<br/>0:40-2:00]
    C --> C1[Replay ride] --> C2[Payout] --> C3[Passport QR] --> C4[Lender check VALID]
    C4 --> C5[Tamper: INVALID] --> C6[Expired] --> C7[Income range] --> C8[Loan guide]
    C8 --> D[On-device AI<br/>2:00-2:25]
    D --> E[Privacy<br/>2:25-2:35]
    E --> F[Business<br/>2:35-2:50]
    F --> G[Ask<br/>2:50-3:00]
```

## Shot list

| Time | On screen | Voice-over |
|---|---|---|
| 0:00–0:12 | Hemhalatha on camera. B-roll of riders waiting outside a restaurant (our footage). Caption: "Murugan is an illustrative rider." | "Murugan rides ten hours a day in Chennai. When his bike breaks down, the bank asks for a salary slip. He has never had one." |
| 0:12–0:25 | Hemhalatha. Caption with source: about 1.2 crore gig workers; over 70 % never borrowed from a bank or lending app (IDinsight 2024, `docs/sources.md`). | "India has about 1.2 crore gig workers. Most have no formal proof of income, so they go to moneylenders." |
| 0:25–0:40 | Dijo holding the phone. Simple graphic: motion, GPS, payout alert → phone → signed QR. | "But his phone has seen every hour of that work. Saakshi turns what the phone already saw into a signed Income Passport that a lender can check." |
| 0:40–0:48 | Phone close-up: swipe down, airplane mode on. Open Saakshi in the Tester role. | Divesh: "Everything you see runs offline. Airplane mode is on." |
| 0:48–1:00 | Settings → Replay sample ride at 20×. Timeline fills with RIDING, DROP_OFF and WAITING. DEMO label in frame. | "We replay a recorded ride, because we can't ride on camera. It is marked DEMO everywhere. Saakshi sorts riding, drop-offs and waiting from motion and speed." |
| 1:00–1:10 | Settings → Payout Sim → Send sample payout. Earnings shows a pending ₹1,240.50 PAYOUT (DEMO). Tap confirm. | "A payout notification arrives. Saakshi reads the amount, and the rider confirms it. Nothing goes into the ledger without his tap." |
| 1:10–1:20 | Passport tab → Income Passport. The card flips to a QR with the DEMO label and "Valid until". | "He makes an Income Passport. The phone's secure chip signs it. It is valid for 30 days." |
| 1:20–1:35 | Second phone, Lender role. Open the shared `.saakshi` file: green VALID, weekly income, hours, stability, DEMO DATA watermark. Then scan the QR: green. | "The lender checks it on their own phone, also offline. Green means the signature is real and the key lives in secure hardware inside our app." |
| 1:35–1:42 | Lender phone: Check → paste `tampered-amount.qr.txt`. Red INVALID. | "Change one digit of the income, and it is INVALID." |
| 1:42–1:48 | *Cut first.* Lender phone: paste `expired-v2.qr.txt`. Orange EXPIRED. | "An old passport shows EXPIRED, so a lender never relies on stale income." |
| 1:48–1:54 | *Cut first.* Rider phone: switch on "Show an income range instead of exact figures", generate again. Lender sees a weekly range, e.g. ₹5,000–6,000. | "The rider can share a range instead of the exact figure." |
| 1:54–2:00 | Lender result, scroll to the loan guide: largest safe monthly EMI and loan for 12 months. | "And the lender sees the largest EMI that income can safely carry. Fixed rules, not AI." |
| 2:00–2:12 | Telemetry HUD over the app: classifier latency, accelerator, battery temperature. Toggle Force CPU. | "The AI runs on the phone. A small activity model takes under a millisecond per window on a Moto g32 CPU. A small language model reads payout alerts that the rule-based parser misses." |
| 2:12–2:25 | Rider asks in Tamil: "indha vaaram evvalavu sambadhichen?" The app answers aloud. Captions in English. | "He can ask in Tamil, Hindi or English and hear the answer. The language model never computes money. It only reads text and explains numbers it is given." |
| 2:25–2:35 | *Cut first.* Settings screen: Delete my data. Graphic: raw data stays on the phone, only the signed summary leaves. | "Raw location, notification text and audio never leave the phone. The app has no internet permission. Only the signed summary leaves, when he chooses." |
| 2:35–2:50 | All three on camera. | "Riders use it free. Lenders and insurers pay ₹25 to 50 per verified check, far less than a field visit. That price is ours to test with lenders." |
| 2:50–3:00 | All three. End card: Saakshi, Team Horizon, repo URL. | "We want one lender pilot with fifty riders. We're Team Horizon. Your phone is your payslip." |

## Honest limits to keep out of the voice-over

- The activity model is trained on synthetic data and is not in the APK; the app uses its heuristic classifier. Do not quote an F1. Film the HUD row only with a build that has the model installed (`ml/pipeline.py --install`), or drop the latency line.
- The LLM parser has not run on a phone yet. Do not quote LLM speed as a phone number.
- No iQOO numbers exist yet. Do not say "on the iQOO 16" until they do.
- The battery figure (≈ 1.4 %/h, Moto g32) is an estimate over 20 min, not a measured hour. If used, say "estimated".
