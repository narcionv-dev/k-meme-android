package com.kkabi.kmeme.data

import com.kkabi.kmeme.core.Meme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 인터넷 검색의 합치기·실패 처리·캐시 동작을 가짜 응답으로 확인한다(네트워크 없이).
 */
class WebMemeSourceTest {

    private val imgflip = """
        {"success":true,"data":{"memes":[
          {"id":"181913649","name":"Drake Hotline Bling","url":"https://i.imgflip.com/30b1gx.jpg","captions":1595500},
          {"id":"1","name":"Monday Morning","url":"https://i.imgflip.com/monday.jpg","captions":100},
          {"id":"2","name":"Two Buttons","url":"https://i.imgflip.com/buttons.jpg","captions":900}
        ]}}
    """.trimIndent()

    private val memegen = """
        [{"id":"drake","name":"Drake","blank":"https://api.memegen.link/images/drake.jpg","keywords":["drake"]},
         {"id":"success","name":"Success Kid","blank":"https://api.memegen.link/images/success.jpg","keywords":["success"]}]
    """.trimIndent()

    private val openverse = """
        {"results":[
          {"id":"ov-1","title":"퇴근 짤","thumbnail":"https://api.openverse.org/v1/images/ov-1/thumb/",
           "foreign_landing_url":"https://openverse.example/ov-1","creator":"maker","license":"by","license_version":"4.0","mature":false}
        ]}
    """.trimIndent()

    private class FakeFetcher(
        var imgflip: FetchResult,
        var memegen: FetchResult = FetchResult.Ok("[]"),
        var openverse: FetchResult = FetchResult.Ok("{\"results\":[]}"),
    ) : WebFetcher {
        var imgflipCalls = 0
        var openverseCalls = 0

        override suspend fun fetch(url: String): FetchResult = when {
            url.startsWith(WebMemeSource.IMGFLIP_URL) -> {
                imgflipCalls++
                imgflip
            }

            url.startsWith(WebMemeSource.MEMEGEN_URL) -> memegen
            url.startsWith("https://api.openverse.org") -> {
                openverseCalls++
                openverse
            }

            else -> FetchResult.Failed("HTTP 404")
        }
    }

    private fun source(fetcher: FakeFetcher, clock: () -> Long = { 1_700_000_000_000L }) =
        WebMemeSource(fetcher = fetcher, clock = clock)

    @Test
    fun `세 소스 결과를 합쳐 중복 없이 준다`() = runBlocking {
        val fetcher = FakeFetcher(
            imgflip = FetchResult.Ok(imgflip),
            memegen = FetchResult.Ok(memegen),
            openverse = FetchResult.Ok(openverse),
        )
        val outcome = source(fetcher).search("퇴근")
        assertTrue(outcome.memes.isNotEmpty())
        assertTrue(outcome.memes.any { it.id == "web-imgflip-1" })
        assertTrue(outcome.memes.any { it.id == "web-ov-ov1" })
        assertTrue(outcome.notices.isEmpty())
        assertFalse(outcome.fromCache)
        assertEquals(outcome.memes.map { it.id }.distinct().size, outcome.memes.size)
    }

    @Test
    fun `한 소스가 실패해도 나머지는 보여 주고 이유를 알린다`() = runBlocking {
        val fetcher = FakeFetcher(
            imgflip = FetchResult.Failed("HTTP 403"),
            memegen = FetchResult.Ok(memegen),
            openverse = FetchResult.Ok(openverse),
        )
        val outcome = source(fetcher).search("drake")
        assertTrue(outcome.memes.any { it.id == "web-memegen-drake" })
        assertTrue(outcome.memes.any { it.isOnline })
        assertTrue(outcome.notices.any { it.startsWith("Imgflip: HTTP 403") })
    }

    @Test
    fun `모두 실패하면 빈 결과와 안내를 준다`() = runBlocking {
        val fetcher = FakeFetcher(
            imgflip = FetchResult.Failed("인터넷에 연결되어 있지 않아요"),
            memegen = FetchResult.Failed("인터넷에 연결되어 있지 않아요"),
            openverse = FetchResult.Failed("인터넷에 연결되어 있지 않아요"),
        )
        val outcome = source(fetcher).search("퇴근")
        assertTrue(outcome.memes.isEmpty())
        assertEquals(3, outcome.notices.size)
    }

    @Test
    fun `한 번 받은 템플릿은 다시 요청하지 않는다`() = runBlocking {
        val fetcher = FakeFetcher(imgflip = FetchResult.Ok(imgflip))
        var now = 1_700_000_000_000L
        val source = source(fetcher) { now }
        source.search("drake")
        source.search("monday")
        assertEquals(1, fetcher.imgflipCalls)

        // 6시간이 지나면 다시 받는다.
        now += WebMemeSource.TEMPLATE_TTL_MS + 1
        source.search("success")
        assertEquals(2, fetcher.imgflipCalls)
    }

    @Test
    fun `오프라인이 되면 받아 둔 템플릿으로 보여 준다`() = runBlocking {
        val fetcher = FakeFetcher(imgflip = FetchResult.Ok(imgflip), memegen = FetchResult.Ok(memegen))
        var now = 1_700_000_000_000L
        val source = source(fetcher) { now }
        source.search("drake")

        // 캐시가 만료된 뒤 네트워크가 끊긴 상황
        now += WebMemeSource.TEMPLATE_TTL_MS + 1
        fetcher.imgflip = FetchResult.Failed("인터넷에 연결되어 있지 않아요")
        fetcher.memegen = FetchResult.Failed("인터넷에 연결되어 있지 않아요")
        fetcher.openverse = FetchResult.Failed("인터넷에 연결되어 있지 않아요")

        val outcome = source.search("drake")
        assertTrue(outcome.memes.isNotEmpty())
        assertTrue(outcome.fromCache)
        assertTrue(outcome.notices.any { it.contains("연결") })
    }

    @Test
    fun `검색어가 비면 아무것도 찾지 않는다`() = runBlocking {
        val fetcher = FakeFetcher(imgflip = FetchResult.Ok(imgflip))
        val outcome = source(fetcher).search("   ")
        assertTrue(outcome.memes.isEmpty())
        assertEquals(0, fetcher.imgflipCalls)
    }

    @Test
    fun `템플릿만 필요하면 사진 검색은 하지 않는다`() = runBlocking {
        val fetcher = FakeFetcher(
            imgflip = FetchResult.Ok(imgflip),
            memegen = FetchResult.Ok(memegen),
            openverse = FetchResult.Ok(openverse),
        )
        val outcome = source(fetcher).search("drake", includeImages = false)
        assertEquals(0, fetcher.openverseCalls)
        assertTrue(outcome.memes.all { !it.id.startsWith("web-ov-") })
    }

    @Test
    fun `결과 수를 제한한다`() = runBlocking {
        val fetcher = FakeFetcher(
            imgflip = FetchResult.Ok(imgflip),
            memegen = FetchResult.Ok(memegen),
            openverse = FetchResult.Ok(openverse),
        )
        val outcome = source(fetcher).search("drake", limit = 2)
        assertEquals(2, outcome.memes.size)
    }

    @Test
    fun `소스는 MemeSource 로도 쓸 수 있다`() = runBlocking {
        val fetcher = FakeFetcher(imgflip = FetchResult.Ok(imgflip), memegen = FetchResult.Ok(memegen))
        val memes: List<Meme> = source(fetcher).load()
        assertTrue(memes.isNotEmpty())
        assertTrue(memes.all { it.isOnline })
    }
}
