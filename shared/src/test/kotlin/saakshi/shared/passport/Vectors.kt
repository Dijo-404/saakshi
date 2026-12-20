package saakshi.shared.passport

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

fun main() {
    val a = Fixtures.keyA
    val b = Fixtures.keyB
    val root = Certs.cert(b.public, b.private, "Saakshi Test Root", Certs.ca())
    val leaf = Certs.cert(a.public, b.private, "Saakshi Test Leaf", listOf(Certs.attestation(Certs.keyDescription())))
    val signer = SoftSigner(a, listOf(leaf, root))

    val valid = Passport.seal(Fixtures.payload(), signer, withChain = false)
    write("valid.qr.txt", Codec.qr(valid))
    write("valid.saakshi", Codec.file(valid))
    write("attested.saakshi", Codec.file(Passport.seal(Fixtures.payload(), signer, withChain = true)))
    write("demo.qr.txt", Codec.qr(Passport.seal(Fixtures.payload(demo = true), signer, withChain = false)))

    val summary = valid.p.getValue("summary").jsonObject
    val tampered = JsonObject(valid.p + ("summary" to JsonObject(summary + ("weeklyIncomeMedianPaise" to JsonPrimitive(940000)))))
    write("tampered-amount.qr.txt", Codec.qr(valid.copy(p = tampered)))

    val wrongSig = Fixtures.sign(b.private, Canonical.encode(valid.p).toByteArray())
    write("wrong-key.qr.txt", Codec.qr(valid.copy(s = B64.enc(wrongSig))))

    val v2 = Passport.seal(Fixtures.payloadV2(), signer, withChain = false)
    write("valid-v2.qr.txt", Codec.qr(v2))
    write("valid-v2.saakshi", Codec.file(v2))
    write("attested-v2.saakshi", Codec.file(Passport.seal(Fixtures.payloadV2(), signer, withChain = true)))
    write("expired-v2.qr.txt", Codec.qr(Passport.seal(Fixtures.payloadV2(days = 7, issuedAt = Fixtures.OLD_ISSUED_AT), signer, withChain = false)))
    write("band-v2.qr.txt", Codec.qr(Passport.seal(Fixtures.payloadV2(Disclosure.BAND, demo = true), signer, withChain = false)))
    // A 30-day passport stretched to 90 days: a well-formed v2 field set, so only the signature catches it.
    val extended = JsonObject(v2.p + ("expiresAt" to JsonPrimitive(Fixtures.ISSUED_AT + 90 * Passport.DAY_MS)))
    write("tampered-v2.qr.txt", Codec.qr(v2.copy(p = extended)))
    write("restored-v2.qr.txt", Codec.qr(Passport.seal(Fixtures.payloadV2(restored = Fixtures.restored), signer, withChain = false)))
    val extra = JsonObject(v2.p + ("extra" to JsonPrimitive(1)))
    write("unknown-field-v2.qr.txt", Codec.qr(Envelope(extra, B64.enc(Fixtures.sign(a.private, Canonical.encode(extra).toByteArray())), v2.k)))
}

// ECDSA signatures are randomised, so a committed vector is never rewritten: delete a file to regenerate it.
private fun write(name: String, text: String) {
    val file = File(Fixtures.dir, name)
    if (!file.exists()) file.writeText(text + "\n")
}
