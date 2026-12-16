package saakshi.shared.passport

import java.math.BigInteger

internal class Der(val cls: Int, val tag: Int, val content: ByteArray) {
    fun children(): List<Der> = all(content)

    fun int(): Long = BigInteger(content).longValueExact()

    fun bool(): Boolean = content.single() != 0.toByte()

    companion object {
        const val CONTEXT = 2

        fun one(bytes: ByteArray): Der {
            val (der, end) = read(bytes, 0)
            require(end == bytes.size) { "trailing DER data" }
            return der
        }

        fun all(bytes: ByteArray): List<Der> {
            val items = ArrayList<Der>()
            var pos = 0
            while (pos < bytes.size) {
                val (der, end) = read(bytes, pos)
                items += der
                pos = end
            }
            return items
        }

        private fun read(bytes: ByteArray, start: Int): Pair<Der, Int> {
            var pos = start
            fun next(): Int {
                require(pos < bytes.size) { "truncated DER" }
                return bytes[pos++].toInt() and 0xff
            }
            val first = next()
            var tag = first and 0x1f
            if (tag == 0x1f) {
                tag = 0
                do {
                    val b = next()
                    require(tag < 1 shl 24) { "DER tag too large" }
                    tag = (tag shl 7) or (b and 0x7f)
                } while (b and 0x80 != 0)
            }
            var length = next()
            if (length and 0x80 != 0) {
                val count = length and 0x7f
                require(count in 1..3) { "unsupported DER length" }
                length = 0
                repeat(count) { length = (length shl 8) or next() }
            }
            require(length <= bytes.size - pos) { "truncated DER" }
            return Der(first ushr 6, tag, bytes.copyOfRange(pos, pos + length)) to pos + length
        }
    }
}
