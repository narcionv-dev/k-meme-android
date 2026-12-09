package com.kkabi.kmeme.service

import com.kkabi.kmeme.core.MemeSuggestion
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 접근성 서비스(입력창 감시)와 오버레이 서비스(추천 띠 표시)를 잇는 다리.
 *
 * 접근성 서비스는 읽은 문장을 여기에 넘기고 곧바로 잊는다. 오버레이는 이 이벤트를 받아 띠를 띄운다.
 * 둘 다 앱 안에서만 도는 메모리 통로라 바깥으로 나가는 데이터가 없다.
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
