package saakshi.shared.passport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DerTest {
    @Test
    fun parsesKeyDescription() {
        val challenge = ByteArray(32) { 7 }
        val description = Attestation.parse(Certs.keyDescription(Attestation.STRONGBOX, Attestation.TEE, challenge))
        assertEquals(Attestation.STRONGBOX, description.securityLevel)
        assertEquals(Attestation.TEE, description.keySecurityLevel)
        assertTrue(description.locked)
        assertEquals(Attestation.VERIFIED, description.bootState)
        assertArrayEquals(challenge, description.challenge)
        assertEquals(listOf(Fixtures.PKG), description.packages)
        assertArrayEquals(Fixtures.certDigest, description.digests.single())
    }

    @Test
    fun readsHighTagsAndLongLengths() {
        val big = ByteArray(300) { 1 }
        val der = Der.one(Certs.seq(Certs.octets(big)))
        assertArrayEquals(big, der.children().single().content)
        val tagged = Der.one(byteArrayOf(0xbf.toByte(), 0x85.toByte(), 0x45, 0x00))
        assertEquals(Der.CONTEXT, tagged.cls)
        assertEquals(709, tagged.tag)
    }

    @Test
    fun rejectsTruncated() {
        assertThrows(IllegalArgumentException::class.java) { Der.one(byteArrayOf(0x30, 0x05, 0x01)) }
        assertThrows(IllegalArgumentException::class.java) { Der.one(byteArrayOf(0x30, 0x00, 0x00)) }
    }
}
