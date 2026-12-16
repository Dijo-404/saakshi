package saakshi.shared.passport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CodecTest {
    private val signer = SoftSigner(Fixtures.keyA, listOf(byteArrayOf(1, 2), byteArrayOf(3)))

    @Test
    fun qrRoundTrip() {
        val envelope = Passport.seal(Fixtures.payload(), signer, withChain = false)
        val qr = Codec.qr(envelope)
        assertTrue(qr.startsWith(Codec.PREFIX))
        assertTrue("qr length ${qr.length}", qr.length < 1200)
        assertEquals(envelope, Codec.read(qr))
        assertEquals(envelope, Codec.read(Codec.file(envelope)))
    }

    @Test
    fun fileCarriesChain() {
        val envelope = Passport.seal(Fixtures.payload(), signer, withChain = true)
        assertEquals(listOf("AQI", "Aw"), envelope.chain)
        assertEquals(envelope, Codec.read(Codec.file(envelope)))
        assertEquals(envelope.copy(chain = emptyList()), Codec.read(Codec.qr(envelope)))
    }

    @Test
    fun signatureCoversCanonicalPayload() {
        val envelope = Passport.seal(Fixtures.payload(), signer, withChain = false)
        val data = Canonical.encode(envelope.p).toByteArray()
        assertTrue(Crypto.verify(B64.dec(envelope.k), data, B64.dec(envelope.s)))
        assertEquals(Crypto.subject(B64.dec(envelope.k)), Fixtures.payload().subject)
    }

    @Test
    fun idIsCrockford() {
        val id = Passport.newId(Random(1))
        assertTrue(id, Regex("PSP-[0-9A-HJKMNP-TV-Z]{6}").matches(id))
    }
}
