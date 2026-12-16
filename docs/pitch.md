# Pitch material

## Round 1 (as submitted)
**Project name:** Saakshi: your phone is your payslip
**Text:** see `round1.txt`.

## Lines that work
- "His phone already saw him work ten hours. Saakshi lets it testify."
- "Proof of income for 1.2 crore Indians who never get a payslip."
- "The data stays on his phone. Only the proof leaves."

## Pitch deck: 10 slides (Round 2 link #5)
Style: big type, one idea per slide, real photos of the team riding and testing (our own photos only), the app on a phone frame.

| # | Title | Content |
|---|---|---|
| 1 | **Saakshi: your phone is your payslip** | Logo, team Horizon, FinTech and Commerce, one phone screenshot |
| 2 | **Meet Murugan** | Ten-hour days. Bike breaks down. The bank asks for a salary slip; a moneylender says yes in an hour. (Illustrative rider) |
| 3 | **He's not alone** | ~1.2 crore gig workers · 70%+ of surveyed drivers never had a formal or digital loan · nearly half of those hit by a shock went to moneylenders. Sources in small type |
| 4 | **The proof is already in his pocket** | Motion, GPS and payout alerts already record his work. Nobody turns them into something a lender trusts |
| 5 | **How Saakshi works** | Three icons: phone sensors → on-device AI → secure-chip signature → QR → lender scan |
| 6 | **Trust, built in** | Fake GPS refused; payouts with no witnessed work flagged; key attestation; the AI never decides credit; raw data never leaves the phone |
| 7 | **Built and measured** | Activity model F1, on-device latency, LLM tokens/s, parse accuracy, battery %/h, passport sign and verify times (from `ml/REPORT.md`) |
| 8 | **Business** | Free for riders; lenders and insurers pay ₹25–50 per verified check; first 100 riders via rider groups; one NBFC/MFI pilot |
| 9 | **Why now, why us** | Lenders already see ~90% on-time repayment from gig workers via platform deals; Saakshi works without the platform. Team: ML, core app, voice and UX |
| 10 | **Roadmap and ask** | Final on the iQOO 16: NPU acceleration, a field pilot with 50 riders, a lender API. "Your phone is your payslip." |

## Team video: 60–120 s (Round 2 link #3)
| Time | Shot | Words |
|---|---|---|
| 0–15 s | Hemhalatha on camera, delivery riders outside a restaurant (B-roll we film) | "Every evening outside this restaurant, a dozen riders wait for orders. Most of them can't get a bank loan, because they don't have a salary slip." |
| 15–30 s | Dijo | "But their phone has seen every hour of their work. We built Saakshi to turn that into proof." |
| 30–70 s | Screen + phone: airplane mode → timeline → payout → passport QR → second phone VALID → fake GPS refused | Divesh narrates: "Everything runs on the phone, even offline. It's signed by the phone's secure chip, and if you fake your location it refuses to sign." |
| 70–85 s | HUD close-up | "The activity model runs in X milliseconds on the phone; the language model reads payouts at Y tokens a second." |
| 85–105 s | All three | "Free for riders. Lenders pay a small fee per verified check, far cheaper than a field visit. We're Team Horizon, and this is Saakshi." |

## Demo video: 2–4 min (Round 2 link #2)
Follow the eight steps in `round2.md` §2. One continuous take for the main flow if possible, with captions for each step. Keep the status bar visible to show airplane mode.

## Final pitch: 3 minutes
1. **Person (30 s):** Murugan's story.
2. **Insight (15 s):** the evidence already exists on his phone.
3. **Live demo (75 s):** on the iQOO 16, airplane mode, the walk on stage, payout, passport, second phone verifies, fake GPS refused, ask in Tamil.
4. **Under the hood (30 s):** NPU numbers on the HUD; the AI never decides credit; hardware-backed signature.
5. **Business (20 s):** who pays, first pilots.
6. **Close (10 s):** "Your phone is your payslip."

## Judge Q&A
- **Can't someone fake it by shaking the phone?** Motion has to agree with GPS speed, payouts must match witnessed work, and anomalies are printed on the passport for the lender to weigh. Faking weeks of consistent shifts costs more than the loan is worth.
- **Can't anyone sign fake JSON with their own key?** The verifier checks key attestation: the signing key must live in the phone's secure hardware, inside our app, signed by our release certificate. Without that, it shows a yellow "key not verified" state.
- **Why not just use platform statements?** They need the platform's cooperation, don't move with the worker, and miss multi-app or off-app work. Saakshi belongs to the worker.
- **Privacy?** Raw location, notification text and audio are never stored or sent. The rider app has no internet permission in the release build.
- **Is the AI making credit decisions?** No. It reads notification text and explains numbers; the scoring rules are fixed, published (`scoring.md`) and tested.
- **Isn't this Anchor?** Anchor detected location spoofing. For us, spoof detection is one guardrail; the product is income proof and credit access.
- **Why would lenders pay?** Field verification visits and defaults on thin-file borrowers are expensive; a ₹25–50 check is cheap. We'll test the price in pilot conversations.
- **Notification access feels invasive.** The rider picks which apps; only the amount and time are kept; the text is discarded right away. Statement import is the alternative.
