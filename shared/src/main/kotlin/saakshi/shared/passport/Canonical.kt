package saakshi.shared.passport

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object Canonical {
    private const val MAX = 1L shl 53
    private const val MAX_DEPTH = 32
    private val INTEGER = Regex("-?(0|[1-9][0-9]*)")

    fun encode(element: JsonElement): String = StringBuilder().also { write(element, it) }.toString()

    fun parse(text: String): JsonElement = Reader(text).document()

    private fun write(element: JsonElement, out: StringBuilder) {
        when (element) {
            is JsonNull -> throw IllegalArgumentException("null is not canonical")
            is JsonObject -> {
                out.append('{')
                element.keys.sortedWith(::byCodePoint).forEachIndexed { i, key ->
                    if (i > 0) out.append(',')
                    string(key, out)
                    out.append(':')
                    write(element.getValue(key), out)
                }
                out.append('}')
            }
            is JsonArray -> {
                out.append('[')
                element.forEachIndexed { i, item ->
                    if (i > 0) out.append(',')
                    write(item, out)
                }
                out.append(']')
            }
            is JsonPrimitive -> when {
                element.isString -> string(element.content, out)
                element.content == "true" || element.content == "false" -> out.append(element.content)
                else -> out.append(integer(element.content))
            }
        }
    }

    private fun integer(text: String): String {
        require(text.length <= 17 && INTEGER.matches(text)) { "not an integer: $text" }
        require(text.toLong() in -MAX..MAX) { "integer out of range: $text" }
        return text
    }

    private fun string(text: String, out: StringBuilder) {
        out.append('"')
        for (c in text) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000c' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (c < ' ') out.append("\\u%04x".format(c.code)) else out.append(c)
            }
        }
        out.append('"')
    }

    private fun byCodePoint(a: String, b: String): Int {
        val x = a.codePoints().toArray()
        val y = b.codePoints().toArray()
        for (i in 0 until minOf(x.size, y.size)) if (x[i] != y[i]) return x[i].compareTo(y[i])
        return x.size.compareTo(y.size)
    }

    private class Reader(private val text: String) {
        private var pos = 0
        private var depth = 0

        fun document(): JsonElement {
            val value = value()
            space()
            require(pos == text.length) { "trailing data at $pos" }
            return value
        }

        private fun value(): JsonElement {
            space()
            require(pos < text.length) { "unexpected end" }
            return when (val c = text[pos]) {
                '{', '[' -> {
                    // Signed files nest a few levels; a hostile file of brackets must fail, not overflow the stack.
                    require(++depth <= MAX_DEPTH) { "nested too deep at $pos" }
                    (if (c == '{') obj() else array()).also { depth-- }
                }
                '"' -> JsonPrimitive(string())
                't' -> literal("true", JsonPrimitive(true))
                'f' -> literal("false", JsonPrimitive(false))
                else -> if (c == '-' || c in '0'..'9') number() else throw IllegalArgumentException("unexpected '$c' at $pos")
            }
        }

        private fun obj(): JsonObject {
            pos++
            val map = LinkedHashMap<String, JsonElement>()
            space()
            if (peek() == '}') return JsonObject(map).also { pos++ }
            while (true) {
                space()
                require(peek() == '"') { "expected key at $pos" }
                val key = string()
                space()
                expect(':')
                require(map.put(key, value()) == null) { "duplicate key $key" }
                space()
                if (peek() == '}') return JsonObject(map).also { pos++ }
                expect(',')
            }
        }

        private fun array(): JsonArray {
            pos++
            val items = ArrayList<JsonElement>()
            space()
            if (peek() == ']') return JsonArray(items).also { pos++ }
            while (true) {
                items += value()
                space()
                if (peek() == ']') return JsonArray(items).also { pos++ }
                expect(',')
            }
        }

        private fun string(): String {
            pos++
            val out = StringBuilder()
            while (true) {
                require(pos < text.length) { "unterminated string" }
                val c = text[pos++]
                when {
                    c == '"' -> return out.toString()
                    c < ' ' -> throw IllegalArgumentException("control character in string")
                    c != '\\' -> out.append(c)
                    else -> {
                        require(pos < text.length) { "unterminated escape" }
                        when (val e = text[pos++]) {
                            '"', '\\', '/' -> out.append(e)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000c')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(pos + 4 <= text.length) { "short \\u escape" }
                                out.append(text.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("bad escape \\$e")
                        }
                    }
                }
            }
        }

        private fun number(): JsonPrimitive {
            val start = pos
            if (peek() == '-') pos++
            while (pos < text.length && text[pos] in '0'..'9') pos++
            return JsonPrimitive(integer(text.substring(start, pos)).toLong())
        }

        private fun literal(word: String, value: JsonPrimitive): JsonPrimitive {
            require(text.startsWith(word, pos)) { "bad literal at $pos" }
            pos += word.length
            return value
        }

        private fun space() {
            while (pos < text.length && text[pos] in " \t\r\n") pos++
        }

        private fun peek(): Char? = text.getOrNull(pos)

        private fun expect(c: Char) {
            require(peek() == c) { "expected '$c' at $pos" }
            pos++
        }
    }
}
