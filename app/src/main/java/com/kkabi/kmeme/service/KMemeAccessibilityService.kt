package com.kkabi.kmeme.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.kkabi.kmeme.core.MemeMatcher
import com.kkabi.kmeme.data.MemePrefs

/**
 * 다른 앱(카카오톡·문자·메모 등)의 입력창을 지켜보다가, 입력 중인 문장에 어울리는 밈짤을 추천한다.
 *
 * 개인정보 보호 원칙
 * - 비밀번호 입력창(`isPassword`)은 읽지 않고 즉시 추천을 닫는다.
 * - 우리 앱(`com.kkabi.kmeme`)의 입력창은 무시한다(앱 안 테스트 상자는 스스로 처리한다).
 * - 읽은 문장은 그 자리에서 매칭에만 쓰고 버린다. 저장하지도, 네트워크로 보내지도 않는다.
 *   같은 문장을 두 번 처리하지 않도록 기억하는 것은 문자열이 아니라 해시값 하나뿐이다.
 */
class KMemeAccessibilityService : AccessibilityService() {

    companion object {
        /** 접근성 설정에서 켜져 실제로 연결된 상태인지(설정 화면 안내에 쓴다). */
        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private val prefs: MemePrefs by lazy { MemePrefs.of(this) }

    /** 직전에 처리한 문장의 해시. 문장 자체는 들고 있지 않는다. */
    private var lastQueryHash: Int = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        ensureOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED && type != AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            return
        }
        // 우리 앱 안에서 친 글은 앱이 직접 처리한다(자기 입력창을 두 번 읽지 않게).
        if (event.packageName?.toString() == packageName) return

        val source = event.source ?: return
        if (source.isPassword) {
            // 비밀번호 칸: 내용은 보지도, 남기지도 않는다.
            lastQueryHash = 0
            MemeSuggestionBus.clear()
            return
        }

        val text = source.text?.toString().orEmpty()
        val hash = text.hashCode()
        if (hash == lastQueryHash) return
        lastQueryHash = hash

        // 설정에서 "추천 밈 자동 표시"를 끄면 입력을 읽어도 띠를 띄우지 않는다.
        if (!prefs.autoSuggest) {
            MemeSuggestionBus.clear()
            return
        }

        if (text.count { it.isLetterOrDigit() } < MemeMatcher.MIN_INPUT_LENGTH) {
            MemeSuggestionBus.clear()
            return
        }

        val suggestions = MemeMatcher.suggest(text, prefs.recents, prefs.favorites)
        if (suggestions.isEmpty()) {
            MemeSuggestionBus.clear()
            return
        }

        ensureOverlay()
        MemeSuggestionBus.publish(MemeSuggestionBus.Update(suggestions))
    }

    override fun onInterrupt() {
        // 시스템이 접근성 연결을 끊었다. 띠만 닫는다.
        MemeSuggestionBus.clear()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isRunning = false
        MemeSuggestionBus.clear()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isRunning = false
        MemeSuggestionBus.clear()
        super.onDestroy()
    }

    /** 추천할 짤이 있을 때만 띠를 준비한다(권한이 없거나 사용자가 방금 닫았으면 띄우지 않는다). */
    private fun ensureOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        if (prefs.isOverlaySuppressed()) return
        MemeOverlayService.start(this)
    }
}
