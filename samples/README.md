# Payout samples and parser contract

`notifications.json` holds 30 synthetic notifications (fictional platform names) with the expected parse. They cover English, Tamil and Hindi, payouts, incentives, tips, deductions, and **traps that must parse as NONE**: offers, targets, cash-to-deposit, loan ads and summaries. Payout Sim sends these; the parser tests use them.

## Output schema (what both the regex path and the LLM path return)
```json
{ "kind": "PAYOUT | INCENTIVE | TIP | DEDUCTION | NONE", "amountPaise": 0 }
```
- `amountPaise` is an integer (₹52.5 → 5250). It is 0 when `kind` is NONE.
- Anything else → reject and treat as NONE.

## Regex fast path (`shared/earnings/RegexParser.kt`)
1. Normalise: NFKC; Devanagari and Tamil digits → ASCII; remove commas inside numbers.
2. Amount pattern: `(?:₹|rs\.?|inr|rupees?)\s*(\d+(?:\.\d{1,2})?)` or `(\d+(?:\.\d{1,2})?)\s*(?:rupees?|/-)` (case-insensitive).
3. Kind keywords (en/hi/ta lists in `shared/earnings/keywords.json`):
   - DEDUCTION: deducted, penalty, fee, reversed, कटौती, கழிக்கப்பட்ட
   - TIP: tip, टिप
   - INCENTIVE: bonus, incentive, allowance, बोनस, प्रोत्साहन, ஊக்கத்தொகை
   - PAYOUT: credited, earned, earning, payout, settlement, received, जमा, வரவு
   - NONE traps: "to earn", "up to", "only N more", "apply", "accept", "to be deposited", "per order till"
4. **Confident** = exactly one amount + exactly one kind group + no trap phrase. Otherwise → LLM.

## LLM prompt (LiteRT-LM, temperature 0, max 40 output tokens)
```
You extract money events from delivery-app notifications.
Return ONLY JSON: {"kind":"PAYOUT|INCENTIVE|TIP|DEDUCTION|NONE","amountPaise":<integer>}
Rules:
- PAYOUT: money the rider earned or received for work.
- INCENTIVE: bonus, incentive or allowance already given.
- TIP: tip from a customer.
- DEDUCTION: money taken away (fee, penalty, reversal, deduction).
- NONE: offers, targets, future or possible money, ads, summaries, cash the rider must hand over.
- amountPaise = rupees × 100 as an integer. NONE → 0.
Notification title: {title}
Notification text: {text}
JSON:
```
Validate the reply with the schema. On failure, retry once; then fall back to NONE and leave it for the rider to add manually.

## Accuracy target
≥ 95% exact match (kind and amount) across all 30, with 100% of the NONE traps correct. Report the regex coverage and the LLM latency in `ml/REPORT.md`.
