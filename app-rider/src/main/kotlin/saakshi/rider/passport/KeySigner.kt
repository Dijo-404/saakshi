package saakshi.rider.passport

import android.content.Context
import saakshi.rider.Prefs
import saakshi.shared.passport.Signer

class KeySigner(private val context: Context, private val prefs: Prefs) : Signer {
    override val publicKey: ByteArray get() = TODO()
    override val chain: List<ByteArray> get() = TODO()

    override fun sign(data: ByteArray): ByteArray = TODO()

    fun reset() {
        TODO()
    }
}
