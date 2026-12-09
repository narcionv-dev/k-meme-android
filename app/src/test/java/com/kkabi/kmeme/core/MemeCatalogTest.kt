package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 카탈로그 규칙(중복 없는 id, 상황·검색·오늘의 짤)이 깨지지 않는지 지키는 테스트. */
class MemeCatalogTest {

    @Test
    fun `카탈로그 id 는 중복되지 않는다`() {
        val ids = MemeCatalog.memes.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue("짤이 10개 이상 있어야 화면이 성립한다", MemeCatalog.memes.size >= 10)
    }

    @Test
    fun `상황으로 찾으면 그 상황의 짤만 나온다`() {
        val result = MemeCatalog.bySituation("야근")
        assertTrue(result.isNotEmpty())
        assertTrue(result.all { it.situation == "야근" })
    }

    @Test
    fun `상황이 비면 전체를 준다`() {
        assertEquals(MemeCatalog.memes.size, MemeCatalog.bySituation(null).size)
        assertEquals(MemeCatalog.memes.size, MemeCatalog.bySituation("  ").size)
    }

    @Test
    fun `검색은 대소문자와 앞뒤 공백을 무시한다`() {
        val lower = MemeCatalog.search(" 치킨 ")
        assertEquals(MemeCatalog.search("치킨"), lower)
        assertTrue(lower.isNotEmpty())
    }

    @Test
    fun `오늘의 짤은 같은 seed 면 같은 짤, 범위를 벗어나지 않는다`() {
        val a = MemeCatalog.pickOfTheDay(7)
        val b = MemeCatalog.pickOfTheDay(7)
        assertEquals(a.id, b.id)
        val ids = MemeCatalog.memes.map { it.id }.toSet()
        assertTrue(ids.contains(MemeCatalog.pickOfTheDay(-3).id))
        assertTrue(ids.contains(MemeCatalog.pickOfTheDay(1_000_000).id))
    }
}
