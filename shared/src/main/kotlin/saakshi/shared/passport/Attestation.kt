package saakshi.shared.passport

internal class KeyDescription(
    val securityLevel: Int,
    val keySecurityLevel: Int,
    val challenge: ByteArray,
    val packages: List<String>,
    val digests: List<ByteArray>,
    val locked: Boolean,
    val bootState: Int?,
)

internal object Attestation {
    const val OID = "1.3.6.1.4.1.11129.2.1.17"
    const val TEE = 1
    const val STRONGBOX = 2
    const val VERIFIED = 0
    private const val ROOT_OF_TRUST = 704
    private const val APPLICATION_ID = 709

    fun parse(extension: ByteArray): KeyDescription {
        val fields = Der.one(extension).children()
        val software = fields[6].children()
        val tee = fields[7].children()
        val appId = tagged(software + tee, APPLICATION_ID)?.let { Der.one(it.content).children() }
        val root = (tagged(tee, ROOT_OF_TRUST) ?: tagged(software, ROOT_OF_TRUST))?.children()
        return KeyDescription(
            securityLevel = fields[1].int().toInt(),
            keySecurityLevel = fields[3].int().toInt(),
            challenge = fields[4].content,
            packages = appId?.get(0)?.children().orEmpty().map { String(it.children()[0].content) },
            digests = appId?.get(1)?.children().orEmpty().map { it.content },
            locked = root?.get(1)?.bool() ?: false,
            bootState = root?.get(2)?.int()?.toInt(),
        )
    }

    private fun tagged(list: List<Der>, tag: Int): Der? =
        list.firstOrNull { it.cls == Der.CONTEXT && it.tag == tag }?.children()?.single()
}
