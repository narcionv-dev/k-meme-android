package com.kkabi.kmeme.core

/**
 * 아주 작은 JSON 읽기·쓰기 도구.
 *
 * 인터넷 밈 검색은 공개 API 의 JSON 응답을 읽어야 하는데, `org.json` 은 안드로이드 기기에서만
 * 동작해서 단위 테스트(JVM)에서는 쓸 수 없다. 그래서 파싱·생성 규칙을 순수 Kotlin 으로 두어
 * JSON 파싱 코드를 테스트에서 그대로 확인할 수 있게 한다.
 *
 * 값은 다음 타입으로만 표현한다.
 * - 객체 → `Map<String, Any?>` (넣은 순서 유지)
 * - 배열 → `List<Any?>`
 * - 문자열 → [String], 숫자 → [Double], 참·거짓 → [Boolean], null → null
 */
object MiniJson {

    /** JSON 한 덩어리를 읽는다. 형식이 틀리면 [IllegalArgumentException]. */
    fun parse(text: String): Any? {
        val reader = Reader(text)
        reader.skipWhitespace()
        val value = reader.readValue(depth = 0)
        reader.skipWhitespace()
        if (!reader.atEnd()) throw IllegalArgumentException("JSON 뒤에 남는 글자가 있습니다 (위치 ${reader.index})")
        return value
    }

    /** 읽다가 실패하면 null. 응답이 JSON 이 아닐 때(오류 페이지 등) 쓴다. */
    fun tryParse(text: String?): Any? {
        if (text.isNullOrBlank()) return null
        return try {
            parse(text)
        } catch (t: Throwable) {
            null
        }
    }

    /** 값을 JSON 문자열로 만든다. */
    fun stringify(value: Any?): String = StringBuilder().also { write(it, value) }.toString()

    fun write(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is String -> writeString(out, value)
            is Boolean -> out.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> out.append(value.toString())
            is Float -> out.append(if (value.isFinite()) value.toString() else "0")
            is Double -> out.append(if (value.isFinite()) value.toString() else "0")
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((key, item) in value) {
                    if (!first) out.append(',')
                    first = false
                    writeString(out, key?.toString().orEmpty())
                    out.append(':')
                    write(out, item)
                }
                out.append('}')
            }

            is Iterable<*> -> {
                out.append('[')
                var first = true
                for (item in value) {
                    if (!first) out.append(',')
                    first = false
                    write(out, item)
                }
                out.append(']')
            }

            is Array<*> -> write(out, value.toList())
            else -> writeString(out, value.toString())
        }
    }

    private fun writeString(out: StringBuilder, text: String) {
        out.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                else -> if (ch < ' ') out.append("\\u").append(ch.code.toString(16).padStart(4, '0')) else out.append(ch)
            }
        }
        out.append('"')
    }

    private class Reader(private val text: String) {
        var index: Int = 0
            private set

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && text[index].isJsonWhitespace()) index += 1
        }

        fun readValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw IllegalArgumentException("JSON 이 너무 깊습니다")
            skipWhitespace()
            if (atEnd()) throw IllegalArgumentException("JSON 이 갑자기 끝났습니다")
            return when (val ch = text[index]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> if (ch == '-' || ch in '0'..'9') readNumber()
                else throw IllegalArgumentException("JSON 에서 알 수 없는 글자 '$ch' (위치 $index)")
            }
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            index += 1 // '{'
            skipWhitespace()
            if (peek() == '}') {
                index += 1
                return map
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') throw IllegalArgumentException("JSON 객체의 키가 문자열이 아닙니다 (위치 $index)")
                val key = readString()
                skipWhitespace()
                if (peek() != ':') throw IllegalArgumentException("JSON 객체에 ':' 가 없습니다 (위치 $index)")
                index += 1
                map[key] = readValue(depth + 1)
                skipWhitespace()
                when (peek()) {
                    ',' -> index += 1
                    '}' -> {
                        index += 1
                        return map
                    }

                    else -> throw IllegalArgumentException("JSON 객체가 닫히지 않았습니다 (위치 $index)")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            val list = ArrayList<Any?>()
            index += 1 // '['
            skipWhitespace()
            if (peek() == ']') {
                index += 1
                return list
            }
            while (true) {
                list += readValue(depth + 1)
                skipWhitespace()
                when (peek()) {
                    ',' -> index += 1
                    ']' -> {
                        index += 1
                        return list
                    }

                    else -> throw IllegalArgumentException("JSON 배열이 닫히지 않았습니다 (위치 $index)")
                }
            }
        }

        private fun readString(): String {
            index += 1 // 여는 따옴표
            val out = StringBuilder()
            while (true) {
                if (atEnd()) throw IllegalArgumentException("JSON 문자열이 닫히지 않았습니다")
                when (val ch = text[index]) {
                    '"' -> {
                        index += 1
                        return out.toString()
                    }

                    '\\' -> {
                        index += 1
                        if (atEnd()) throw IllegalArgumentException("JSON 이스케이프가 끊겼습니다")
                        when (val escape = text[index]) {
                            '"', '\\', '/' -> out.append(escape)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 >= text.length) throw IllegalArgumentException("JSON \\u 코드가 짧습니다")
                                val hex = text.substring(index + 1, index + 5)
                                out.append(hex.toIntOrNull(16)?.toChar() ?: throw IllegalArgumentException("JSON \\u 코드가 잘못됐습니다: $hex"))
                                index += 4
                            }

                            else -> throw IllegalArgumentException("JSON 에서 알 수 없는 이스케이프 '\\$escape'")
                        }
                        index += 1
                    }

                    else -> {
                        out.append(ch)
                        index += 1
                    }
                }
            }
        }

        private fun readNumber(): Double {
            val start = index
            if (peek() == '-') index += 1
            while (!atEnd() && (text[index] in '0'..'9' || text[index] == '.' || text[index] == 'e' || text[index] == 'E' || text[index] == '+' || text[index] == '-')) {
                index += 1
            }
            val raw = text.substring(start, index)
            return raw.toDoubleOrNull() ?: throw IllegalArgumentException("JSON 숫자가 잘못됐습니다: $raw")
        }

        private fun readLiteral(literal: String, value: Any?): Any? {
            if (!text.startsWith(literal, index)) throw IllegalArgumentException("JSON 에서 '$literal' 을(를) 기대했습니다 (위치 $index)")
            index += literal.length
            return value
        }

        private fun peek(): Char? = if (atEnd()) null else text[index]
    }

    private fun Char.isJsonWhitespace(): Boolean = this == ' ' || this == '\n' || this == '\r' || this == '\t'

    private const val MAX_DEPTH = 40
}

// ─────────────────────────────────────────────────────── 값 꺼내기 도우미

/** 객체로 읽는다. 객체가 아니면 빈 map. */
fun Any?.asJsonObject(): Map<String, Any?> = this as? Map<String, Any?> ?: emptyMap()

/** 배열로 읽는다. 배열이 아니면 빈 목록. */
fun Any?.asJsonArray(): List<Any?> = this as? List<Any?> ?: emptyList()

/** 문자열로 읽는다. 숫자·참거짓도 글자로 바꿔 준다. */
fun Any?.asJsonString(): String? = when (this) {
    is String -> this
    is Double -> if (this % 1.0 == 0.0) toLong().toString() else toString()
    is Number, is Boolean -> toString()
    else -> null
}

fun Any?.asJsonInt(): Int? = when (this) {
    is Double -> toInt()
    is Number -> toInt()
    is String -> toIntOrNull()
    else -> null
}

fun Any?.asJsonLong(): Long? = when (this) {
    is Double -> toLong()
    is Number -> toLong()
    is String -> toLongOrNull()
    else -> null
}

fun Any?.asJsonBool(): Boolean? = when (this) {
    is Boolean -> this
    is String -> toBooleanStrictOrNull()
    is Double -> this != 0.0
    else -> null
}

/** 객체에서 문자열 값을 꺼낸다(없거나 비면 null). */
fun Map<String, Any?>.jsonString(key: String): String? = this[key].asJsonString()?.takeIf { it.isNotBlank() }

fun Map<String, Any?>.jsonInt(key: String): Int? = this[key].asJsonInt()

fun Map<String, Any?>.jsonObject(key: String): Map<String, Any?> = this[key].asJsonObject()

fun Map<String, Any?>.jsonArray(key: String): List<Any?> = this[key].asJsonArray()
