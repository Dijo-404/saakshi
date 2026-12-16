package saakshi.shared.passport

object B64 {
    fun enc(bytes: ByteArray): String = TODO()

    fun dec(text: String): ByteArray = TODO()
}

object Crypto {
    fun sha256(bytes: ByteArray): ByteArray = TODO()

    fun subject(spki: ByteArray): String = TODO()

    fun verify(spki: ByteArray, data: ByteArray, sig: ByteArray): Boolean = TODO()
}
