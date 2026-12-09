package com.kkabi.kmeme.core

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
}
