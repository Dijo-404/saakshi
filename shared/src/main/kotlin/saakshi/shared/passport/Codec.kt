package saakshi.shared.passport

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

object Codec {
    const val PREFIX = "SAAKSHI1."
    private const val MAX_INFLATED = 64 * 1024

    fun qr(envelope: Envelope): String = PREFIX + B64.enc(deflate(Canonical.encode(json(envelope, false)).toByteArray()))

    fun file(envelope: Envelope): String = Canonical.encode(json(envelope, true))

    fun read(text: String): Envelope {
        val trimmed = text.trim()
        val body = if (trimmed.startsWith(PREFIX)) String(inflate(B64.dec(trimmed.removePrefix(PREFIX))), Charsets.UTF_8) else trimmed
        val root = Canonical.parse(body) as? JsonObject ?: throw IllegalArgumentException("envelope is not an object")
        require(root.keys.all { it in setOf("p", "s", "k", "chain") }) { "unknown envelope field" }
        return Envelope(
            p = root["p"] as? JsonObject ?: throw IllegalArgumentException("missing p"),
            s = text(root["s"]),
            k = text(root["k"]),
            chain = (root["chain"] as? JsonArray ?: JsonArray(emptyList())).map(::text),
        )
    }

    private fun json(envelope: Envelope, withChain: Boolean): JsonObject {
        val fields = mutableMapOf("p" to envelope.p, "s" to JsonPrimitive(envelope.s), "k" to JsonPrimitive(envelope.k))
        if (withChain) fields["chain"] = JsonArray(envelope.chain.map(::JsonPrimitive))
        return JsonObject(fields)
    }

    private fun text(element: JsonElement?): String =
        (element as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw IllegalArgumentException("expected a string")

    private fun deflate(bytes: ByteArray): ByteArray {
        val deflater = Deflater().apply { setInput(bytes); finish() }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        return out.toByteArray()
    }

    private fun inflate(bytes: ByteArray): ByteArray {
        val inflater = Inflater().apply { setInput(bytes) }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        try {
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                require(n > 0 || inflater.finished()) { "truncated deflate stream" }
                out.write(buf, 0, n)
                require(out.size() <= MAX_INFLATED) { "inflated passport too large" }
            }
        } finally {
            inflater.end()
        }
        return out.toByteArray()
    }
}
