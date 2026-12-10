package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 인터넷 응답(JSON)을 짤로 바꾸는 규칙과, 성인물·중복 정리를 확인한다.
 * 응답 모양은 실제 API 를 curl 로 받아 보고 줄인 것이다.
 */
class WebMemeParserTest {

    private val imgflipJson = """
        {"success":true,"data":{"memes":[
          {"id":"181913649","name":"Drake Hotline Bling","url":"https://i.imgflip.com/30b1gx.jpg","width":1200,"height":1200,"box_count":2,"captions":1595500},
          {"id":"87743020","name":"Two Buttons","url":"https://i.imgflip.com/1g8my4.jpg","width":600,"height":908,"box_count":3,"captions":1236500},
          {"id":"1","name":"Monday Morning","url":"https://i.imgflip.com/monday.jpg","width":600,"height":600,"box_count":2,"captions":100},
          {"id":"2","name":"Nude beach fail","url":"https://i.imgflip.com/nude.jpg","width":600,"height":600,"box_count":2,"captions":10}
        ]}}
    """.trimIndent()

    private val memegenJson = """
        [{"id":"drake","name":"Drake","lines":2,"blank":"https://api.memegen.link/images/drake.jpg",
          "source":"https://knowyourmeme.com/memes/drakeposting","keywords":["drake","hotline","no"]},
         {"id":"success","name":"Success Kid","lines":2,"blank":"https://api.memegen.link/images/success.jpg",
          "source":"https://knowyourmeme.com/memes/success-kid","keywords":["success","victory"]}]
    """.trimIndent()

    private val openverseJson = """
        {"result_count":3,"results":[
          {"id":"ea121e5d-f06a-4f7d-9890-0a0c0dbe6e1b","title":"꼴보기 싫은 분야 짤",
           "url":"https://live.staticflickr.com/5127/5373907658_30c83528ca_b.jpg",
           "thumbnail":"https://api.openverse.org/v1/images/ea121e5d/thumb/",
           "creator":"yonghokim","license":"by-sa","license_version":"2.0",
           "foreign_landing_url":"https://www.flickr.com/photos/33793692@N00/5373907658",
           "source":"flickr","mature":false},
          {"id":"mature-1","title":"늦은 밤 짤","url":"https://example.com/x.jpg","mature":true},
          {"id":"adult-1","title":"nsfw photo of the day","url":"https://example.com/y.jpg","mature":false}
        ]}
    """.trimIndent()

    @Test
    fun `Imgflip 템플릿을 짤로 바꾼다`() {
        val memes = WebMemeParser.imgflipTemplates(imgflipJson, now = 1_700_000_000_000L)
        // 성인물 낱말이 든 템플릿은 빠진다.
        assertEquals(3, memes.size)
        val drake = memes.first { it.id == "web-imgflip-181913649" }
        assertEquals("Drake Hotline Bling", drake.title)
        assertEquals("https://i.imgflip.com/30b1gx.jpg", drake.imageUrl)
        assertTrue(drake.isOnline)
        assertEquals(WebMemeParser.SOURCE_IMGFLIP, drake.source)
        assertTrue(drake.sourceUrl.contains("181913649"))
        assertEquals(1_700_000_000L, drake.createdAt)
    }

    @Test
    fun `memegen 템플릿을 짤로 바꾼다`() {
        val memes = WebMemeParser.memegenTemplates(memegenJson)
        assertEquals(2, memes.size)
        val success = memes.first { it.id == "web-memegen-success" }
        assertEquals("Success Kid", success.title)
        assertEquals("https://api.memegen.link/images/success.jpg", success.imageUrl)
        assertTrue(success.keywords.contains("victory"))
    }

    @Test
    fun `Openverse 결과는 작가와 라이선스를 함께 담고 성인물은 뺀다`() {
        val memes = WebMemeParser.openverseImages(openverseJson)
        assertEquals(1, memes.size)
        val meme = memes.first()
        assertEquals("꼴보기 싫은 분야 짤", meme.title)
        assertEquals(MemeCountry.KOREA, meme.country)
        assertEquals("yonghokim", meme.credit)
        assertEquals("by-sa 2.0", meme.license)
        assertEquals("https://api.openverse.org/v1/images/ea121e5d/thumb/", meme.imageUrl)
        assertTrue(meme.sourceUrl.startsWith("https://www.flickr.com"))
    }

    @Test
    fun `위험한 주소는 걸러진다`() {
        val json = """
            {"results":[{"id":"x","title":"cat","url":"https://www.pornhub.com/a.jpg","thumbnail":"https://www.pornhub.com/a.jpg","mature":false}]}
        """.trimIndent()
        assertTrue(WebMemeParser.openverseImages(json).isEmpty())
    }

    @Test
    fun `빈 응답이나 오류 페이지는 빈 목록`() {
        assertTrue(WebMemeParser.imgflipTemplates(null).isEmpty())
        assertTrue(WebMemeParser.imgflipTemplates("<html>403</html>").isEmpty())
        assertTrue(WebMemeParser.memegenTemplates("{}").isEmpty())
        assertTrue(WebMemeParser.openverseImages("{\"results\":[]}").isEmpty())
    }

    @Test
    fun `한국어 검색어는 영어 밈 낱말로 이어 준다`() {
        assertTrue(WebMemeParser.englishHints("퇴근하고 싶다").containsAll(listOf("work", "office", "monday")))
        assertTrue(WebMemeParser.englishHints("고양이 짤").contains("cat"))
        assertTrue(WebMemeParser.englishHints("funny cat").containsAll(listOf("funny", "cat")))
        assertTrue(WebMemeParser.englishHints("").isEmpty())
    }

    @Test
    fun `템플릿 검색은 검색어가 맞는 것을 앞에 둔다`() {
        val templates = WebMemeParser.imgflipTemplates(imgflipJson)
        val monday = WebMemeParser.searchTemplates(templates, "월요일 출근", limit = 5)
        assertEquals("Monday Morning", monday.first().title)

        val drake = WebMemeParser.searchTemplates(templates, "drake", limit = 5)
        assertEquals("Drake Hotline Bling", drake.first().title)
    }

    @Test
    fun `맞는 템플릿이 없으면 인기순으로 준다`() {
        val templates = WebMemeParser.imgflipTemplates(imgflipJson)
        val result = WebMemeParser.searchTemplates(templates, "zzzz", limit = 2)
        assertEquals(2, result.size)
        assertEquals("Drake Hotline Bling", result.first().title)
    }

    @Test
    fun `여러 소스 결과는 같은 그림이나 제목을 한 번만 남긴다`() {
        val a = Meme(
            id = "a", title = "같은 제목", situation = "", tags = emptyList(), caption = "",
            imageUrl = "https://example.com/x.jpg?utm=1",
        )
        val b = a.copy(id = "b")
        val c = a.copy(id = "c", title = "다른 제목", imageUrl = "https://example.com/y.jpg")
        val merged = WebMemeParser.merge(listOf(a), listOf(b, c))
        assertEquals(listOf("a", "c"), merged.map { it.id })
    }

    @Test
    fun `출처 표시가 비면 인터넷으로 채운다`() {
        val online = Meme(id = "o", title = "t", situation = "", tags = emptyList(), caption = "", imageUrl = "https://x/y.jpg")
        assertEquals("인터넷", online.sourceLabel)
        val local = Meme(id = "l", title = "t", situation = "", tags = emptyList(), caption = "")
        assertFalse(local.isOnline)
        assertEquals("", local.sourceLabel)
    }

    @Test
    fun `HTML 태그와 엔티티를 걷어 낸다`() {
        assertEquals("Ochre Jelly & co", WebMemeParser.cleanText("<a href=\"x\">Ochre Jelly</a> &amp; co"))
    }
}
