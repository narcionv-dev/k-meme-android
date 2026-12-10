package com.kkabi.kmeme.data

import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeJson

/**
 * 인터넷에서 찾은 짤의 정보를 기기에 남긴다.
 *
 * 앱 안 카탈로그(160종)에 없는 짤은 즐겨찾기·최근 사용에 id 만 남으면 다시 보여 줄 수 없다.
 * 그래서 검색·복사·즐겨찾기로 만난 인터넷 짤의 제목·이미지 주소·출처를 SharedPreferences 에
 * 작은 JSON 배열로 저장해 두고, 보관함·상세 화면이 이 목록에서 찾는다.
 *
 * 이미지 파일 자체는 [com.kkabi.kmeme.image.RemoteMemeImageLoader] 가 cacheDir 에 따로 캐시한다.
 * 여기 남는 것은 글자 정보뿐이고, [MAX_ENTRIES] 개를 넘으면 오래된 것부터 지운다.
 */
class RemoteMemeStore(private val prefs: MemePrefs) {

    /** 지금 저장된 인터넷 짤(최근 것이 앞). */
    fun all(): List<Meme> = MemeJson.decodeList(prefs.onlineMemesJson)

    fun find(id: String): Meme? = all().firstOrNull { it.id == id }

    /** id 여러 개를 저장된 순서대로 찾는다(없는 것은 건너뛴다). */
    fun byIds(ids: List<String>): List<Meme> {
        if (ids.isEmpty()) return emptyList()
        val stored = all().associateBy { it.id }
        return ids.mapNotNull { stored[it] }
    }

    /** 새로 만난 인터넷 짤을 기억한다(이미 있으면 앞으로 올린다). */
    fun remember(memes: List<Meme>) {
        val incoming = memes.filter { it.isOnline }
        if (incoming.isEmpty()) return
        val incomingIds = incoming.map { it.id }.toSet()
        val updated = ArrayList<Meme>(minOf(MAX_ENTRIES, incoming.size + all().size))
        updated += incoming.distinctBy { it.id }
        for (existing in all()) {
            if (updated.size >= MAX_ENTRIES) break
            if (existing.id !in incomingIds) updated += existing
        }
        prefs.onlineMemesJson = MemeJson.encodeList(updated)
    }

    /** 저장된 인터넷 짤 정보를 모두 지운다(이미지 캐시는 따로 지운다). */
    fun clear() {
        prefs.onlineMemesJson = null
    }

    companion object {
        /** 너무 많이 쌓이지 않게 120개까지만 남긴다(JSON 40KB 남짓). */
        const val MAX_ENTRIES = 120
    }
}
