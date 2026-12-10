package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 인터넷 응답을 읽는 작은 JSON 도구가 실제 응답 모양을 제대로 다루는지 확인한다. */
class MiniJsonTest {

    @Test
    fun `객체와 배열을 읽는다`() {
        val parsed = MiniJson.parse("""{"a":1,"b":[true,false,null],"c":{"d":"x"}}""").asJsonObject()
        assertEquals(1, parsed.jsonInt("a"))
        val list = parsed.jsonArray("b")
        assertEquals(3, list.size)
        assertEquals(true, list[0].asJsonBool())
        assertNull(list[2])
        assertEquals("x", parsed.jsonObject("c").jsonString("d"))
    }

    @Test
    fun `이스케이프와 유니코드를 읽는다`() {
        val text = """{"title":"\ud83d\ude02 \"따옴표\" \u00e9\n둘째 줄","path":"a\\b"}"""
        val map = MiniJson.parse(text).asJsonObject()
        assertEquals("\uD83D\uDE02 \"따옴표\" é\n둘째 줄", map.jsonString("title"))
        assertEquals("a\\b", map.jsonString("path"))
    }

    @Test
    fun `숫자와 소수를 읽는다`() {
        val map = MiniJson.parse("""{"int":1200,"neg":-3,"exp":1.5e2}""").asJsonObject()
        assertEquals(1200, map.jsonInt("int"))
        assertEquals(-3, map.jsonInt("neg"))
        assertEquals(150, map.jsonInt("exp"))
    }

    @Test
    fun `깨진 JSON 은 null 로 돌려준다`() {
        assertNull(MiniJson.tryParse("{\"a\":}"))
        assertNull(MiniJson.tryParse("<html>403 Forbidden</html>"))
        assertNull(MiniJson.tryParse(""))
    }

    @Test
    fun `JSON 이 아닌 글은 예외`() {
        val failed = runCatching { MiniJson.parse("not json") }.isFailure
        assertTrue(failed)
    }

    @Test
    fun `값을 다시 JSON 으로 쓴다`() {
        val value = linkedMapOf<String, Any?>(
            "s" to "줄\n바꿈 \"따옴표\"",
            "n" to 3,
            "list" to listOf(1, "둘", false),
            "null" to null,
        )
        val text = MiniJson.stringify(value)
        val again = MiniJson.parse(text).asJsonObject()
        assertEquals("줄\n바꿈 \"따옴표\"", again.jsonString("s"))
        assertEquals(3, again.jsonInt("n"))
        assertEquals(3, again.jsonArray("list").size)
        assertNull(again["null"])
    }

    @Test
    fun `배열만 있는 응답도 읽는다`() {
        val list = MiniJson.parse("""[{"id":"a"},{"id":"b"}]""").asJsonArray()
        assertEquals(2, list.size)
        assertEquals("b", list[1].asJsonObject().jsonString("id"))
    }
}
