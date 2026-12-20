# Pitch material

## Round 1 (as submitted)
**Project name:** Saakshi: your phone is your payslip
**Text** (as submitted):

> Picture Murugan, a delivery rider in Chennai. He works ten-hour days. When his bike breaks down, the bank asks for a salary slip he has never had. A moneylender gives him the cash in an hour, at a rate that will eat months of his earnings.
>
> Murugan is the norm. India has about 1.2 crore gig workers (Economic Survey 2025-26). In IDinsight's 2024 survey of 2,547 delivery drivers, over 70% had never borrowed from a bank or a lending app, and nearly half of those hit by a money emergency went to a moneylender.
>
> The proof that Murugan works is already in his pocket. His phone has felt every kilometre, every wait outside a restaurant and every payout alert. No one has turned that into something a lender will accept.
>
> Saakshi does. It runs quietly on the rider's phone, building an income record from three things only the phone has:
> - motion and GPS that show when he is actually on shift,
> - payout notifications, read by a small AI model on the phone itself,
> - the phone's secure chip, which signs the record so it can't be edited.
>
> When he needs a loan, he shows a QR code. The lender scans it and sees verified weekly income and how steady it has been. If someone tries to cheat with a fake-GPS app, Saakshi refuses to sign.
>
> Only that signed summary ever leaves the phone, and only when the rider chooses. It all works offline, and he can ask "indha vaaram evvalavu sambadhichen?" ("how much did I earn this week?") in Tamil or Hindi and hear the answer.
>
> Why now: lenders already know gig workers repay (KarmaLife reports 90% on time), but only through deals with each platform. Saakshi belongs to the worker and moves with him when he switches apps.
>
> Business: free for riders. NBFCs, micro-lenders and insurers pay Rs 25-50 per verified check, far cheaper than a field visit.
>
> By 20 Dec: a live demo. We walk with the phone in a pocket and watch the shift build up, then a second phone scans and verifies the passport. Finally, we switch on fake GPS and watch Saakshi refuse to sign.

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
Replaced by `docs/video.md`. Kept for reference.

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
- **Can't someone fake it by shaking the phone?** Motion has to agree with GPS speed, and a recent mock location refuses the passport. Odd entries (a backdated payout, a payout with no shift near it, a sudden income jump) are flagged to the worker on the Passport tab and in the explanation, with the events behind them, so they can fix them before sharing. The flags are not signed today, so the lender does not see them. A worker can also match payouts to their own bank credit SMS. Faking weeks of consistent shifts costs more than the loan is worth.
- **Can't anyone sign fake JSON with their own key?** The verifier checks key attestation: the signing key must live in the phone's secure hardware, inside our app, signed by our release certificate. Without that, it shows a yellow "key not verified" state.
- **Is this only for delivery riders?** No. The worker picks one of six kinds of gig work: delivery, rides, logistics, home services, care and domestic, or online freelance. Moving work uses the sensor timeline, home and care visits count time at the job, and online work turns GPS off. The signed passport has the same fields for all of them.
- **Does the lender have to install the app?** Not to try it. https://saakshi-passport.vercel.app checks a QR or `.saakshi` file in the browser. The browser does not check the key attestation chain, so its best result is yellow; green needs the app.
- **Why not just use platform statements?** They need the platform's cooperation, don't move with the worker, and miss multi-app or off-app work. Saakshi belongs to the worker.
- **Privacy?** Raw location, notification text and audio are never stored or sent. The rider app has no internet permission in the release build.
- **Is the AI making credit decisions?** No. It reads notification text and explains numbers; the scoring rules are fixed, published (`scoring.md`) and tested.
- **Isn't this Anchor?** Anchor detected location spoofing. For us, spoof detection is one guardrail; the product is income proof and credit access.
- **Why would lenders pay?** Field verification visits and defaults on thin-file borrowers are expensive; a ₹25–50 check is cheap. We'll test the price in pilot conversations.
- **Notification access feels invasive.** The rider picks which apps; only the amount and time are kept; the text is discarded right away. Statement import is the alternative.
