package saakshi.rider.passport

import android.content.Context
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import saakshi.rider.Prefs
import saakshi.shared.passport.Crypto
import saakshi.shared.passport.Signer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class KeySigner(private val context: Context, private val prefs: Prefs) : Signer {
    private val keyStore = KeyStore.getInstance(STORE).apply { load(null) }

    override val publicKey: ByteArray get() = entry().certificate.publicKey.encoded
    override val chain: List<ByteArray> get() {
        entry()
        return keyStore.getCertificateChain(ALIAS).map { it.encoded }
    }

    override fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(entry().privateKey)
        update(data)
        sign()
    }

    @Synchronized
    fun reset() {
        keyStore.deleteEntry(ALIAS)
    }

    @Synchronized
    private fun entry(): KeyStore.PrivateKeyEntry {
        if (!keyStore.containsAlias(ALIAS)) {
            val strongBox = context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
            try {
                generate(strongBox)
            } catch (e: StrongBoxUnavailableException) {
                generate(false)
            }
        }
        return keyStore.getEntry(ALIAS, null) as KeyStore.PrivateKeyEntry
    }

    private fun generate(strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setAttestationChallenge(Crypto.sha256("saakshi-v1".toByteArray() + prefs.installId))
            .setIsStrongBoxBacked(strongBox)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply { initialize(spec) }.generateKeyPair()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "saakshi-passport"
    }
}
