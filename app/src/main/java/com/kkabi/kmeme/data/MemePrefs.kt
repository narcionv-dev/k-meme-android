package com.kkabi.kmeme.data

import android.content.Context

/**
 * 앱 설정값(즐겨찾기·최근 사용·오버레이 상태)을 기기에 저장한다.
 *
 * 입력창에서 읽은 문장은 여기에 절대 저장하지 않는다. 여기 남는 것은 짤 id 뿐이다.
 */
class MemePrefs private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** 즐겨찾기한 짤 id. */
    val favorites: Set<String>
        get() = prefs.getStringSet(KEY_FAVORITES, null)?.toSet() ?: emptySet()

    /** 최근 사용한 짤 id(최근 것이 앞). */
    val recents: List<String>
        get() = prefs.getString(KEY_RECENTS, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    fun isFavorite(id: String): Boolean = id in favorites

    /** 즐겨찾기 상태를 뒤집고, 뒤집은 뒤의 상태를 준다. */
    fun toggleFavorite(id: String): Boolean {
        val current = favorites.toMutableSet()
        val nowFavorite = if (current.contains(id)) {
            current.remove(id)
            false
        } else {
            current.add(id)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITES, current).apply()
        return nowFavorite
    }

    /** 짤을 썼다고 기록한다(클립보드 복사·공유·추천 탭에서 열기). */
    fun markUsed(id: String) {
        if (id.isBlank()) return
        val updated = ArrayList<String>(MAX_RECENTS)
        updated += id
        for (existing in recents) {
            if (existing != id && updated.size < MAX_RECENTS) updated += existing
        }
        prefs.edit().putString(KEY_RECENTS, updated.joinToString(SEPARATOR)).apply()
    }

    /** 추천 오버레이를 자동으로 띄울지. */
    var overlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY_ENABLED, value).apply()

    var overlayCollapsed: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_COLLAPSED, false)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY_COLLAPSED, value).apply()

    var overlayX: Int
        get() = prefs.getInt(KEY_OVERLAY_X, -1)
        set(value) = prefs.edit().putInt(KEY_OVERLAY_X, value).apply()

    var overlayY: Int
        get() = prefs.getInt(KEY_OVERLAY_Y, -1)
        set(value) = prefs.edit().putInt(KEY_OVERLAY_Y, value).apply()

    /** "닫기"를 눌렀을 때 잠깐 띄우지 않기 위한 시각(밀리초). 0이면 잠금 없음. */
    var overlaySuppressedUntil: Long
        get() = prefs.getLong(KEY_OVERLAY_SUPPRESSED_UNTIL, 0L)
        set(value) = prefs.edit().putLong(KEY_OVERLAY_SUPPRESSED_UNTIL, value).apply()

    /** 지금은 띠를 띄우지 않아야 하는 순간인지. */
    fun isOverlaySuppressed(now: Long = System.currentTimeMillis()): Boolean =
        now < overlaySuppressedUntil

    companion object {
        private const val NAME = "kmeme_prefs"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_RECENTS = "recents"
        private const val KEY_OVERLAY_ENABLED = "overlay_enabled"
        private const val KEY_OVERLAY_COLLAPSED = "overlay_collapsed"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        private const val KEY_OVERLAY_SUPPRESSED_UNTIL = "overlay_suppressed_until"
        private const val SEPARATOR = "|"
        private const val MAX_RECENTS = 20

        @Volatile
        private var instance: MemePrefs? = null

        fun of(context: Context): MemePrefs =
            instance ?: synchronized(this) {
                instance ?: MemePrefs(context).also { instance = it }
            }
    }
}
