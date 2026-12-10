package com.kkabi.kmeme.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kkabi.kmeme.core.LocalMemeSource
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeRepository
import com.kkabi.kmeme.core.MemeSource
import com.kkabi.kmeme.core.OnlinePolicies
import com.kkabi.kmeme.data.MemePrefs
import com.kkabi.kmeme.data.NetStatus
import com.kkabi.kmeme.data.OnlineSearchOutcome
import com.kkabi.kmeme.data.RemoteMemeStore
import com.kkabi.kmeme.data.WebMemeSource
import com.kkabi.kmeme.image.MemeGallery
import com.kkabi.kmeme.image.MemeShare
import com.kkabi.kmeme.image.RemoteMemeImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 인터넷 검색 화면이 보는 상태.
 *
 * 검색은 [MemeAppState.searchOnline] 이 백그라운드에서 돌리고, 화면은 이 값만 다시 그린다.
 */
@Stable
class OnlineSearchState {

    /** 지금 결과가 어느 검색어의 것인지. */
    var query by mutableStateOf("")

    var loading by mutableStateOf(false)
        private set

    /** 인터넷에서 찾은 짤(템플릿 + 이미지, 중복 없이). */
    var memes by mutableStateOf<List<Meme>>(emptyList())
        private set

    /** 실패·빈 결과·데이터 절약 안내. 화면에 그대로 보여 준다. */
    var notices by mutableStateOf<List<String>>(emptyList())
        private set

    /** 데이터 절약 모드로 자동 검색을 건너뛰었을 때의 안내. */
    var skipped by mutableStateOf<String?>(null)
        private set

    /** 템플릿을 미리 받아 둔 캐시로 보여 주는 중인지(오프라인). */
    var fromCache by mutableStateOf(false)
        private set

    /** 한 번이라도 검색을 마쳤는지(빈 화면 안내에 쓴다). */
    var searched by mutableStateOf(false)
        private set

    internal fun start(query: String) {
        this.query = query
        loading = true
        skipped = null
        notices = emptyList()
    }

    internal fun finish(outcome: OnlineSearchOutcome) {
        loading = false
        searched = true
        memes = outcome.memes
        notices = outcome.notices
        fromCache = outcome.fromCache
        skipped = null
    }

    internal fun fail(query: String, reason: String, remembered: List<Meme> = emptyList()) {
        loading = false
        searched = true
        this.query = query
        memes = remembered
        notices = listOf(reason)
        skipped = null
    }

    internal fun skip(reason: String) {
        loading = false
        skipped = reason
    }

    internal fun reset() {
        query = ""
        loading = false
        memes = emptyList()
        notices = emptyList()
        skipped = null
        fromCache = false
        searched = false
    }
}

/**
 * 화면들이 함께 쓰는 상태 묶음.
 *
 * 즐겨찾기·최근 사용·설정값을 [MemePrefs] 에 그대로 저장하고, 화면이 바로 다시 그려지도록
 * Compose 상태로도 들고 있다. 한 곳에서만 바꾸면 모든 화면이 같은 값을 본다.
 *
 * 인터넷 검색([searchOnline])도 여기서 돌린다. 화면(검색)은 검색어만 넘기고 결과는
 * [online] 을 보면 된다.
 */
@Stable
class MemeAppState(
    private val context: Context,
    val prefs: MemePrefs,
    private val catalogSource: MemeSource = LocalMemeSource,
) {
    /** 화면 밖 작업(인터넷 검색·이미지 받기)을 돌리는 범위. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 앱 안 카탈로그 보관소(한 번 읽은 목록은 기억한다). */
    val repository = MemeRepository(catalogSource)

    /** 인터넷에서 찾은 짤의 정보(즐겨찾기·최근 사용에서 다시 찾기). */
    val remoteStore = RemoteMemeStore(prefs)

    /** 인터넷 밈 검색 소스. */
    val webSource = WebMemeSource()

    /** 인터넷 검색 상태(검색 화면이 본다). */
    val online = OnlineSearchState()

    private var onlineJob: Job? = null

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

    /** 지금 Wi-Fi 에 붙어 있는지(데이터 절약 모드에서 자동 검색·이미지 로딩 판단). */
    var wifiAvailable by mutableStateOf(isOnWifi(context))
        private set

    /** 네트워크가 붙어 있는지. */
    var networkAvailable by mutableStateOf(isConnected(context))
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

    /** 앱 안 카탈로그 전체(리포지터리가 기억한 목록). */
    fun catalog(): List<Meme> = repository.cached() ?: MemeCatalog.memes

    /** id 로 짤을 찾는다(앱 안 카탈로그 → 저장해 둔 인터넷 짤 순서). */
    fun findMeme(id: String): Meme? = repository.cached()?.firstOrNull { it.id == id }
        ?: MemeCatalog.find(id)
        ?: remoteStore.find(id)

    /** 즐겨찾기한 짤(앱 안 + 인터넷). */
    fun favoriteMemes(): List<Meme> {
        val local = MemeCatalog.memes.filter { it.id in favorites }
        val localIds = local.map { it.id }.toSet()
        val online = remoteStore.byIds(favorites.toList()).filter { it.id !in localIds }
        return local + online
    }

    /** 최근 사용한 짤(앱 안 + 인터넷, 최근 순서 그대로). */
    fun recentMemes(): List<Meme> {
        val byId = (MemeCatalog.byIds(recents) + remoteStore.byIds(recents)).associateBy { it.id }
        if (byId.isEmpty()) return emptyList()
        return recents.mapNotNull { byId[it] }
    }

    /** 인터넷 이미지를 바로 받아도 되는 상태인지(설정·데이터 절약·Wi-Fi). */
    fun shouldAutoLoadImage(meme: Meme): Boolean {
        if (!imageAutoLoad) return false
        if (!meme.isOnline) return true
        return OnlinePolicies.autoLoadImageAllowed(true, dataSaver, wifiAvailable)
    }

    fun toggleFavorite(meme: Meme) {
        prefs.toggleFavorite(meme.id)
        favorites = prefs.favorites
        val nowFavorite = meme.id in favorites
        if (nowFavorite && meme.isOnline) remoteStore.remember(listOf(meme))
        toast(if (nowFavorite) "❤️ 즐겨찾기에 담았어요" else "즐겨찾기에서 뺐어요")
    }

    fun isFavorite(meme: Meme): Boolean = meme.id in favorites

    /**
     * 클립보드에 복사하고 최근 사용에 남긴다.
     *
     * 앱 안에서 그린 짤은 바로 복사된다. 인터넷 짤은 그림을 먼저 받아야 해서 화면 밖에서
     * 받은 뒤 복사하고, 그동안 상태 표시(토스트)로 알려 준다.
     *
     * @return 복사를 시작했으면 true.
     */
    fun copy(meme: Meme): Boolean {
        rememberIfOnline(meme)
        if (!meme.isOnline) {
            val ok = MemeShare.copyToClipboard(context, meme)
            recents = prefs.recents
            return ok
        }
        val warm = RemoteMemeImageLoader.cached(context, meme) != null
        if (!warm) toast("인터넷에서 짤을 받는 중이에요…")
        scope.launch {
            val ok = MemeShare.copyToClipboardSuspending(context, meme)
            recents = prefs.recents
            if (!ok) toast("인터넷에서 짤을 받지 못했어요. 연결을 확인해 주세요")
        }
        return true
    }

    /** 공유 시트를 연다(인터넷 짤은 그림을 받은 뒤). */
    fun share(meme: Meme) {
        rememberIfOnline(meme)
        if (!meme.isOnline) {
            MemeShare.share(context, meme)
            recents = prefs.recents
            return
        }
        scope.launch {
            if (MemeShare.shareSuspending(context, meme)) recents = prefs.recents
        }
    }

    /** 갤러리에 저장한다(인터넷 짤은 그림을 받은 뒤). */
    fun saveToGallery(meme: Meme) {
        rememberIfOnline(meme)
        if (!meme.isOnline) {
            saveLocalToGallery(meme)
            return
        }
        scope.launch {
            val uri = withContext(Dispatchers.IO) { MemeGallery.saveToGallerySuspending(context, meme) }
            if (uri != null) {
                recents = prefs.recents
                toast("갤러리에 저장했어요 (${MemeGallery.ALBUM})")
            } else {
                toast("인터넷에서 짤을 받지 못했어요. 연결을 확인해 주세요")
            }
        }
    }

    private fun saveLocalToGallery(meme: Meme) {
        val uri = MemeGallery.saveToGallery(context, meme)
        if (uri != null) {
            recents = prefs.recents
            toast("갤러리에 저장했어요 (${MemeGallery.ALBUM})")
        } else {
            toast("저장하지 못했어요. 저장 공간을 확인해 주세요")
        }
    }

    fun markUsed(meme: Meme) {
        rememberIfOnline(meme)
        prefs.markUsed(meme.id)
        recents = prefs.recents
    }

    private fun rememberIfOnline(meme: Meme) {
        if (meme.isOnline) remoteStore.remember(listOf(meme))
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

    /** Wi-Fi·네트워크 상태를 다시 읽는다(검색·설정 화면에서 부른다). */
    fun refreshConnectivity() {
        wifiAvailable = isOnWifi(context)
        networkAvailable = isConnected(context)
    }

    /** 저장해 둔 인터넷 이미지 캐시를 비운다. */
    fun clearOnlineImageCache() {
        RemoteMemeImageLoader.clear(context)
        toast("인터넷 짤 이미지 캐시를 비웠어요")
    }

    // ─────────────────────────────────────────────────────── 인터넷 검색

    /**
     * 검색어 없이 인터넷 인기 템플릿(Imgflip·memegen)을 받아 둔다(🌐 탭 입구).
     * 오프라인이면 받아 둔 목록을 그대로 보여 준다.
     */
    fun loadOnlinePopular() {
        refreshConnectivity()
        if (online.loading) return
        online.start("")
        onlineJob?.cancel()
        onlineJob = scope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching { webSource.load() }.getOrElse { emptyList() }
            }
            if (online.query.isNotEmpty()) return@launch
            if (list.isEmpty()) {
                online.fail("", "인터넷 목록을 받지 못했어요. 연결을 확인해 주세요")
                return@launch
            }
            val popular = list.take(ONLINE_POPULAR_LIMIT)
            online.finish(OnlineSearchOutcome(memes = popular, notices = emptyList(), query = ""))
            remoteStore.remember(popular)
            val allowNetwork = OnlinePolicies.autoLoadImageAllowed(imageAutoLoad, dataSaver, wifiAvailable)
            RemoteMemeImageLoader.prefetch(
                context = context,
                memes = popular.take(12),
                px = OnlinePolicies.onlineThumbPx(dataSaver),
                allowNetwork = allowNetwork,
            )
        }
    }

    /**
     * 인터넷에서 밈을 찾는다.
     *
     * @param force 사용자가 [인터넷 검색] 버튼을 눌렀을 때 true. 데이터 절약·오프라인 제한도 무시하고 시도한다.
     */
    fun searchOnline(query: String, force: Boolean = false) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            if (force) loadOnlinePopular() else {
                onlineJob?.cancel()
                online.reset()
            }
            return
        }
        refreshConnectivity()
        if (!force && dataSaver && !wifiAvailable) {
            online.skip(OnlinePolicies.onlineHint(dataSaver = true, wifi = false))
            return
        }
        if (!force && !networkAvailable) {
            val remembered = remoteStore.all().take(12)
            online.fail(trimmed, "인터넷에 연결되어 있지 않아요. 저장해 둔 인터넷 짤만 보여 드려요", remembered)
            return
        }
        if (!force && trimmed == online.query && (online.loading || online.memes.isNotEmpty())) return

        online.start(trimmed)
        onlineJob?.cancel()
        onlineJob = scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { webSource.search(trimmed) }.getOrElse { error ->
                    OnlineSearchOutcome(
                        notices = listOf("인터넷 검색에 실패했어요 (${error.message ?: "알 수 없는 오류"})"),
                        query = trimmed,
                    )
                }
            }
            if (online.query != trimmed) return@launch
            online.finish(outcome)
            if (outcome.memes.isNotEmpty()) {
                remoteStore.remember(outcome.memes.take(RemoteMemeStore.MAX_ENTRIES))
                val allowNetwork = OnlinePolicies.autoLoadImageAllowed(imageAutoLoad, dataSaver, wifiAvailable)
                RemoteMemeImageLoader.prefetch(
                    context = context,
                    memes = outcome.memes.take(12),
                    px = OnlinePolicies.onlineThumbPx(dataSaver),
                    allowNetwork = allowNetwork,
                )
            }
        }
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 🌐 탭에서 한 번에 보여 주는 인기 템플릿 수. */
        const val ONLINE_POPULAR_LIMIT = 40

        /** 지금 Wi-Fi 에 붙어 있으면 true(데이터 절약 모드에서만 의미가 있다). */
        fun isOnWifi(context: Context): Boolean = NetStatus.isOnWifi(context)

        /** 네트워크가 붙어 있으면 true. */
        fun isConnected(context: Context): Boolean = NetStatus.isConnected(context)
    }
}
