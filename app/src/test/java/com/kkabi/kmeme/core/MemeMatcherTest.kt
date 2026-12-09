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
        val without = MemeMatcher.suggest(input, limit = MemeCatalog.memes.size).first { it.meme.id == "report" }
        val with = MemeMatcher.suggest(input, favoriteIds = setOf("report"), limit = MemeCatalog.memes.size)
            .first { it.meme.id == "report" }
        assertEquals(without.score + 15, with.score)
    }

    @Test
    fun `최근 사용한 짤에 가산점이 붙는다`() {
        val input = "회사"
        val without = MemeMatcher.suggest(input, limit = MemeCatalog.memes.size).first { it.meme.id == "report" }
        val with = MemeMatcher.suggest(input, recentIds = listOf("report"), limit = MemeCatalog.memes.size)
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

    // ─────────────────────────────────────────── 문장 분석 추천(의도)

    @Test
    fun `어이없는 문장은 어이없음 밈을 먼저 준다`() {
        val analysis = MemeMatcher.analyze("아 진짜 어이없네")
        assertEquals("speechless", analysis.intents.first().id)
        assertEquals(MemeCategories.K_SPEECHLESS, analysis.suggestions.first().meme.category)
        assertTrue(
            "3~6개: ${analysis.suggestions.size}",
            analysis.suggestions.size in
                MemeMatcher.ANALYSIS_MIN_SUGGESTIONS..MemeMatcher.ANALYSIS_MAX_SUGGESTIONS,
        )
    }

    @Test
    fun `ㅋㅋㅋㅋ는 웃긴 밈을 준다`() {
        val analysis = MemeMatcher.analyze("ㅋㅋㅋㅋ")
        assertEquals("laugh", analysis.intents.first().id)
        assertTrue(
            "1위: ${analysis.suggestions.first().meme.category}",
            analysis.suggestions.first().meme.category in setOf(
                MemeCategories.K_FUNNY_FACE,
                MemeCategories.K_REACTION,
                MemeCategories.G_FUNNY,
                MemeCategories.G_LAUGHING,
            ),
        )
        // 설정에서 한국 밈 우선을 고르면 한국 웃긴 표정 밈이 먼저 온다.
        val koreanFirst = MemeMatcher.analyze("ㅋㅋㅋㅋ", preferredCountry = MemeCountry.KOREA)
        assertEquals(MemeCategories.K_FUNNY_FACE, koreanFirst.suggestions.first().meme.category)
    }

    @Test
    fun `미안해는 사과 밈을 준다`() {
        val analysis = MemeMatcher.analyze("미안해")
        assertEquals("sorry", analysis.intents.first().id)
        assertEquals("react-sorry", analysis.suggestions.first().meme.id)
    }

    @Test
    fun `뭐라고는 황당한 밈을 준다`() {
        val analysis = MemeMatcher.analyze("뭐라고?")
        assertEquals("what", analysis.intents.first().id)
        assertEquals("absurd-what", analysis.suggestions.first().meme.id)
    }

    @Test
    fun `퇴근하고 싶다는 직장인 밈을 준다`() {
        val analysis = MemeMatcher.analyze("퇴근하고 싶다")
        assertEquals("offwork", analysis.intents.first().id)
        assertEquals(MemeCategories.K_WORK, analysis.suggestions.first().meme.category)
        assertTrue(analysis.suggestions.first().meme.id in teukgeunIds)
    }

    @Test
    fun `대박은 놀람 충격 밈을 준다`() {
        val analysis = MemeMatcher.analyze("대박")
        assertEquals("wow", analysis.intents.first().id)
        assertEquals("react-wow", analysis.suggestions.first().meme.id)
    }

    @Test
    fun `진짜는 믿기 힘든 상황 밈을 준다`() {
        val analysis = MemeMatcher.analyze("진짜?")
        assertEquals("doubt", analysis.intents.first().id)
        assertEquals("react-doubt", analysis.suggestions.first().meme.id)
    }

    @Test
    fun `한국 밈 우선 설정은 해외 짤보다 한국 짤을 위로 올린다`() {
        val koreanFirst = MemeMatcher.analyze("충격", preferredCountry = MemeCountry.KOREA)
        assertEquals(MemeCountry.KOREA, koreanFirst.suggestions.first().meme.country)

        val globalFirst = MemeMatcher.analyze("충격", preferredCountry = MemeCountry.GLOBAL)
        assertEquals(MemeCountry.GLOBAL, globalFirst.suggestions.first().meme.country)
    }

    // ─────────────────────────────────────────── 자연어 검색

    @Test
    fun `어이없는 표정을 자연어로 찾는다`() {
        val result = MemeMatcher.search("어이없는 표정")
        assertTrue(result.isNotEmpty())
        assertEquals(MemeCategories.K_SPEECHLESS, result.first().meme.category)
    }

    @Test
    fun `실수했을 때는 답답한 밈을 찾는다`() {
        val result = MemeMatcher.search("실수했을 때")
        assertTrue(result.isNotEmpty())
        assertTrue(
            "1위: ${result.first().meme.id} / ${result.first().meme.category}",
            result.first().meme.category in setOf(MemeCategories.G_FACEPALM, MemeCategories.K_ABSURD),
        )
    }

    @Test
    fun `친구가 거짓말할 때는 의심하는 밈을 찾는다`() {
        val result = MemeMatcher.search("친구가 거짓말할 때")
        assertTrue(result.isNotEmpty())
        assertEquals("react-doubt", result.first().meme.id)
    }

    @Test
    fun `웃긴 외국인 반응은 해외 반응 밈을 찾는다`() {
        val result = MemeMatcher.search("웃긴 외국인 반응")
        assertTrue(result.isNotEmpty())
        assertEquals(MemeCountry.GLOBAL, result.first().meme.country)
        assertTrue(
            "1위: ${result.first().meme.category}",
            result.first().meme.category in setOf(
                MemeCategories.G_REACTION,
                MemeCategories.G_FUNNY,
                MemeCategories.G_LAUGHING,
            ),
        )
    }

    @Test
    fun `충격받은 표정 화났을 때 게임에서 졌을 때도 찾는다`() {
        val shocked = MemeMatcher.search("충격받은 표정")
        assertTrue(shocked.isNotEmpty())
        assertTrue(
            shocked.first().meme.category in setOf(MemeCategories.K_REACTION, MemeCategories.K_ABSURD),
        )

        val angry = MemeMatcher.search("화났을 때")
        assertTrue(
            "1위: ${angry.firstOrNull()?.meme?.category}",
            angry.first().meme.category in setOf(MemeCategories.K_ANGRY, MemeCategories.G_ANGRY),
        )

        val game = MemeMatcher.search("게임에서 졌을 때")
        assertEquals(MemeCategories.G_GAMING, game.first().meme.category)
    }

    @Test
    fun `검색은 국가와 분류로 걸러지고 인기 순으로 준다`() {
        val empty = MemeMatcher.search("", country = MemeCountry.GLOBAL, category = MemeCategories.G_SAD)
        assertEquals(3, empty.size)
        assertTrue(empty.all { it.meme.category == MemeCategories.G_SAD })
    }

    @Test
    fun `조사와 어미를 뗀 낱말로도 찾는다`() {
        assertEquals("실수", MemeMatcher.stemOf("실수했을"))
        assertEquals("게임", MemeMatcher.stemOf("게임에서"))
        assertEquals("회사", MemeMatcher.stemOf("회사는"))
        assertEquals("때", MemeMatcher.stemOf("때"))
    }

    // ─────────────────────────────────────────── 🎲 랜덤 밈

    @Test
    fun `회사는 직장인 밈 중에서 랜덤으로 준다`() {
        val meme = MemeMatcher.randomMeme("회사")
        assertTrue(meme != null)
        assertEquals(MemeCategories.K_WORK, meme!!.category)
    }

    @Test
    fun `오늘 뭐하지는 일상 밈 중에서 준다`() {
        val meme = MemeMatcher.randomMeme("오늘 뭐하지?")
        assertTrue(meme != null)
        assertEquals(MemeCategories.K_DAILY, meme!!.category)
    }

    @Test
    fun `검색어가 없으면 인기 밈 중에서 고르고 국가 필터를 지킨다`() {
        val global = MemeMatcher.randomMeme("", country = MemeCountry.GLOBAL)
        assertTrue(global != null)
        assertEquals(MemeCountry.GLOBAL, global!!.country)

        val any = MemeMatcher.randomMeme("")
        assertTrue(any != null)
    }

    @Test
    fun `랜덤은 고정한 난수로 같은 결과를 준다`() {
        val a = MemeMatcher.randomMeme("야근", random = kotlin.random.Random(7))
        val b = MemeMatcher.randomMeme("야근", random = kotlin.random.Random(7))
        assertEquals(a?.id, b?.id)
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
