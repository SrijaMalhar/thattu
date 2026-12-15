package com.srijamalhar.thattu.core.model

/**
 * Just enough JSON to read the exported tap model: objects, arrays, strings, numbers, booleans, null.
 * Keeps `core` free of dependencies so it stays a plain, fast-testing JVM module.
 */
object MiniJson {

    fun parse(text: String): Any? {
        val p = Parser(text)
        val value = p.value()
        p.skipSpace()
        require(p.done) { "unexpected text after JSON value at ${p.pos}" }
        return value
    }

    private class Parser(private val s: String) {
        var pos = 0
        val done get() = pos >= s.length

        fun skipSpace() {
            while (!done && s[pos].isWhitespace()) pos++
        }

        fun value(): Any? {
            skipSpace()
            require(!done) { "unexpected end of JSON" }
            return when (val c = s[pos]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) num() else error("unexpected '$c' at $pos")
            }
        }

        private fun obj(): Map<String, Any?> {
            pos++
            val out = LinkedHashMap<String, Any?>()
            skipSpace()
            if (s[pos] == '}') return out.also { pos++ }
            while (true) {
                skipSpace()
                val key = str()
                skipSpace()
                expect(':')
                out[key] = value()
                skipSpace()
                if (s[pos] == ',') { pos++; continue }
                expect('}')
                return out
            }
        }

        private fun arr(): List<Any?> {
            pos++
            val out = ArrayList<Any?>()
            skipSpace()
            if (s[pos] == ']') return out.also { pos++ }
            while (true) {
                out += value()
                skipSpace()
                if (s[pos] == ',') { pos++; continue }
                expect(']')
                return out
            }
        }

        private fun str(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                require(!done) { "unterminated string" }
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        when (val e = s[pos++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> { sb.append(s.substring(pos, pos + 4).toInt(16).toChar()); pos += 4 }
                            else -> error("bad escape '\\$e'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun num(): Double {
            val start = pos
            while (!done && (s[pos].isDigit() || s[pos] in "+-.eE")) pos++
            return s.substring(start, pos).toDouble()
        }

        private fun literal(word: String, v: Any?): Any? {
            require(s.startsWith(word, pos)) { "unexpected token at $pos" }
            pos += word.length
            return v
        }

        private fun expect(c: Char) {
            require(!done && s[pos] == c) { "expected '$c' at $pos" }
            pos++
        }
    }
}
