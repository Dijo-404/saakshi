package saakshi.shared.passport

internal class KeyDescription(
    val securityLevel: Int,
    val challenge: ByteArray,
    val packages: List<String>,
    val digests: List<ByteArray>,
)

internal object Attestation {
    const val OID = "1.3.6.1.4.1.11129.2.1.17"
    const val TEE = 1
    const val STRONGBOX = 2
    private const val APPLICATION_ID = 709

    fun parse(extension: ByteArray): KeyDescription {
        val fields = Der.one(extension).children()
        val appId = (fields[6].children() + fields[7].children())
            .firstOrNull { it.cls == Der.CONTEXT && it.tag == APPLICATION_ID }
            ?.let { Der.one(it.children().single().content).children() }
        return KeyDescription(
            securityLevel = fields[1].int().toInt(),
            challenge = fields[4].content,
            packages = appId?.get(0)?.children().orEmpty().map { String(it.children()[0].content) },
            digests = appId?.get(1)?.children().orEmpty().map { it.content },
        )
    }
}
