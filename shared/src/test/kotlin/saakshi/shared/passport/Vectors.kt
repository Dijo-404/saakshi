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
}

private fun write(name: String, text: String) = File(Fixtures.dir, name).writeText(text + "\n")
