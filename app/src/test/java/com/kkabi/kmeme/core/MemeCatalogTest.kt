package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `한국 밈짤이 60종 이상 들어 있다`() {
        assertTrue(
            "실생활 밈짤을 40종 이상 늘려 60종 이상이어야 한다(현재 ${MemeCatalog.memes.size}종)",
            MemeCatalog.memes.size >= 60,
        )
    }

    @Test
    fun `모든 짤에 제목 상황 태그 자막이 있다`() {
        for (meme in MemeCatalog.memes) {
            assertTrue("${meme.id}: 제목 없음", meme.title.isNotBlank())
            assertTrue("${meme.id}: 상황 없음", meme.situation.isNotBlank())
            assertTrue("${meme.id}: 자막 없음", meme.caption.isNotBlank())
            assertTrue("${meme.id}: 태그 없음", meme.tags.isNotEmpty())
            assertTrue("${meme.id}: 빈 태그", meme.tags.none { it.isBlank() })
            assertTrue("${meme.id}: 빈 키워드", meme.keywords.none { it.isBlank() })
            assertEquals("${meme.id}: 태그 중복", meme.tags.size, meme.tags.distinct().size)
        }
    }

    @Test
    fun `제목은 서로 겹치지 않는다`() {
        val titles = MemeCatalog.memes.map { it.title }
        assertEquals(titles.size, titles.distinct().size)
    }

    @Test
    fun `상황 목록은 중복 없이 처음 나온 순서대로다`() {
        val situations = MemeCatalog.situations
        assertEquals(situations.size, situations.distinct().size)
        assertEquals(MemeCatalog.memes.first().situation, situations.first())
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
    fun `검색은 동의어와 초성 키워드도 찾는다`() {
        assertTrue("점메추", MemeCatalog.search("점메추").isNotEmpty())
        assertTrue("ㅌㄱ", MemeCatalog.search("ㅌㄱ").isNotEmpty())
        assertTrue("럭키비키", MemeCatalog.search("럭키비키").isNotEmpty())
        assertTrue(MemeCatalog.search("").size == MemeCatalog.memes.size)
    }

    @Test
    fun `id 로 짤을 찾고 없는 id 는 null 이다`() {
        val first = MemeCatalog.memes.first()
        assertNotNull(MemeCatalog.find(first.id))
        assertEquals(first.id, MemeCatalog.find(first.id)?.id)
        assertNull(MemeCatalog.find("없는-짤"))
    }

    @Test
    fun `id 목록은 넘긴 순서를 지키고 없는 id 는 건너뛴다`() {
        val first = MemeCatalog.memes.first().id
        val last = MemeCatalog.memes.last().id
        val result = MemeCatalog.byIds(listOf(last, "없는-짤", first))
        assertEquals(listOf(last, first), result.map { it.id })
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

    @Test
    fun `짤마다 매칭 표기가 중복 없이 모인다`() {
        for (meme in MemeCatalog.memes) {
            val terms = meme.matchTerms
            assertEquals("${meme.id}: 매칭 표기 중복", terms.size, terms.distinct().size)
            assertTrue("${meme.id}: 매칭 표기 없음", terms.isNotEmpty())
        }
    }
}
