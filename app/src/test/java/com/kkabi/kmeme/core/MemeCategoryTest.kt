package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 한국 13종 · 해외 12종 분류와, 모든 짤이 그 분류 안에 제대로 들어갔는지 지키는 테스트. */
class MemeCategoryTest {

    @Test
    fun `한국 밈 분류는 13종이고 이름이 정확하다`() {
        val labels = MemeCategories.korean.map { it.label }
        assertEquals(
            listOf(
                "한국 인터넷 밈", "예능 밈", "드라마 밈", "유튜브 밈", "커뮤니티 밈",
                "직장인 밈", "학생 밈", "일상 밈", "반응 밈", "웃긴 표정 밈",
                "황당 밈", "화남 밈", "어이없음 밈",
            ),
            labels,
        )
        assertTrue(MemeCategories.korean.all { it.country == MemeCountry.KOREA })
    }

    @Test
    fun `해외 밈 분류는 12종이고 이름이 정확하다`() {
        val labels = MemeCategories.global.map { it.label }
        assertEquals(
            listOf(
                "Reaction meme", "Funny meme", "WTF meme", "Laughing meme",
                "Shocked meme", "Angry meme", "Sad meme", "Confused meme",
                "Facepalm meme", "Gaming meme", "Movie meme", "Viral meme",
            ),
            labels,
        )
        assertTrue(MemeCategories.global.all { it.country == MemeCountry.GLOBAL })
    }

    @Test
    fun `모든 짤의 분류가 자기 국가의 분류 목록 안에 있다`() {
        for (meme in MemeCatalog.memes) {
            val allowed = MemeCategories.byCountry(meme.country).map { it.label }
            assertTrue("${meme.id}: 분류 '${meme.category}' 가 ${meme.country} 목록에 없다", meme.category in allowed)
        }
    }

    @Test
    fun `분류마다 짤이 3종 이상 있고 한국 분류는 4종 이상이다`() {
        for (category in MemeCategories.all) {
            val count = MemeCatalog.memes.count { it.category == category.label }
            val least = if (category.country == MemeCountry.KOREA) 4 else 3
            assertTrue("${category.label}: ${count}종", count >= least)
        }
    }

    @Test
    fun `한국 밈 60종 이상 해외 밈 30종 이상 총 90종 이상`() {
        assertTrue("한국 ${MemeCatalog.koreanMemes.size}종", MemeCatalog.koreanMemes.size >= 60)
        assertTrue("해외 ${MemeCatalog.globalMemes.size}종", MemeCatalog.globalMemes.size >= 30)
        assertTrue("전체 ${MemeCatalog.memes.size}종", MemeCatalog.memes.size >= 90)
        assertEquals(
            MemeCatalog.memes.size,
            MemeCatalog.koreanMemes.size + MemeCatalog.globalMemes.size,
        )
    }

    @Test
    fun `국가로 나누면 그쪽 짤만 나온다`() {
        assertTrue(MemeCatalog.byCountry(MemeCountry.KOREA).all { it.country == MemeCountry.KOREA })
        assertTrue(MemeCatalog.byCountry(MemeCountry.GLOBAL).all { it.country == MemeCountry.GLOBAL })
        assertEquals(MemeCatalog.koreanMemes.size, MemeCatalog.byCountry(MemeCountry.KOREA).size)
    }

    @Test
    fun `분류로 거르면 그 분류만 나온다`() {
        val angry = MemeCatalog.byCategory(MemeCategories.K_ANGRY)
        assertTrue(angry.isNotEmpty())
        assertTrue(angry.all { it.category == MemeCategories.K_ANGRY })

        val globalGaming = MemeCatalog.byCategory(MemeCategories.G_GAMING, MemeCountry.GLOBAL)
        assertTrue(globalGaming.isNotEmpty())
        assertTrue(globalGaming.all { it.category == MemeCategories.G_GAMING })

        // 모르는 분류 이름이면 그 국가 전체를 준다(빈 화면 대신).
        assertEquals(
            MemeCatalog.koreanMemes.size,
            MemeCatalog.byCategory("없는 분류", MemeCountry.KOREA).size,
        )
    }

    @Test
    fun `카테고리 찾기는 대소문자와 공백을 무시한다`() {
        assertEquals(MemeCategories.G_REACTION, MemeCategories.find(" reaction MEME ")?.label)
        assertEquals(MemeCategories.K_WORK, MemeCategories.find("직장인 밈")?.label)
        assertNull(MemeCategories.find("없는 분류"))
        assertNull(MemeCategories.find(null))
        assertTrue(MemeCategories.isCategory("화남 밈"))
        assertFalse(MemeCategories.isCategory("화남"))
    }

    @Test
    fun `인기 목록은 인기 점수 내림차순이다`() {
        val popular = MemeCatalog.popular(20)
        assertEquals(20, popular.size)
        for (i in 1 until popular.size) {
            assertTrue(popular[i - 1].popularity >= popular[i].popularity)
        }
        assertTrue(MemeCatalog.popular(0).isEmpty())
    }

    @Test
    fun `비슷한 밈은 자기 자신을 빼고 같은 분류를 먼저 준다`() {
        val meme = MemeCatalog.find("chicken-party")!!
        val similar = MemeCatalog.similarTo(meme, limit = 6)
        assertTrue(similar.isNotEmpty())
        assertTrue(similar.none { it.id == meme.id })
        assertEquals(MemeCategories.K_DAILY, similar.first().category)
        assertEquals(6, similar.size)
    }

    @Test
    fun `짤마다 모델 필수 필드가 채워져 있다`() {
        for (meme in MemeCatalog.memes) {
            assertTrue("${meme.id}: 제목", meme.title.isNotBlank())
            assertTrue("${meme.id}: 자막", meme.caption.isNotBlank())
            assertTrue("${meme.id}: 분류", meme.category.isNotBlank())
            assertTrue("${meme.id}: 태그", meme.tags.isNotEmpty())
            assertTrue("${meme.id}: 이모지", meme.emoji.isNotBlank())
            assertTrue("${meme.id}: 인기", meme.popularity in 0..100)
            assertTrue("${meme.id}: 생성시각", meme.createdAt > 0L)
            assertTrue("${meme.id}: 즐겨찾기 수", meme.favorites >= 0)
            assertTrue("${meme.id}: 사용 횟수", meme.usageCount >= 0)
            // 샘플은 모두 앱이 직접 그리는 이미지라 온라인 주소가 비어 있다.
            assertNull(meme.imageUrl)
        }
    }

    @Test
    fun `국가 값은 저장값과 표시 이름 모두로 찾는다`() {
        assertEquals(MemeCountry.KOREA, MemeCountry.of("Korea"))
        assertEquals(MemeCountry.GLOBAL, MemeCountry.of("Global"))
        assertEquals(MemeCountry.GLOBAL, MemeCountry.of("해외"))
        assertEquals(MemeCountry.KOREA, MemeCountry.of("한국"))
        assertEquals(MemeCountry.KOREA, MemeCountry.of(null))
        assertEquals(MemeCountry.KOREA, MemeCountry.of("모르는 값"))
        assertNotNull(MemeCatalog.find("g-lol")?.countryLabel)
    }
}
