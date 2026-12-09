package com.kkabi.kmeme.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.data.MemePrefs
import com.kkabi.kmeme.image.MemeGallery
import com.kkabi.kmeme.image.MemeShare

/**
 * 화면들이 함께 쓰는 상태 묶음.
 *
 * 즐겨찾기·최근 사용·설정값을 [MemePrefs] 에 그대로 저장하고, 화면이 바로 다시 그려지도록
 * Compose 상태로도 들고 있다. 한 곳에서만 바꾸면 모든 화면이 같은 값을 본다.
 */
@Stable
class MemeAppState(
    private val context: Context,
    val prefs: MemePrefs,
) {
    var favorites by mutableStateOf(prefs.favorites)
        private set

    var recents by mutableStateOf(prefs.recents)
        private set

    var preferKorean by mutableStateOf(prefs.preferKorean)
        private set

    var preferGlobal by mutableStateOf(prefs.preferGlobal)
        private set

    var autoSuggest by mutableStateOf(prefs.autoSuggest)
        private set

    var imageAutoLoad by mutableStateOf(prefs.imageAutoLoad)
        private set

    var dataSaver by mutableStateOf(prefs.dataSaver)
        private set

    /** 설정에서 고른 우선 추천 쪽(한국/해외/없음). */
    val preferredCountry: MemeCountry?
        get() = when {
            preferGlobal -> MemeCountry.GLOBAL
            preferKorean -> MemeCountry.KOREA
            else -> null
        }

    /** 목록 한 번에 보여 줄 카드 수. */
    val pageSize: Int
        get() = if (dataSaver) 12 else 30

    /** 썸네일 크기(px). 데이터 절약 모드에서는 작게. */
    val thumbnailSize: Int
        get() = if (dataSaver) 96 else 192

    fun toggleFavorite(meme: Meme) {
        prefs.toggleFavorite(meme.id)
        favorites = prefs.favorites
        val nowFavorite = meme.id in favorites
        toast(if (nowFavorite) "❤️ 즐겨찾기에 담았어요" else "즐겨찾기에서 뺐어요")
    }

    fun isFavorite(meme: Meme): Boolean = meme.id in favorites

    /** 클립보드에 복사하고 최근 사용에 남긴다. */
    fun copy(meme: Meme): Boolean {
        val ok = MemeShare.copyToClipboard(context, meme)
        recents = prefs.recents
        return ok
    }

    /** 공유 시트를 연다. */
    fun share(meme: Meme) {
        MemeShare.share(context, meme)
        recents = prefs.recents
    }

    /** 갤러리에 저장한다. */
    fun saveToGallery(meme: Meme): Boolean {
        val uri = MemeGallery.saveToGallery(context, meme)
        if (uri != null) {
            recents = prefs.recents
            toast("갤러리에 저장했어요 (${MemeGallery.ALBUM})")
            return true
        }
        toast("저장하지 못했어요. 저장 공간을 확인해 주세요")
        return false
    }

    fun markUsed(meme: Meme) {
        prefs.markUsed(meme.id)
        recents = prefs.recents
    }

    fun clearRecents() {
        prefs.clearRecents()
        recents = prefs.recents
        toast("최근 사용 기록을 지웠어요")
    }

    fun clearFavorites() {
        prefs.clearFavorites()
        favorites = prefs.favorites
        toast("즐겨찾기를 모두 비웠어요")
    }

    fun updatePreferKorean(value: Boolean) {
        prefs.preferKorean = value
        preferKorean = prefs.preferKorean
        preferGlobal = prefs.preferGlobal
    }

    fun updatePreferGlobal(value: Boolean) {
        prefs.preferGlobal = value
        preferGlobal = prefs.preferGlobal
        preferKorean = prefs.preferKorean
    }

    fun updateAutoSuggest(value: Boolean) {
        prefs.autoSuggest = value
        autoSuggest = value
    }

    fun updateImageAutoLoad(value: Boolean) {
        prefs.imageAutoLoad = value
        imageAutoLoad = value
    }

    fun updateDataSaver(value: Boolean) {
        prefs.dataSaver = value
        dataSaver = value
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
