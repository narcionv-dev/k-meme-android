package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 인터넷 짤 정보를 기기에 저장했다가 다시 읽는 변환(즐겨찾기·최근 사용 복원)을 확인한다.
 */
class MemeJsonTest {

    private val online = Meme(
        id = "web-ov-abc123",
        title = "퇴근 짤 \"따옴표\"",
        situation = "인터넷 검색",
        caption = "퇴근하고 싶다",
        tags = listOf("meme", "퇴근"),
        keywords = listOf("work"),
        category = WebMemeParser.ONLINE_CATEGORY,
        country = MemeCountry.KOREA,
        imageUrl = "https://api.openverse.org/v1/images/abc/thumb/",
        emoji = "🌐",
        popularity = 55,
        createdAt = 1_700_000_000L,
        source = WebMemeParser.SOURCE_OPENVERSE,
        sourceUrl = "https://openverse.example/abc",
        license = "by-sa 2.0",
        credit = "yonghokim",
        face = MemeFace.LAUGH,
        palette = MemePalette.MINT,
    )

    @Test
    fun `인터넷 짤을 저장했다 읽으면 같다`() {
        val text = MemeJson.encodeList(listOf(online))
        val restored = MemeJson.decodeList(text)
        assertEquals(1, restored.size)
        val meme = restored.first()
        assertEquals(online.id, meme.id)
        assertEquals(online.title, meme.title)
        assertEquals(online.imageUrl, meme.imageUrl)
        assertEquals(online.source, meme.source)
        assertEquals(online.sourceUrl, meme.sourceUrl)
        assertEquals(online.license, meme.license)
        assertEquals(online.credit, meme.credit)
        assertEquals(MemeCountry.KOREA, meme.country)
        assertEquals(MemeFace.LAUGH, meme.face)
        assertEquals(MemePalette.MINT, meme.palette)
        assertTrue(meme.isOnline)
    }

    @Test
    fun `깨진 문자열이나 빈 값은 빈 목록`() {
        assertTrue(MemeJson.decodeList(null).isEmpty())
        assertTrue(MemeJson.decodeList("").isEmpty())
        assertTrue(MemeJson.decodeList("[{\"noid\":1}]").isEmpty())
        assertTrue(MemeJson.decodeList("[{").isEmpty())
    }

    @Test
    fun `모르는 표정·팔레트·국가는 기본값으로 읽는다`() {
        val text = """[{"id":"x","title":"t","face":"NOPE","palette":"NOPE","country":"Mars"}]"""
        val meme = MemeJson.decodeList(text).single()
        assertEquals(MemeFace.SMILE, meme.face)
        assertEquals(MemePalette.YELLOW, meme.palette)
        assertEquals(MemeCountry.KOREA, meme.country)
        assertNull(meme.imageUrl)
    }

    @Test
    fun `여러 개를 순서대로 저장한다`() {
        val list = listOf(online, online.copy(id = "web-ov-def", title = "둘째"))
        val restored = MemeJson.decodeList(MemeJson.encodeList(list))
        assertEquals(listOf("web-ov-abc123", "web-ov-def"), restored.map { it.id })
    }
}
