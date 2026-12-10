package com.kkabi.kmeme.data

import android.content.Context
import com.kkabi.kmeme.core.MemeCountry

/**
 * 앱 설정값(즐겨찾기·최근 사용·추천 설정·오버레이 상태)을 기기에 저장한다.
 *
 * 입력창에서 읽은 문장은 여기에 절대 저장하지 않는다. 여기 남는 것은 짤 id 와 켜고 끈 스위치뿐이다.
 */
class MemePrefs private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** 즐겨찾기한 짤 id. */
    val favorites: Set<String>
        get() = prefs.getStringSet(KEY_FAVORITES, null)?.toSet() ?: emptySet()

    /** 최근 사용한 짤 id(최근 것이 앞, 최대 [MAX_RECENTS]개). */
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

    /** 즐겨찾기를 모두 비운다. */
    fun clearFavorites() {
        prefs.edit().remove(KEY_FAVORITES).apply()
    }

    /** 짤을 썼다고 기록한다(클립보드 복사·공유·추천 탭에서 열기). 오래된 것부터 밀려난다. */
    fun markUsed(id: String) {
        if (id.isBlank()) return
        val updated = ArrayList<String>(MAX_RECENTS)
        updated += id
        for (existing in recents) {
            if (existing != id && updated.size < MAX_RECENTS) updated += existing
        }
        prefs.edit().putString(KEY_RECENTS, updated.joinToString(SEPARATOR)).apply()
    }

    /** 최근 사용 기록을 지운다. */
    fun clearRecents() {
        prefs.edit().remove(KEY_RECENTS).apply()
    }

    // ─────────────────────────────────────────────────────── 추천 설정

    /** 한국 밈 우선 추천([preferGlobal] 과 함께 켜지지 않는다). */
    var preferKorean: Boolean
        get() = prefs.getBoolean(KEY_PREFER_KOREAN, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PREFER_KOREAN, value).apply()
            if (value) prefs.edit().putBoolean(KEY_PREFER_GLOBAL, false).apply()
        }

    /** 해외 밈 우선 추천. */
    var preferGlobal: Boolean
        get() = prefs.getBoolean(KEY_PREFER_GLOBAL, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PREFER_GLOBAL, value).apply()
            if (value) prefs.edit().putBoolean(KEY_PREFER_KOREAN, false).apply()
        }

    /** 지금 설정이 가리키는 우선 추천 쪽. 둘 다 꺼져 있으면 null(가중치 없음). */
    val preferredCountry: MemeCountry?
        get() = when {
            preferGlobal -> MemeCountry.GLOBAL
            preferKorean -> MemeCountry.KOREA
            else -> null
        }

    /** 문장 분석 추천 띠를 자동으로 보여 줄지(설정의 "추천 밈 자동 표시"). */
    var autoSuggest: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SUGGEST, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SUGGEST, value).apply()

    /** 짤 이미지를 화면에 들어올 때 바로 그릴지. 끄면 눌러야 그린다. */
    var imageAutoLoad: Boolean
        get() = prefs.getBoolean(KEY_IMAGE_AUTO_LOAD, true)
        set(value) = prefs.edit().putBoolean(KEY_IMAGE_AUTO_LOAD, value).apply()

    /** 데이터 절약 모드: 썸네일을 작게 그리고 미리 만들지 않는다. */
    var dataSaver: Boolean
        get() = prefs.getBoolean(KEY_DATA_SAVER, false)
        set(value) = prefs.edit().putBoolean(KEY_DATA_SAVER, value).apply()

    /** 목록에서 한 번에 보여 주는 카드 수(데이터 절약 모드에서는 적게). */
    val pageSize: Int
        get() = if (dataSaver) 12 else 30

    /** 썸네일을 그리는 크기(px). 데이터 절약 모드에서는 절반. */
    val thumbnailSize: Int
        get() = if (dataSaver) 96 else 192

    // ─────────────────────────────────────────────────────── 오버레이 상태

    /** 추천 오버레이 위치 X(픽셀). -1 이면 아직 옮긴 적 없음. */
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

    // ─────────────────────────────────────────────────────── 인터넷 짤 기억

    /**
     * 인터넷에서 찾은 짤의 정보(제목·이미지 주소·출처)를 JSON 으로 저장한 값.
     * [com.kkabi.kmeme.data.RemoteMemeStore] 만 읽고 쓴다.
     */
    var onlineMemesJson: String?
        get() = prefs.getString(KEY_ONLINE_MEMES, null)
        set(value) {
            if (value.isNullOrBlank()) prefs.edit().remove(KEY_ONLINE_MEMES).apply()
            else prefs.edit().putString(KEY_ONLINE_MEMES, value).apply()
        }

    companion object {
        private const val NAME = "kmeme_prefs"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_RECENTS = "recents"
        private const val KEY_PREFER_KOREAN = "prefer_korean"
        private const val KEY_PREFER_GLOBAL = "prefer_global"
        private const val KEY_AUTO_SUGGEST = "auto_suggest"
        private const val KEY_IMAGE_AUTO_LOAD = "image_auto_load"
        private const val KEY_DATA_SAVER = "data_saver"
        private const val KEY_OVERLAY_X = "overlay_x"
        private const val KEY_OVERLAY_Y = "overlay_y"
        private const val KEY_ONLINE_MEMES = "online_memes"
        private const val KEY_OVERLAY_SUPPRESSED_UNTIL = "overlay_suppressed_until"
        private const val SEPARATOR = "|"

        /** 최근 사용은 최대 100개까지 남긴다(설정의 "최근 사용 기록 삭제"로 비운다). */
        const val MAX_RECENTS = 100

        @Volatile
        private var instance: MemePrefs? = null

        fun of(context: Context): MemePrefs =
            instance ?: synchronized(this) {
                instance ?: MemePrefs(context).also { instance = it }
            }
    }
}
