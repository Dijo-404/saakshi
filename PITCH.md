# Saakshi: pitch material

## Round 1 submission (as submitted)

**Project name:** Saakshi: your phone is your payslip. Sensor-verified, signed income passports for gig riders, on-device

**Idea:** see `ROUND1.txt` (the exact text pasted into the portal, ≤2000 characters).

## One-liners
- "A rider's phone already saw them work 10 hours. Saakshi lets it testify."
- "Proof of income for the 1.2 crore Indians who don't get a payslip."
- "Worker-owned, platform-independent, offline, signed."

## Final pitch (3 minutes)

1. **Person first (30 s)**: Murugan, Swiggy/Zepto rider in Chennai, 10 hours a day, ₹22k/month. His bike breaks; the bank says "no payslip"; the moneylender says yes at 5% a month. 47% of riders hit by a shock end up there (IDinsight).
2. **Insight (15 s)**: the evidence exists: his phone's sensors witnessed every shift. It's just never been turned into something a lender trusts.
3. **Live demo (75 s)**: airplane mode on, walk → live timeline → payout notification parsed → passport QR → the lender phone verifies → switch on fake GPS → refuses to sign. Ask in Tamil: "indha vaaram evvalavu sambadhichen?"
4. **Under the hood (30 s)**: IMU+GNSS classifier on the NPU, 1B LLM parsing locally at X tok/s, deterministic scoring (the AI never decides credit), hardware-backed Keystore signature. Numbers on the HUD: latency, temperature, battery.
5. **Business (20 s)**: free for riders; lenders pay ₹25–50 per verified pull; distribution via rider unions, e-Shram centres, NBFC field teams.
6. **Close (10 s)**: "Your phone is your payslip."

## Judge Q&A prep
- *Can't riders fake it by shaking the phone?* The classifier is trained on real ride signatures plus GNSS speed and route consistency checks; anomalies lower the integrity band shown to the lender.
- *Why not just use platform statements?* They require platform cooperation, don't move with the worker, and miss multi-platform or off-app work. Saakshi is worker-owned.
- *Privacy?* Raw data never leaves the phone; only a signed summary is shared, with consent, and the consent is logged.
- *Is the LLM making credit decisions?* No. It only parses text and explains; the score is deterministic and auditable.
- *Isn't this Anchor (spoof detection)?* Spoof-checking is one guardrail; the product is income evidence and credit access.
