package com.kkabi.kmeme.core

import com.kkabi.kmeme.data.FetchResult
import com.kkabi.kmeme.data.WebFetcher
import com.kkabi.kmeme.data.WebMemeSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 짤 목록 소스를 갈아 끼울 수 있는지(나중에 온라인 소스로 바꿀 때) 확인한다. */
class MemeRepositoryTest {

    @Test
    fun `기본 소스는 앱 카탈로그를 준다`() {
        runBlocking {
            val memes = MemeRepository().memes()
            assertEquals(MemeCatalog.memes.size, memes.size)
            assertEquals(MemeCatalog.memes.first().id, memes.first().id)
        }
    }

    @Test
    fun `한 번 읽은 목록은 다시 읽지 않는다`() {
        var loads = 0
        val source = object : MemeSource {
            override suspend fun load(): List<Meme> {
                loads += 1
                return MemeCatalog.memes.take(3)
            }
        }
        val repository = MemeRepository(source)
        runBlocking {
            repository.memes()
            repository.memes()
        }
        assertEquals(1, loads)

        repository.clear()
        runBlocking { repository.memes() }
        assertEquals(2, loads)
    }

    @Test
    fun `다른 소스를 넣어도 같은 인터페이스로 동작한다`() {
        val online = object : MemeSource {
            override suspend fun load(): List<Meme> = listOf(
                Meme(
                    id = "online-1",
                    title = "온라인 짤",
                    situation = "온라인",
                    tags = listOf("인터넷"),
                    caption = "나중에 붙일 소스",
                ),
            )
        }
        runBlocking {
            val memes = MemeRepository(online).memes()
            assertEquals(1, memes.size)
            assertTrue(memes.first().id.startsWith("online-"))
        }
    }

    @Test
    fun `인터넷 소스를 리포지터리에 끼우면 그대로 보인다`() = runBlocking {
        val fetcher = WebFetcher { url ->
            when {
                url.startsWith(WebMemeSource.IMGFLIP_URL) -> FetchResult.Ok(
                    """{"success":true,"data":{"memes":[{"id":"9","name":"Drake","url":"https://i.imgflip.com/9.jpg","captions":10}]}}""",
                )

                else -> FetchResult.Ok("[]")
            }
        }
        val repository = MemeRepository(WebMemeSource(fetcher = fetcher, clock = { 1_700_000_000_000L }))
        val online = repository.memes()
        assertEquals(1, online.size)
        assertTrue(online.first().isOnline)
        // 캐시가 채워졌다(화면이 기다리지 않고 바로 읽는다).
        assertEquals(1, repository.cached()?.size)
    }

    @Test
    fun `인터넷 결과와 내장 결과를 id 로 함께 찾을 수 있다`() {
        val online = Meme(
            id = "web-imgflip-1",
            title = "온라인",
            situation = "인터넷 검색",
            tags = emptyList(),
            caption = "온라인",
            imageUrl = "https://i.imgflip.com/1.jpg",
            source = WebMemeParser.SOURCE_IMGFLIP,
        )
        val all = WebMemeParser.merge(MemeCatalog.memes.take(2), listOf(online))
        assertEquals(3, all.size)
        assertEquals(online.id, all.last().id)
        assertEquals(MemeCatalog.memes.first().id, all.first().id)
    }
}
