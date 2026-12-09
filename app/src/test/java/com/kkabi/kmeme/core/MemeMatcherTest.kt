package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 입력 문장 → 짤 추천 규칙(끝 낱말 가중치, 조사·초성 매칭, 즐겨찾기·최근 가산)을 지키는 테스트. */
class MemeMatcherTest {

    private val teukgeunIds = setOf("leave-work", "off-work", "overtime")

    @Test
    fun `두 글자 미만이면 추천하지 않는다`() {
        assertTrue(MemeMatcher.suggest("").isEmpty())
        assertTrue(MemeMatcher.suggest("  ").isEmpty())
        assertTrue(MemeMatcher.suggest("퇴").isEmpty())
        assertTrue(MemeMatcher.suggest("a").isEmpty())
    }

    @Test
    fun `기호나 이모지만 있으면 추천하지 않는다`() {
        assertTrue(MemeMatcher.suggest("ㅋㅋㅋㅋ").isEmpty())
        assertTrue(MemeMatcher.suggest("ㅎㅎ").isEmpty())
        assertTrue(MemeMatcher.suggest("!!! ???").isEmpty())
        assertTrue(MemeMatcher.suggest("🙂🙂").isEmpty())
    }

    @Test
    fun `퇴근을 치면 퇴근 계열 짤이 먼저 나온다`() {
        val result = MemeMatcher.suggest("퇴근")
        assertTrue(result.isNotEmpty())
        assertTrue(
            "1위: ${result.first().meme.id}",
            result.first().meme.id in teukgeunIds,
        )
    }

    @Test
    fun `조사가 붙은 형태도 찾는다`() {
        val result = MemeMatcher.suggest("오늘 진짜 퇴근함")
        assertTrue(result.isNotEmpty())
        assertTrue(result.first().meme.id in teukgeunIds)

        val overtime = MemeMatcher.suggest("야근해서 늦었어")
        assertTrue(overtime.any { it.meme.id == "overtime" })
    }

    @Test
    fun `초성으로도 찾는다`() {
        val result = MemeMatcher.suggest("ㅌㄱ")
        assertTrue(result.isNotEmpty())
        assertTrue(result.first().meme.id in teukgeunIds)

        val okay = MemeMatcher.suggest("ㅇㅋ")
        assertTrue(okay.isNotEmpty())
        assertEquals("okay", okay.first().meme.id)
    }

    @Test
    fun `문장 끝 낱말에 어울리는 짤이 이긴다`() {
        val chickenLast = MemeMatcher.suggest("오늘 야근 치킨")
        val overtimeLast = MemeMatcher.suggest("오늘 치킨 야근")
        assertTrue(chickenLast.isNotEmpty())
        assertTrue(overtimeLast.isNotEmpty())
        assertEquals("chicken-party", chickenLast.first().meme.id)
        assertEquals("overtime", overtimeLast.first().meme.id)
    }

    @Test
    fun `즐겨찾기한 짤은 같은 조건에서 점수가 높다`() {
        val input = "회사"
        val without = MemeMatcher.suggest(input, limit = 30).first { it.meme.id == "report" }
        val with = MemeMatcher.suggest(input, favoriteIds = setOf("report"), limit = 30)
            .first { it.meme.id == "report" }
        assertEquals(without.score + 15, with.score)
    }

    @Test
    fun `최근 사용한 짤에 가산점이 붙는다`() {
        val input = "회사"
        val without = MemeMatcher.suggest(input, limit = 30).first { it.meme.id == "report" }
        val with = MemeMatcher.suggest(input, recentIds = listOf("report"), limit = 30)
            .first { it.meme.id == "report" }
        assertEquals(without.score + 10, with.score)
    }

    @Test
    fun `결과는 점수 내림차순이고 개수를 넘기지 않는다`() {
        val result = MemeMatcher.suggest("회사", limit = 4)
        assertEquals(4, result.size)
        assertEquals(result.size, result.map { it.meme.id }.distinct().size)
        for (i in 1 until result.size) {
            assertTrue(result[i - 1].score >= result[i].score)
        }
        assertTrue(MemeMatcher.suggest("회사", limit = 0).isEmpty())
    }

    @Test
    fun `같은 입력이면 결과가 늘 같다`() {
        val a = MemeMatcher.suggest("월요일 출근", recentIds = listOf("payday"), limit = 5)
        val b = MemeMatcher.suggest("월요일 출근", recentIds = listOf("payday"), limit = 5)
        assertEquals(a.map { it.meme.id }, b.map { it.meme.id })
        assertEquals(a.map { it.score }, b.map { it.score })
    }

    @Test
    fun `매칭된 표기를 함께 돌려준다`() {
        val result = MemeMatcher.suggest("점메추")
        assertTrue(result.isNotEmpty())
        assertEquals("mon-lunch", result.first().meme.id)
        assertTrue(result.first().matchedKeywords.contains("점메추"))
    }

    @Test
    fun `핵심 키워드만 뽑는다`() {
        assertEquals(listOf("퇴근함"), MemeMatcher.extractKeywords("오늘 진짜 퇴근함"))
        assertTrue(MemeMatcher.extractKeywords("ㅋㅋㅋ 너무 피곤").contains("피곤"))
        assertTrue(MemeMatcher.extractKeywords("").isEmpty())
    }

    @Test
    fun `두 글자 낱말의 초성이 같다고 엉동한 짤을 추천하지 않는다`() {
        // "해줘"와 "해장"은 초성이 같지만 다른 말이다.
        assertTrue(MemeMatcher.suggest("해줘").none { it.meme.id == "hangover" })
        // "길어"와 "겨울"도 마찬가지다.
        assertTrue(MemeMatcher.suggest("너무 길어").none { it.meme.id == "cold" })
    }

    @Test
    fun `세 글자 이상 낱말은 초성으로도 맞힌다`() {
        val result = MemeMatcher.suggest("ㄹㅋㅂㅋ") // 럭키비키
        assertTrue(result.isNotEmpty())
        assertEquals("lucky-vicky", result.first().meme.id)
    }

    @Test
    fun `초성 변환이 맞다`() {
        assertEquals("ㅌㄱ", MemeMatcher.choseongOf("퇴근"))
        assertEquals("ㅇㅋㅇ", MemeMatcher.choseongOf("오케이")) // 오·케·이 세 글자
        assertEquals("tmi", MemeMatcher.choseongOf("TMI"))
        assertEquals("ㄹㅋㅂㅋ", MemeMatcher.choseongOf("럭키비키"))
    }

    @Test
    fun `입력은 낱말 단위로 쪼개진다`() {
        assertEquals(listOf("오늘", "퇴근"), MemeMatcher.tokensOf("오늘, 퇴근!"))
        assertTrue(MemeMatcher.tokensOf("ㅋㅋㅋ").isEmpty())
    }

    @Test
    fun `카탈로그 밖의 짤은 추천하지 않는다`() {
        val small = listOf(
            Meme(
                id = "test-only",
                title = "테스트 전용",
                situation = "테스트",
                tags = listOf("테스트"),
                caption = "테스트",
            ),
        )
        val result = MemeMatcher.suggest("테스트", catalog = small)
        assertEquals(1, result.size)
        assertEquals("test-only", result.first().meme.id)
    }
}
