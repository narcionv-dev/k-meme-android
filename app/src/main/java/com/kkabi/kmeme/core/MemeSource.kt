package com.kkabi.kmeme.core

/**
 * 짤 목록을 어디서 가져오는지.
 *
 * 지금은 [LocalMemeSource](앱에 들어 있는 카탈로그)만 있고, 나중에 온라인 짤 목록을 붙일 때
 * 이 인터페이스만 구현해서 [MemeRepository]에 넘기면 화면·매칭 코드는 그대로 쓴다.
 */
interface MemeSource {
    suspend fun load(): List<Meme>
}

/** 앱에 들어 있는 기본 카탈로그. 인터넷 없이도 바로 동작한다. */
object LocalMemeSource : MemeSource {
    override suspend fun load(): List<Meme> = MemeCatalog.memes
}

/**
 * 짤 목록 보관소. 한 번 읽은 목록은 기억해 두고 다시 쓰는다.
 * 화면은 이 클래스만 보면 되고, 소스를 바꿔도 화면 코드는 고치지 않는다.
 */
class MemeRepository(private val source: MemeSource = LocalMemeSource) {

    private var cache: List<Meme>? = null

    suspend fun memes(): List<Meme> {
        cache?.let { return it }
        val loaded = source.load()
        cache = loaded
        return loaded
    }

    /** 이미 읽어 둔 목록이 있으면 바로 준다(화면을 그릴 때 기다리지 않게). */
    fun cached(): List<Meme>? = cache

    fun clear() {
        cache = null
    }
}
