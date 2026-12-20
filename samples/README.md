# Payout samples and parser contract

`notifications.json` holds 30 synthetic notifications (fictional platform names) with the expected parse. They cover English, Tamil and Hindi, payouts, incentives, tips, deductions, and **traps that must parse as NONE**: offers, targets, cash-to-deposit, loan ads and summaries. The in-app Payout Sim (Tester role; bundled in `dev` and `demo`) sends these; the parser tests use them.

`notifications_more.json` holds 30 more (fictional platforms) for gig work beyond delivery: rides, logistics, home services, care and domestic work, online freelance, in English, Hindi, Hinglish and Tamil. All 30 must parse on the regex path alone (`RegexParserTest.moreGigTypes`). See `docs/gig-types.md`.

## Output schema (what both the regex path and the LLM path return)
```json
{ "kind": "PAYOUT | INCENTIVE | TIP | DEDUCTION | NONE", "amountPaise": 0 }
```
- `amountPaise` is an integer (₹52.5 → 5250): whole × 100 + the fraction padded to 2 digits.
- Valid: NONE ⇔ `amountPaise` 0; otherwise 0 < `amountPaise` ≤ 5,000,000. Anything else → reject and treat as NONE.

## Regex fast path (`shared/earnings/RegexParser.kt`)
1. Input = `NFKC(title) + "\n" + NFKC(text)`; Devanagari and Tamil digits → ASCII; remove commas inside numbers.
2. Amount pattern: `(?:₹|rs\.?|inr|rupees?)\s*(\d+(?:\.\d{1,2})?)` or `(\d+(?:\.\d{1,2})?)\s*(?:rupees?|/-)` (case-insensitive). Amounts are counted as distinct values.
3. English keywords and the `rs`/`inr` prefix match with letter boundaries `(?<!\p{L})…(?!\p{L})`, so list inflections. Hindi and Tamil keywords match as substrings. Lists in `shared/src/main/resources/earnings/keywords.json`:
   - DEDUCTION: deduct, deducted, deduction, penalty, fee, fees, reversed, reversal, कटौती, கழிக்கப்பட்ட
   - TIP: tip, tips, tipped, टिप
   - INCENTIVE: bonus, incentive, incentives, allowance, reimbursed, reimbursement, बोनस, प्रोत्साहन, ஊக்கத்தொகை
   - PAYOUT: credit, credited, earn, earned, earning, earnings, payout, settlement, received, fare, fares, transferred, released, jama, bhugtan, जमा, मिले, भुगतान, வரவு
   - NONE traps: "to earn", "up to", regex `only \d+ more`, "apply", "accept", "to be deposited", "per order till", "summary", "today:", "total", "जमा करें", "जमा करना", "செலுத்த வேண்டும்", "jama karein", "jama karna", "मिलेंगे", "भुगतान करें". (No bare "orders", "तक" or Tamil "target" trap: they break n03 and n18.)
4. When several kind groups match, the most specific wins: DEDUCTION > TIP > INCENTIVE > PAYOUT.
5. No amount → NONE, without the LLM. A trap → NONE, without the LLM (not confident, so nothing is stored). **Confident** = exactly one distinct amount + at least one kind group + no trap. Otherwise → LLM.

## Flow in the app (`rider/earnings/PayoutListener.kt`)

```mermaid
flowchart TD
    N["Notification posted"] --> SRC{"source in the allowlist? (own notifications only with saakshi.sim in TOOLS builds)"}
    SRC -- no --> DROP["ignored"]
    SRC -- yes --> RX["RegexParser.parse(title, text)"]
    RX -- "no amount" --> NONE["NONE: nothing stored"]
    RX -- "confident: one amount, a kind, no trap" --> VAL
    RX -- "trap: a NONE keyword (offer, target, summary)" --> TRAP["NONE: nothing stored, LLM not asked"]
    RX -- "unsure: several amounts or no kind" --> LLM{"LLM model installed?"}
    LLM -- no --> DROP2["nothing stored (the rider can add it manually)"]
    LLM -- yes --> ASK["LiteRT-LM with the prompt below"]
    ASK --> ACC["acceptLlm: JSON parses, kind known, amount equals one found in the text"]
    ACC -- "fails, or NONE" --> NONE
    ACC -- "passes, then merge() (rules below)" --> VAL{"0 < paise <= 5,000,000?"}
    VAL -- no --> NONE
    VAL -- yes --> PEND["pending payout (Payout Sim source: demo = true); the rider confirms or rejects"]
```

## LLM prompt (LiteRT-LM, temperature 0, max 40 output tokens)
```
You extract money events from delivery-app notifications.
Return ONLY JSON: {"kind":"PAYOUT|INCENTIVE|TIP|DEDUCTION|NONE","amount":"<amount as written>"}
Rules:
- PAYOUT: money the rider earned or received for work.
- INCENTIVE: bonus, incentive or allowance already given.
- TIP: tip from a customer.
- DEDUCTION: money taken away (fee, penalty, reversal, deduction).
- NONE: offers, targets, future or possible money, ads, summaries, cash the rider must hand over.
- amount = the rupee amount exactly as written in the text (digits and an optional decimal point). NONE → "0".
Notification title: {title}
Notification text: {text}
JSON:
```
Kotlin converts `amount` to paise and accepts the reply only if it equals one of the amounts found in the text and passes validation. Otherwise → NONE, with no retry (temperature 0 would repeat it); the rider can add it manually.

## Merge rule (`shared/earnings/Merge.kt`; the listener and Parser eval both use it)
1. Regex confident, or a trap → the regex result.
2. LLM missing, rejected above, NONE, or amount outside 1..5,000,000 paise → the regex guess (not confident: nothing is stored).
3. Regex guess and LLM agree on kind and amount → that result.
4. They disagree → the LLM result only if its amount is one the amount pattern finds in the text and the regex guess's is not; otherwise the regex guess. Neither side's values are changed.

Only a confident result becomes an entry, and every entry stays pending until the rider confirms it.

## Accuracy target
≥ 95% exact match (kind and amount) across all 30, with 100% of the NONE traps correct. Regex-only (no LLM; anything not confident → NONE) must also reach ≥ 95% (29/30; only n07 needs the LLM). Report the regex coverage and the LLM latency in `ml/REPORT.md`.

## Held-out set
`heldout.json` holds 45 more synthetic notifications written after the regex, in phrasings it was not built for. It is **never** used to tune `RegexParser` or `keywords.json`; `docs/baseline.md` reports the parser on it (73% exact regex-only, vs 97% on the 30 above).

## Statement sample
`statement.pdf` is a synthetic bank statement (fictional bank and platforms) written by `statement.py` (`ml/.venv/bin/python samples/statement.py`). `PdfTest` expects 14 platform entries from it.
