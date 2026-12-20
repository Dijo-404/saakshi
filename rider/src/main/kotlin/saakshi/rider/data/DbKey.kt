package saakshi.rider.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object DbKey {
    private const val ALIAS = "saakshi-db"
    private const val PREFS = "dbkey"

    fun get(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString("wrapped", null)
        if (stored != null) {
            val blob = Base64.decode(stored, Base64.NO_WRAP)
            try {
                return cipher(Cipher.DECRYPT_MODE, blob.copyOfRange(0, 12)).doFinal(blob, 12, blob.size - 12)
            } catch (e: GeneralSecurityException) {
                // The wrapping key is gone (restore, transfer, reset), so the old database can never be opened.
                context.deleteDatabase(Db.NAME)
                prefs.edit(commit = true) { clear() }
            }
        }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val enc = cipher(Cipher.ENCRYPT_MODE, null)
        val blob = enc.iv + enc.doFinal(raw)
        prefs.edit { putString("wrapped", Base64.encodeToString(blob, Base64.NO_WRAP)) }
        return raw
    }

    fun wipe(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)
    }

    private fun cipher(mode: Int, iv: ByteArray?): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            if (iv == null) init(mode, key()) else init(mode, key(), GCMParameterSpec(128, iv))
        }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }
}
