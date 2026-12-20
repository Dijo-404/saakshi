# Bank credit SMS cross-check

A payout notification says the platform *says* it paid. A bank credit SMS says the money *arrived*. When both agree, the
payout row on the Earnings tab gets a **Bank-matched** badge, and the passport's "why" card shows how many confirmed payouts
a bank SMS backs.

## No READ_SMS permission

Google Play restricts `READ_SMS` to default SMS apps, and reading a rider's whole inbox is more than we need. Instead the
rider chooses which SMS to give us:

- **Share**: long-press the SMS in the messages app → Share → Saakshi. The existing `text/plain` share filter receives it.
  In a role that can ride, a text that `BankSms.parse` accepts is recorded and the app opens the Earnings tab; any other
  text (a passport QR text starting `SAAKSHI1.`, a `.saakshi` file, anything else) goes to the lender flow exactly as
  before.
- **Paste**: Earnings tab → "Bank SMS cross-check" card → paste → Check SMS.

## What is stored

Only the parsed fields, in the `bank` Room table (SQLCipher, schema v6): amount in paise, the IST day, the last 4 account
digits the bank shows, a 16-hex SHA-256 prefix of the UPI/IMPS ref (or of the whole text when there is no ref, used only to
dedupe a credit shared twice), and `demo`. **The SMS text is never stored.** "Delete my data" clears the table. The table is
not in backups: the rider can share the SMS again.

## Parser (`shared/earnings/BankSms.kt`)

Accepts common Indian bank credit shapes: `Rs`/`Rs.`/`INR`/`₹` amounts with Indian commas and paise; `A/c XX1234`,
`a/c no. **1234`, `account XXXXXX1234`, `a/c ending 1234`; `UPI Ref`, `Ref no`, `IMPS Ref No.`, `UTR`, or a bare 9+ digit
UPI number; dates `dd-MM-yy`, `dd/MM/yyyy`, `dd-MMM-yyyy`, `17Dec26`. Balance clauses (`Avl Bal`, `Avbl Bal`,
`Available balance`, `Bal`) are removed before the amount is read, so the balance is never taken for the credit.

Rejected: no credit word (`credited`, `deposited`, `received`); any debit or noise word (`debited`, `withdrawn`, `spent`,
`sent`, `paid`, `purchase`, `OTP`, `loan`, `pre-approved`, `will be`); amounts outside 1 paisa to ₹50,000
(`RegexParser.MAX_PAISE`); text longer than 1,000 characters; text starting `SAAKSHI1.` or `{`.

A date that does not exist (31-02-26) or no date at all falls back to the day the SMS was shared.

Fictional test set: `samples/bank_sms.json` (6 credits, 6 rejects), checked by `BankSmsTest`.

## Matching (`shared/earnings/BankMatch.kt`)

- **Amount**: equal to the paisa. No tolerance: the platform's payout notice and the bank credit carry the same figure, and
  any tolerance would let a different credit back a payout.
- **Window**: the credit's IST day is the payout's IST day or up to **3 days later** (NEFT/IMPS settle T+0 to T+3). A credit
  dated before the payout never matches.
- **One to one**: each credit backs at most one payout and each payout at most one credit. Deductions never match and are left out of the "N of M" count. A demo credit only backs a demo payout, and a real credit only a real payout.
- **Order**: credits in time order, each to the earliest open payout whose window contains it. All windows have the same
  length, so this greedy choice matches as many as possible.

## What it changes, and what it does not

The match is local evidence for the rider and the "why" card. It does **not** change the signed passport payload or any
test vector: adding a field would be a new payload version, and a lender cannot check a bank SMS anyway. The LLM is not
involved.

## Demo

Tester role → Settings → Payout Sim → **Send sample bank SMS** records a fictional ₹1,240.50 credit dated today
(`demo = true`). After n01 is sent and confirmed, its Earnings row shows **Bank-matched**.
