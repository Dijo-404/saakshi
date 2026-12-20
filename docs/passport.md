# Income Passport: format, signing and verification (v2)

## 1. What it proves, and what it doesn't
- **Proves:** the summary was produced by a key held in the secure hardware of one phone, inside the genuine Saakshi app (when attestation is checked; "genuine" means the same package and signing certificate as the lender's copy, §5), and hasn't been changed since.
- **Doesn't prove on its own:** that the rider didn't game the sensors. That's why the integrity counts and the `unwitnessedWeeks` field are printed for the lender to weigh.
- Without the attestation chain (QR-only scan), the verifier can confirm only that the data wasn't altered and that it matches a key; it says so with a yellow badge: *"Key not yet verified: scan the full passport file once"*.
- **Known limit: revocation is not checked offline.** Google's attestation status list needs the network and the verifier (Lender role) is offline, so a revoked attestation key or intermediate still passes. A lender who needs this must check the chain against the status list separately.

## 2. Payload (canonical JSON)

New passports are v2 (D47–D49). v1 passports are still verified exactly as before (§2.2).

```json
{
  "v": 2,
  "id": "PSP-7Q2K9M",
  "subject": "base64url_nopad(SHA-256(SPKI DER)).take(16)",
  "issuedAt": 1797483600000,
  "expiresAt": 1800075600000,
  "disclosure": "FULL",
  "period": { "from": "2026-09-21", "to": "2026-12-17" },
  "summary": {
    "weeksCovered": 12,
    "weeklyIncomeMedianPaise": 540000,
    "weeklyActiveMinMedian": 3120,
    "daysWorkedTotal": 74,
    "earningsPerActiveHourPaise": 10384,
    "cvPermille": 312,
    "stabilityBand": "B",
    "unwitnessedWeeks": 0
  },
  "expenses": {
    "fuelPaisePerKm": 350,
    "weeklyDistanceMedianM": 52000,
    "weeklyFuelMedianPaise": 18200,
    "weeklyNetMedianPaise": 521800
  },
  "integrity": { "mockFixes": 0, "teleports": 1, "motionMismatchMin": 14 },
  "demo": false,
  "app": { "pkg": "in.saakshi.rider", "ver": "0.2.0" }
}
```
- `expiresAt` = `issuedAt` + 7, 30 (default) or 90 days × 86 400 000 ms; the rider picks it on the Passport tab before generating. The verifier accepts only those three validities, so a modified app cannot sign a passport that stays good for years.
- `disclosure` is `FULL` or `BAND` (the rider's "Show an income range instead of exact figures" switch).
- **BAND** replaces the exact income figures. The summary has no `weeklyIncomeMedianPaise` and no `earningsPerActiveHourPaise`, and carries `"weeklyIncomeBandPaise": {"min": 500000, "max": 600000}` instead. In `expenses`, `weeklyNetMedianPaise` is replaced by `weeklyNetBandPaise`. Bands come from one fixed table (`shared/passport/Disclosure.kt`), in rupees a week, min inclusive, max exclusive: below 2,000 (no `min`), 2,000–3,000, 3,000–4,000, 4,000–5,000, 5,000–6,000, 6,000–8,000, 8,000–10,000, 10,000–15,000, 15,000 and above (no `max`). A negative median falls in the lowest band. The verifier accepts only bands from this table. `weeklyFuelMedianPaise` stays: it equals the fuel of the median distance (`scoring.md`), so it reveals nothing the rate and distance don't, and it is an expense, not income.
- **`expenses`** is present only when the rider has set a fuel cost per km (Settings). Its rules are in `scoring.md`. With no rate there is no `expenses` field.
- **`restored`** (optional, D53): `{"weeks": 2, "from": ["Ab3dEf6hIj9kLm0n"]}`, present only when at least one week of the period has a counted segment or payout restored from a backup signed by another key. `weeks` is that number (1–13); `from` lists the subjects of those backup keys, sorted, without repeats, at most 4, never the passport's own `subject`. With no restored week there is no `restored` field. Rules in `scoring.md` → Restored weeks.
- Fields are omitted, never `null`.
- All numbers are integers. Dates in `period` are `yyyy-MM-dd` in IST, both inclusive (`scoring.md`). The example is issued Thu 2026-12-17 10:30 IST.
- `subject` = base64url_nopad(SHA-256(SPKI DER bytes)).take(16).
- `app.pkg` is the applicationId (`in.saakshi.rider`), not the Kotlin package.
- `id`: 6 random characters from base32 (Crockford), for humans to quote.

### 2.2 v1 (still verified)
A v1 payload has `"v": 1` and exactly these fields: `v`, `id`, `subject`, `issuedAt`, `period`, `summary` (with `weeklyIncomeMedianPaise` and `earningsPerActiveHourPaise`, no band), `integrity`, `demo`, `app`. It has no `expiresAt`, `disclosure`, `expenses` or `restored`, never expires, and gets the "Issued more than 30 days ago" warning instead. The v1 test vectors are kept byte for byte.

**Canonicalisation (must match on both sides; put it in `shared`):**
UTF-8; object keys sorted lexicographically by Unicode code point at every level; no whitespace; integers in plain decimal; no floats, no nulls (omit the field instead). Strings follow RFC 8785: escape only `"`, `\` and U+0000–U+001F (`\b \f \n \r \t`, else `\u00xx` in lowercase hex); everything else is raw UTF-8.

## 3. Signature
- Key: EC P-256 in Android Keystore (`android.md` §6).
- `sig = ECDSA_SHA256(canonical(payload))`, DER-encoded, then base64url without padding.
- `pub = base64url(SubjectPublicKeyInfo DER)`.
- Every base64 in this spec, `chain` included, is RFC 4648 §5 base64url without padding. Decoders accept padding.
- **Attestation challenge** at key generation: `SHA-256("saakshi-v1" || installId)`, where installId is a random 16 bytes stored on first launch.

## 4. Encodings

### 4.1 QR (compact)
```
SAAKSHI1.<b64url(deflate(canonical(envelope)))>
envelope = { "p": <payload>, "s": "<sig>", "k": "<pub>" }
```
- `deflate` = zlib format (`java.util.zip.Deflater` default).
- Expect roughly 700–820 characters (v2 test vectors are about 810) → QR version ~15–20 at error correction M. A unit test keeps the largest v2 payload under 1,200. Show it large, at full screen brightness.
- If it's longer than 1,200 characters, drop to error correction L. If it's still longer, show the file-share option only.

### 4.2 File (full) `.saakshi`
```json
{ "p": <payload>, "s": "<sig>", "k": "<pub>", "chain": ["<b64url cert0 DER>", "<cert1>", "..."] }
```
Shared through the Android share sheet (Nearby Share, WhatsApp, email) as `application/vnd.saakshi+json`.

### 4.3 Issuing: one seal, both forms

`rider/passport/Issuer.kt` scores, checks the gate, then seals once; the QR and the file carry the same `p`, `s` and `k`.

```mermaid
sequenceDiagram
    participant I as Issuer (rider)
    participant S as Scoring + Gate (shared)
    participant P as Passport (shared)
    participant K as KeySigner (Android Keystore)
    participant C as Codec (shared)
    I->>S: score(segments, payouts, integrity, asOf, fuel rate, own subject)
    S-->>I: Score, refusal reasons
    alt any refusal
        I-->>I: Refused(reasons), nothing signed
    else gate passes
        I->>P: payload(score, subject, id, issuedAt, validity, FULL or BAND)
        P->>P: canonical JSON of p
        P->>K: sign(canonical bytes)
        K-->>P: DER ECDSA signature, public key, attestation chain
        P-->>I: envelope {p, s, k, chain}
        I->>C: qr(envelope)
        C-->>I: "SAAKSHI1." + b64url(deflate(canonical {p, s, k}))
        I->>C: file(envelope)
        C-->>I: canonical {p, s, k, chain} (.saakshi)
        I->>I: store PassportRow(id, issuedAt, demo, qr, file)
    end
```

### 4.4 JSON export for lender systems (D55)
`saakshi-<id>.json`, canonical JSON, shared as `application/json`:
```json
{ "schema": "saakshi.income-summary/1", "passport": <the exact .saakshi object>, "weeks": [{ "weekStart": "2026-12-07", "earningsPaise": 540000, "activeMin": 600, "daysWorked": 3, "distanceM": 52000, "demo": false }], "note": "Only the passport is signed; weeks are an unsigned breakdown from the same records." }
```
Verify `passport` as a `.saakshi` file (§5); `weeks` is not signed. The app's own Check tab does not open this file (its top-level fields are not an envelope); it is for a lender's own systems, which take out `passport` and verify it. A BAND passport has no `weeks`, and its `note` reads "Only the passport is signed; weekly figures are left out because the rider chose to show a range."

## 5. Verification algorithm (Lender role, `rider/lender` + `shared/passport/Verifier.kt`)
0. Input: camera scan, **Open file** (`ACTION_OPEN_DOCUMENT`; `.saakshi` or `.txt`) or paste. VIEW and SEND intent filters for `application/vnd.saakshi+json`, `application/json`, `application/octet-stream` and `text/plain`. A passport shared to the app while in the Rider role opens a dialog offering to switch to Lender (screen lock required). Input starting with `SAAKSHI1.` is the QR form; otherwise it is the file JSON.
1. QR: strip `SAAKSHI1.`, base64url-decode, inflate, parse the JSON. File: parse the JSON. Numbers parse as `Long`; reject `.`, `e` and values beyond ±2^53. Any failure → **INVALID (unreadable)**.
2. Check `p.v` is 1 or 2, and that `p` has exactly that version's field set (§2, §2.2): required fields present, no unknown fields at any level, FULL and BAND fields not mixed, bands from the table, `expiresAt` − `issuedAt` exactly 7, 30 or 90 days, `fuelPaisePerKm` from 1 to 10,000, and `restored` (v2 only) with `weeks` 1–13 and `from` 1–4 sorted, distinct 16-character subjects other than `subject` → else **INVALID (unsupported)**.
3. Base64url-decode `k`. Canonicalise the parsed `p` tree as received and verify `s` with `k` using `SHA256withECDSA`. A failure → **INVALID (tampered or wrong key)**.
4. Check `subject == base64url_nopad(SHA-256(decoded k)).take(16)` → else **INVALID**.
5. If `chain` is present (file):
   - The chain has at least two certificates. Verify each certificate is signed by the next one, and that the root's public key matches a pinned **Google hardware attestation root** (`shared/src/main/resources/passport/roots/google.pem`). Pin every root on Google's published attestation root list.
   - Every non-leaf certificate must have basicConstraints `cA = true`, `keyCertSign` in keyUsage when keyUsage is present, no KeyDescription extension, and be within its validity dates at the scan time. `issuedAt` is the signer's word, so it is used only as a fallback: if the chain fails at the scan solely because a certificate's dates have passed, and the passport is v2, not expired at the scan (`scan ≤ expiresAt`, so `issuedAt` is at most 90 days back) and not issued in the future (`issuedAt ≤ scan`), the dates are judged again at `issuedAt`, so a short-lived intermediate expiring after issue does not turn a still-valid passport red. Such a pass is VALID but not "attested now". v1 passports (no expiry) are always judged at the scan time. For the root these checks use the pinned copy (devices may carry an expired copy of a re-issued root with the same key). The leaf's dates are not checked (attestation leaves often carry odd dates). Any failure → **INVALID (chain)**.
   - Check that the leaf certificate's public key equals `k`.
   - Parse the leaf's **KeyDescription** extension (OID `1.3.6.1.4.1.11129.2.1.17`): `attestationSecurityLevel` and `keyMintSecurityLevel` are TEE or StrongBox; **RootOfTrust** (tag 704, from `teeEnforced`, else `softwareEnforced`) is present with `deviceLocked = true` and `verifiedBootState = Verified` → else **INVALID (boot state)**; `attestationApplicationId` contains this app's own package name (`in.saakshi.rider`) and a **signing certificate SHA-256** that is one of this install's own signing certs (read at runtime from PackageManager signing info, D41; no build-time pin); the attestation challenge matches the format above (the verifier can't know installId, so only check its length = 32 bytes).
   - Because rider and lender run the same app, its own cert is the rider's cert. Dev builds verify their own passports green. **Consequence:** a lender must install the genuine app (same signing cert as the rider's); a repackaged app trusts only its own re-signed passports. Lenders and riders each verify on their own phones; a check on the rider's own phone proves nothing about the rider and is for demos only.
   - All pass at the scan time (VALID, attested now; `Verdict.provesKey`) → store `subject → verified` locally, so later QR-only scans of this subject show green. No other key is remembered. The Lender's **Forget trusted keys** clears this set.
   - Any failed check → red **INVALID** naming the failed check, and no subject caching.
5a. **Issued in the future** (v1 and v2), once steps 1–5 pass: if `issuedAt` is more than 1 day after the scan time → **INVALID (future)**, "The passport says it was issued after today". `issuedAt` comes from the rider's offline clock; without this, a clock set 60 days ahead would give a 90-day passport 150 days of validity. The 1 day allows for clock drift and time zones.
6. **Expiry (v2)**, only once steps 1–5 pass: if the scan time is after `expiresAt`, the status is **EXPIRED** whatever the key state; INVALID always wins over EXPIRED. The verdict's reason keeps the key state (`NOT_ATTESTED` or `CERT_NOT_PINNED`, none when proven), and the result and PDF add that key line under the expiry banner. An EXPIRED verdict never stores `subject → verified`, even when its chain passed, so an expired file cannot turn later QR-only scans of that key green.
7. Show:
   - **Green VALID** (signature OK and key attested now or earlier)
   - **Yellow SIGNATURE OK · KEY NOT VERIFIED** (signature OK, but this key has not yet been proven by a full `.saakshi` file on this phone); the summary is shown under an *"Unverified key"* label
   - **Orange EXPIRED**: "Passport expired on <date>: ask the rider for a new one". The summary is still shown, since the signature is good
   - **Red INVALID** + the reason
   - **DEMO DATA** watermark if `p.demo == true`, in every state
8. Render the summary: weekly income (₹, or the range with "The rider chose to show a range"), with `restored` the line "Includes N weeks restored from a backup made with another key", hours per week, days worked, band with a plain-language meaning, and with `expenses` "Fuel a week (rider's estimate at ₹X/km)", distance a week and net weekly income (or its range); integrity counts, period, issue date, **Valid until** (v2), passport id.
9. v1 only: warn if `issuedAt` is older than 30 days: "Issued more than 30 days ago".
10. Add the check to **Recent checks** (§7), unless the input was unreadable.

The order in `Verifier.verify` (the code returns at the first failure, so INVALID always wins over EXPIRED):

```mermaid
flowchart TD
    IN["Input: scan, Open file or paste"] --> PFX{"starts with SAAKSHI1.?"}
    PFX -- yes --> QR["strip prefix, base64url-decode, inflate"]
    PFX -- no --> FILE["file JSON"]
    QR --> PARSE{"parses as an envelope {p, s, k, chain?}"}
    FILE --> PARSE
    PARSE -- no --> UNR["INVALID: unreadable"]
    PARSE -- yes --> VER{"p.v is 1 or 2 and p matches that version's strict field set?"}
    VER -- no --> UNS["INVALID: unsupported"]
    VER -- yes --> SIG{"ECDSA signature over canonical p verifies with k?"}
    SIG -- no --> TAM["INVALID: tampered or wrong key"]
    SIG -- yes --> SUB{"subject = SHA-256(k), first 16 base64url chars?"}
    SUB -- no --> SBJ["INVALID: subject"]
    SUB -- yes --> CH{"chain present? (file)"}
    CH -- yes --> ATT{"chain to a pinned Google root, dates at the scan (v2 unexpired: fallback to issuedAt), leaf key = k, TEE or StrongBox, locked verified boot, 32-byte challenge, this package and signing cert?"}
    ATT -- no --> CHX["INVALID: chain, key mismatch, security level, boot state, challenge or app"]
    ATT -- yes --> FUT
    CH -- no --> FUT{"issuedAt more than 1 day after the scan?"}
    FUT -- yes --> FTR["INVALID: future"]
    FUT -- no --> KEY{"key state"}
    KEY -- "chain passed and own signing certs readable" --> PROVEN["proven now"]
    KEY -- "chain passed but own certs unreadable" --> CNP["CERT_NOT_PINNED"]
    KEY -- "no chain, subject in trusted set" --> PROVEN2["proven earlier"]
    KEY -- "no chain, subject unknown" --> NA["NOT_ATTESTED"]
    PROVEN --> EXP{"v2 and scan after expiresAt?"}
    PROVEN2 --> EXP
    CNP --> EXP
    NA --> EXP
    EXP -- yes --> EXPIRED["EXPIRED (orange), reason keeps the key state"]
    EXP -- "no, key proven" --> VALID["VALID (green)"]
    EXP -- "no, key not proven" --> UNV["SIGNATURE OK, KEY NOT VERIFIED (yellow)"]
    VALID -- "if proven now" --> CACHE["remember subject as verified"]
    EXPIRED -- "if proven now" --> CACHE
```

Only a verdict that is VALID or EXPIRED *and* proven now (attested by the chain in this check) adds the subject to the trusted set (`rider/lender/Check.kt`). Every verdict except INVALID (unreadable) adds a Recent checks row (§7). The v1 "issued more than 30 days ago" warning (step 9) and the DEMO watermark are shown on top of whichever state results.

## 6. Test vectors (`shared/test-vectors/`)
Generated once by a separate Gradle task from a committed test-only software EC key (not Keystore), committed as files:
- `valid.qr.txt`, `valid.saakshi`, `attested.saakshi` (v1 with a chain from the test key)
- `tampered-amount.qr.txt` (change a digit in `p.summary`, re-canonicalise and re-encode, keeping `s` and `k`)
- `wrong-key.qr.txt` (`s` from key B, with `k` and `subject` from key A)
- `demo.qr.txt`
- v2: `valid-v2.qr.txt`, `valid-v2.saakshi`, `attested-v2.saakshi` (FULL, with `expenses`, 30 days), `expired-v2.qr.txt` (7 days, issued 30 days before the others, so it reads EXPIRED on any clock after 24 Nov 2026), `band-v2.qr.txt` (BAND, demo), `tampered-v2.qr.txt` (`expiresAt` stretched from 30 to 90 days, old signature), `unknown-field-v2.qr.txt` (an extra field, correctly signed), `restored-v2.qr.txt` (FULL, `restored` with 2 weeks from key B's subject)

Verifier unit tests must return the expected state for each, with a fixed scan time for expiry. `valid-v2.qr.txt` scanned more than 1 day before its `issuedAt` must be INVALID (future); exactly 1 day before is still VALID. ECDSA signatures are randomised, so the generator (`./gradlew :shared:vectors`) only writes files that are missing: delete a vector to regenerate it.

## 7. Lender check history
Every completed check, in any state, adds one row to the `checks` table of the app's encrypted database (`rider/lender/History.kt`). The exception is input that is not a passport at all (INVALID, unreadable: a wrong file or a picking mistake), which is not logged. The Check tab lists them under **Recent checks**, newest first.
- **Stored:** check time, status (VALID, UNVERIFIED, EXPIRED, INVALID), reason, passport `id` (cut to 64 characters), `weeklyIncomeMedianPaise` (absent for a BAND passport), `demo`, and `restored.weeks` (0 when absent or INVALID; the list shows "Includes N weeks restored…"). An EXPIRED row may keep the income, because its signature is good.
- **Not stored:** the QR text or file, the signature, the public key, `subject`, or any other payload field. An INVALID row has no income, because the figure could be forged.
- The newest 200 rows are kept. **Delete my data** (rider records) and **Forget trusted keys** leave them; Settings → **Clear check history** deletes them all.
- A failure to save the row is logged and does not change the verdict shown.

## 8. Rider to lender, end to end

```mermaid
sequenceDiagram
    actor R as Rider
    participant RA as Saakshi (Rider role, rider's phone)
    participant LA as Saakshi (Lender role, lender's phone)
    actor L as Lender
    R->>RA: Passport tab: pick validity (7, 30, 90 days), FULL or range, Generate
    RA->>RA: score, gate, sign with the Keystore key (section 4.3)
    alt first time this lender sees this rider's key
        R->>LA: share the .saakshi file (share sheet, Nearby Share)
        LA->>LA: verify with the attestation chain
        LA->>LA: remember subject as verified
        LA-->>L: VALID (green)
    end
    R->>LA: show the QR
    L->>LA: scan
    LA->>LA: verify signature, subject, future, expiry
    alt subject already verified on this phone
        LA-->>L: VALID (green)
    else key never proven here
        LA-->>L: SIGNATURE OK, KEY NOT VERIFIED (yellow)
    end
    LA-->>L: income, hours, band, integrity, loan guide (VALID or UNVERIFIED only)
    LA->>LA: add a Recent checks row
    RA->>RA: consent log: SHOWN_QR, SHARED_FILE (or SHARED_JSON for the JSON export)
```

Nothing goes over a network: the QR goes by camera, the file through whatever the rider picks in the share sheet.

