package saakshi.shared.passport

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

object B64 {
    fun enc(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun dec(text: String): ByteArray = Base64.getUrlDecoder().decode(text)
}

object Crypto {
    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun subject(spki: ByteArray): String = B64.enc(sha256(spki)).take(16)

    fun verify(spki: ByteArray, data: ByteArray, sig: ByteArray): Boolean = try {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(data)
            verify(sig)
        }
    } catch (e: GeneralSecurityException) {
        false
    }
}
