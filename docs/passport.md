# Income Passport: format, signing and verification (v1)

## 1. What it proves, and what it doesn't
- **Proves:** the summary was produced by a key held in the secure hardware of one phone, inside the genuine Saakshi app (when attestation is checked; "genuine" means the same package and signing certificate as the lender's copy, §5), and hasn't been changed since.
- **Doesn't prove on its own:** that the rider didn't game the sensors. That's why the integrity counts and the `unwitnessedWeeks` field are printed for the lender to weigh.
- Without the attestation chain (QR-only scan), the verifier can confirm only that the data wasn't altered and that it matches a key; it says so with a yellow badge: *"Key not yet verified: scan the full passport file once"*.
- **Known limit: revocation is not checked offline.** Google's attestation status list needs the network and the verifier (Lender role) is offline, so a revoked attestation key or intermediate still passes. A lender who needs this must check the chain against the status list separately.

## 2. Payload (canonical JSON)

```json
{
  "v": 1,
  "id": "PSP-7Q2K9M",
  "subject": "base64url_nopad(SHA-256(SPKI DER)).take(16)",
  "issuedAt": 1797483600000,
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
  "integrity": { "mockFixes": 0, "teleports": 1, "motionMismatchMin": 14 },
  "demo": false,
  "app": { "pkg": "in.saakshi.rider", "ver": "0.2.0" }
}
```
- All numbers are integers. Dates in `period` are `yyyy-MM-dd` in IST, both inclusive (`scoring.md`). The example is issued Thu 2026-12-17 10:30 IST.
- `subject` = base64url_nopad(SHA-256(SPKI DER bytes)).take(16).
- `app.pkg` is the applicationId (`in.saakshi.rider`), not the Kotlin package.
- `id`: 6 random characters from base32 (Crockford), for humans to quote.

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
- Expect roughly 450–700 characters → QR version ~15–20 at error correction M. Show it large, at full screen brightness.
- If it's longer than 1,200 characters, drop to error correction L. If it's still longer, show the file-share option only.

### 4.2 File (full) `.saakshi`
```json
{ "p": <payload>, "s": "<sig>", "k": "<pub>", "chain": ["<b64url cert0 DER>", "<cert1>", "..."] }
```
Shared through the Android share sheet (Nearby Share, WhatsApp, email) as `application/vnd.saakshi+json`.

## 5. Verification algorithm (Lender role, `rider/lender` + `shared/verify`)
0. Input: camera scan, **Open file** (`ACTION_OPEN_DOCUMENT`; `.saakshi` or `.txt`) or paste. VIEW and SEND intent filters for `application/vnd.saakshi+json`, `application/json`, `application/octet-stream` and `text/plain`. A passport shared to the app while in the Rider role opens a dialog offering to switch to Lender (screen lock required). Input starting with `SAAKSHI1.` is the QR form; otherwise it is the file JSON.
1. QR: strip `SAAKSHI1.`, base64url-decode, inflate, parse the JSON. File: parse the JSON. Numbers parse as `Long`; reject `.`, `e` and values beyond ±2^53. Any failure → **INVALID (unreadable)**.
2. Check `p.v == 1`, the required fields are present and there are no unknown fields (v1) → else **INVALID (unsupported)**.
3. Base64url-decode `k`. Canonicalise the parsed `p` tree as received and verify `s` with `k` using `SHA256withECDSA`. A failure → **INVALID (tampered or wrong key)**.
4. Check `subject == base64url_nopad(SHA-256(decoded k)).take(16)` → else **INVALID**.
5. If `chain` is present (file):
   - The chain has at least two certificates. Verify each certificate is signed by the next one, and that the root's public key matches a pinned **Google hardware attestation root** (`shared/verify/roots/`). Pin every root on Google's published attestation root list.
   - Every non-leaf certificate must have basicConstraints `cA = true`, `keyCertSign` in keyUsage when keyUsage is present, no KeyDescription extension, and be within its validity dates at scan time. For the root these checks use the pinned copy (devices may carry an expired copy of a re-issued root with the same key). The leaf's dates are not checked (attestation leaves often carry odd dates). Any failure → **INVALID (chain)**.
   - Check that the leaf certificate's public key equals `k`.
   - Parse the leaf's **KeyDescription** extension (OID `1.3.6.1.4.1.11129.2.1.17`): `attestationSecurityLevel` and `keyMintSecurityLevel` are TEE or StrongBox; **RootOfTrust** (tag 704, from `teeEnforced`, else `softwareEnforced`) is present with `deviceLocked = true` and `verifiedBootState = Verified` → else **INVALID (boot state)**; `attestationApplicationId` contains this app's own package name (`in.saakshi.rider`) and a **signing certificate SHA-256** that is one of this install's own signing certs (read at runtime from PackageManager signing info, D41; no build-time pin); the attestation challenge matches the format above (the verifier can't know installId, so only check its length = 32 bytes).
   - Because rider and lender run the same app, its own cert is the rider's cert. Dev builds verify their own passports green. **Consequence:** a lender must install the genuine app (same signing cert as the rider's); a repackaged app trusts only its own re-signed passports. Lenders and riders each verify on their own phones; a check on the rider's own phone proves nothing about the rider and is for demos only.
   - All pass (VALID, attested now) → store `subject → verified` locally, so later QR-only scans of this subject show green. No other key is remembered. The Lender's **Forget trusted keys** clears this set.
   - Any failed check → red **INVALID** naming the failed check, and no subject caching.
6. Show:
   - **Green VALID** (signature OK and key attested now or earlier)
   - **Yellow SIGNATURE OK · KEY NOT VERIFIED** (signature OK, but this key has not yet been proven by a full `.saakshi` file on this phone); the summary is shown under an *"Unverified key"* label
   - **Red INVALID** + the reason
   - **DEMO DATA** watermark if `p.demo == true`, in every state
7. Render the summary: weekly income (₹), hours per week, days worked, band with a plain-language meaning, integrity counts, period, issue date, passport id.
8. Warn if `issuedAt` is older than 30 days: "Issued more than 30 days ago".
9. Add the check to **Recent checks** (§7).

## 6. Test vectors (`shared/test-vectors/`)
Generated once by a separate Gradle task from a committed test-only software EC key (not Keystore), committed as files:
- `valid.qr.txt`, `valid.saakshi`
- `tampered-amount.qr.txt` (change a digit in `p.summary`, re-canonicalise and re-encode, keeping `s` and `k`)
- `wrong-key.qr.txt` (`s` from key B, with `k` and `subject` from key A)
- `demo.qr.txt`
Verifier unit tests must return the expected state for each.

## 7. Lender check history
Every completed check, in any state, adds one row to the `checks` table of the app's encrypted database (`rider/lender/History.kt`). The Check tab lists them under **Recent checks**, newest first.
- **Stored:** check time, status (VALID, UNVERIFIED, INVALID), reason, passport `id` (cut to 64 characters), `weeklyIncomeMedianPaise`, and `demo`.
- **Not stored:** the QR text or file, the signature, the public key, `subject`, or any other payload field. An INVALID row has no income, because the figure could be forged.
- The newest 200 rows are kept. **Delete my data** (rider records) and **Forget trusted keys** leave them; Settings → **Clear check history** deletes them all.
- A failure to save the row is logged and does not change the verdict shown.
