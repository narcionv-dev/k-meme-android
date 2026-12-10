package com.kkabi.kmeme.service

import com.kkabi.kmeme.core.MemeSuggestion
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 오버레이 서비스가 보여 줄 추천을 담아 두는 메모리 통로.
 *
 * 밈 키보드·패널에서 고른 추천 목록을 [MemeOverlayService] 에 넘기고, 서비스는 이 목록으로 띠를 채운다.
 * 입력 문장은 담지 않고 앱 안에서만 도는 통로라 바깥으로 나가는 데이터가 없다.
 */
object MemeSuggestionBus {

    /** 추천 결과 묶음. 입력 문장 자체는 담지 않는다(개인정보 보호). */
    data class Update(val suggestions: List<MemeSuggestion>)

    fun interface Listener {
        fun onUpdate(update: Update)
    }

    private val listeners = CopyOnWriteArrayList<Listener>()

    @Volatile
    var latest: Update? = null
        private set

    /** 구독을 시작한다. 이미 받아 둔 추천이 있으면 바로 한 번 준다. */
    fun register(listener: Listener) {
        if (!listeners.contains(listener)) listeners += listener
        latest?.let { listener.onUpdate(it) }
    }

    fun unregister(listener: Listener) {
        listeners -= listener
    }

    fun publish(update: Update) {
        latest = update.takeIf { it.suggestions.isNotEmpty() }
        for (listener in listeners) {
            runCatching { listener.onUpdate(update) }
        }
    }

    /** 추천할 짤이 없을 때(입력이 지워졌거나 비밀번호 칸일 때) 띠를 닫는다. */
    fun clear() {
        latest = null
        for (listener in listeners) {
            runCatching { listener.onUpdate(Update(emptyList())) }
        }
    }
}
