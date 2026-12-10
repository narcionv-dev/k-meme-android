package com.kkabi.kmeme.service

import android.content.ClipDescription
import android.content.Context
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeMatcher
import com.kkabi.kmeme.core.WebMemeParser
import com.kkabi.kmeme.data.MemePrefs
import com.kkabi.kmeme.data.NetStatus
import com.kkabi.kmeme.data.RemoteMemeStore
import com.kkabi.kmeme.data.WebMemeSource
import com.kkabi.kmeme.image.MemeImageRenderer
import com.kkabi.kmeme.image.MemeShare
import com.kkabi.kmeme.image.RemoteMemeImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 밈짤 전용 키보드(입력 방법, IME).
 *
 * 다른 앱의 입력창을 읽지 않는다(접근성 서비스를 쓰지 않는다). 대신 사용자가 키보드를
 * 이 키보드로 바꾸면, 어떤 앱에서든 키보드 자리에 밈짤 패널이 열린다.
 *
 * - 위쪽 검색줄: 문장·낱말로 앱 안 160종을 찾고, 필요하면 인터넷(Imgflip·memegen.link·Openverse)에서도 찾는다.
 * - 탭: 추천 / 한국 / 해외 / 인기 / ❤️ 즐겨찾기 / 🌐 인터넷.
 * - 짤을 한 번 탭하면 [InputConnection.commitContent] 로 **이미지를 바로 입력**한다
 *   (카카오톡·문자·디스코드·인스타 DM 등 이미지 붙여넣기를 지원하는 앱).
 * - 그 기능이 없는 앱이면 클립보드에 복사하고, "길게 눌러 붙여넣기"를 안내한다.
 * - 길게 누르면 클립보드 복사만 한다(자동 입력이 싫을 때).
 * - ⌫·␣·⏎ 키도 있어 밈을 넣으면서 글도 이어 쓸 수 있다.
 */
class KMemeInputMethodService : InputMethodService() {

    companion object {
        private const val GRID_HEIGHT_DP = 216
        private const val COLUMNS = 4
    }

    /** 키보드 안 탭. */
    private enum class ImTab(val label: String) {
        RECOMMEND("추천"),
        KOREA("한국🇰🇷"),
        GLOBAL("해외🌎"),
        POPULAR("인기🔥"),
        FAVORITES("❤️"),
        ONLINE("🌐 인터넷"),
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: MemePrefs
    private val remoteStore: RemoteMemeStore by lazy { RemoteMemeStore(prefs) }
    private val webSource = WebMemeSource()

    private lateinit var root: LinearLayout
    private lateinit var searchBar: TextView
    private lateinit var chipsRow: LinearLayout
    private lateinit var tabsRow: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var noticeView: TextView
    private lateinit var grid: GridView
    private val adapter = MemeAdapter()

    private var tab = ImTab.RECOMMEND
    private var query = ""
    private var onlineMemes: List<Meme> = emptyList()
    private var onlineNotices: List<String> = emptyList()
    private var onlineLoading = false
    private var lastOnlineQuery = ""

    /** 빠른 검색어(밈 키보드에서 바로 누를 수 있게). */
    private val quickQueries = listOf(
        "퇴근", "야근", "웃김", "화남", "놀람", "대박",
        "고양이", "강아지", "축하", "미안", "응원", "실수",
    )

    // ─────────────────────────────────────────────────────── 생명주기

    override fun onCreate() {
        super.onCreate()
        prefs = MemePrefs.of(this)
    }

    override fun onCreateInputView(): View {
        prefs = MemePrefs.of(this)
        setCandidatesViewShown(false)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PANEL_BG)
            setPadding(dp(6), dp(6), dp(6), dp(4))
        }

        root.addView(buildHeader())
        root.addView(buildSearchBar())
        root.addView(buildQuickChips())
        root.addView(buildTabsRow())
        root.addView(buildStatusLine())
        root.addView(buildGrid())
        root.addView(buildBottomBar())

        refresh()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        prefs = MemePrefs.of(this)
        // 비밀번호 칸에는 밈을 보여 주지 않고, 입력할 수 있는 다른 키보드로 넘기려 시도한다.
        if (info != null && isPasswordField(info)) {
            adapter.submit(emptyList())
            statusView.text = "🔒 비밀번호 칸입니다. [⌨ 키보드 전환]으로 다른 키보드를 쓰세요"
            noticeView.visibility = View.GONE
            switchToNextKeyboardQuietly()
            return
        }
        refresh()
    }

    /** 다른 키보드로 넘긴다(밈 키보드는 글자를 입력하는 키보드가 아니라서 비밀번호 칸에 부적합). */
    private fun switchToNextKeyboardQuietly() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            runCatching {
                if (shouldOfferSwitchingToNextInputMethod()) switchToNextInputMethod(false)
            }
        }
    }

    private fun isPasswordField(info: EditorInfo): Boolean {
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD

            InputType.TYPE_CLASS_NUMBER ->
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD

            else -> false
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }

    // ─────────────────────────────────────────────────────── 화면 만들기

    private fun buildHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            TextView(this).apply {
                text = "😂 밈짤"
                setTextColor(PANEL_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD))
            },
        )
        header.addView(
            TextView(this).apply {
                text = "  탭 = 짤 넣기 · 길게 = 복사"
                setTextColor(PANEL_DIM)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            },
        )
        header.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        header.addView(pill("⌨ 키보드 전환") { switchKeyboard() })
        header.addView(pill("앱 열기") { openApp() })
        header.addView(pill("닫기") { requestHideSelf(0) })
        return header
    }

    /**
     * 검색줄.
     *
     * 밈 키보드에는 문자 입력 엔진(한글 조합)이 없어 스스로 글자를 받을 수 없다.
     * 그래서 ①자주 쓰는 검색어 칩으로 바로 좁히고, ②직접 문장을 쓰고 싶으면 이 줄을 눌러
     * 앱의 검색 화면으로 넘긴다(거기서는 시스템 키보드로 자유롭게 쓸 수 있다).
     */
    private fun buildSearchBar(): View {
        searchBar = TextView(this).apply {
            setTextColor(PANEL_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBackground(PANEL_CHIP, dp(18), 0x11000000)
            isClickable = true
            setOnClickListener { openAppSearch() }
            updateSearchBar()
        }
        return searchBar
    }

    private fun updateSearchBar() {
        if (!::searchBar.isInitialized) return
        searchBar.text = if (query.isBlank()) {
            "🔍  밈 검색 — 눌러서 앱에서 찾기"
        } else {
            "🔍  \"$query\" · 눌러서 검색어 바꾸기"
        }
    }

    /** 자주 쓰는 검색어 칩(한 번 누르면 그 낱말로 바로 좁혀 준다). */
    private fun buildQuickChips(): View {
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, 0)
        }
        rebuildQuickChips()
        scroll.addView(chipsRow)
        return scroll
    }

    private fun rebuildQuickChips() {
        chipsRow.removeAllViews()
        chipsRow.addView(
            pill("\uC804\uCCB4", active = query.isBlank(), marginEnd = 4) {
                query = ""
                updateSearchBar()
                rebuildQuickChips()
                refresh()
            },
        )
        for (word in quickQueries) {
            chipsRow.addView(
                pill(word, active = query == word, marginEnd = 4) {
                    query = word
                    updateSearchBar()
                    rebuildQuickChips()
                    refresh()
                    maybeSearchOnline()
                },
            )
        }
    }

    private fun buildTabsRow(): View {
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        tabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        scroll.addView(tabsRow)
        rebuildTabs()
        return scroll
    }

    private fun rebuildTabs() {
        tabsRow.removeAllViews()
        for (item in ImTab.entries) {
            tabsRow.addView(
                pill(
                    label = item.label,
                    active = item == tab,
                    marginEnd = 4,
                ) {
                    tab = item
                    rebuildTabs()
                    when (item) {
                        ImTab.ONLINE -> runOnline(force = true)
                        else -> refresh()
                    }
                },
            )
        }
        tabsRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        tabsRow.addView(pill("🎲") { randomMeme() })
    }

    private fun buildStatusLine(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), dp(2))
        }
        statusView = TextView(this).apply {
            setTextColor(PANEL_DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        noticeView = TextView(this).apply {
            setTextColor(0xFFFFB4AB.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 2
            visibility = View.GONE
        }
        box.addView(statusView)
        box.addView(noticeView)
        return box
    }

    private fun buildGrid(): View {
        grid = GridView(this).apply {
            numColumns = COLUMNS
            horizontalSpacing = dp(4)
            verticalSpacing = dp(4)
            setPadding(0, dp(2), 0, dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(GRID_HEIGHT_DP),
            )
            adapter = this@KMemeInputMethodService.adapter
            setOnItemClickListener { _, _, position, _ ->
                this@KMemeInputMethodService.adapter.itemAt(position)?.let { commitMeme(it) }
            }
            setOnItemLongClickListener { _, _, position, _ ->
                this@KMemeInputMethodService.adapter.itemAt(position)?.let { copyOnly(it) }
                true
            }
        }
        return grid
    }

    private fun buildBottomBar(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(key("⌫") { sendKey(KeyEvent.KEYCODE_DEL) })
        row.addView(key("␣") { commitText(" ") })
        row.addView(key("⏎") { sendKey(KeyEvent.KEYCODE_ENTER) })
        row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        row.addView(pill("🌐 인터넷에서 찾기") {
            tab = ImTab.ONLINE
            rebuildTabs()
            runOnline(force = true)
        })
        return row
    }

    // ─────────────────────────────────────────────────────── 목록 채우기

    private fun refresh() {
        if (!::grid.isInitialized) return
        val q = query.trim()
        val local: List<Meme> = when (tab) {
            ImTab.RECOMMEND ->
                if (q.isEmpty()) MemeCatalog.popular(48) else MemeMatcher.search(q, limit = 60).map { it.meme }

            ImTab.KOREA ->
                if (q.isEmpty()) MemeCatalog.koreanMemes
                else MemeMatcher.search(q, country = MemeCountry.KOREA, limit = 60).map { it.meme }

            ImTab.GLOBAL ->
                if (q.isEmpty()) MemeCatalog.globalMemes
                else MemeMatcher.search(q, country = MemeCountry.GLOBAL, limit = 60).map { it.meme }

            ImTab.POPULAR -> MemeCatalog.popular(60)
            ImTab.FAVORITES -> favoritePool()
            ImTab.ONLINE -> emptyList()
        }

        val shown = when (tab) {
            ImTab.ONLINE -> onlineMemes
            ImTab.RECOMMEND -> WebMemeParser.merge(local, onlineMemes).take(80)
            else -> local
        }
        adapter.submit(shown)
        updateStatus(shown.size)
    }

    private fun favoritePool(): List<Meme> {
        val ids = prefs.favorites
        val local = MemeCatalog.memes.filter { it.id in ids }
        val localIds = local.map { it.id }.toSet()
        return local + remoteStore.byIds(ids.toList()).filter { it.id !in localIds }
    }

    private fun updateStatus(shownCount: Int) {
        if (!::statusView.isInitialized) return
        statusView.text = when {
            tab == ImTab.ONLINE && onlineLoading -> "인터넷에서 찾는 중…"
            tab == ImTab.ONLINE && onlineMemes.isEmpty() ->
                "인터넷에서 찾은 짤이 없어요. 위에 검색어를 넣어 보세요"

            tab == ImTab.ONLINE -> "🌐 인터넷 ${onlineMemes.size}개 · 탭 = 넣기"
            onlineLoading -> "인터넷에서도 찾는 중… · ${shownCount}개"
            onlineMemes.isNotEmpty() -> "🌐 인터넷 ${onlineMemes.size}개는 [🌐 인터넷] 탭에서 · ${shownCount}개"
            shownCount == 0 -> "맞는 짤이 없어요. 다른 낱말로 찾아보세요"
            else -> "${shownCount}개 · 탭 = 짤 넣기 · 길게 = 복사"
        }
        val notices = onlineNotices.take(2)
        noticeView.visibility = if (notices.isEmpty()) View.GONE else View.VISIBLE
        noticeView.text = notices.joinToString(" · ") { "· $it" }
    }

    // ─────────────────────────────────────────────────────── 검색

    /** 설정(데이터 절약)에 따라 자동으로 인터넷 검색을 할지 정한다. */
    private fun maybeSearchOnline() {
        val q = query.trim()
        if (q.length < 2) return
        if (prefs.dataSaver && !NetStatus.isOnWifi(this)) {
            noticeView.visibility = View.VISIBLE
            noticeView.text = "· 데이터 절약 모드: Wi-Fi가 아니면 [🌐 인터넷]을 눌러야 검색해요"
            return
        }
        runOnline(force = false)
    }

    /** 인터넷 검색(탭이 🌐 이거나 검색어가 2자 이상일 때). */
    private fun runOnline(force: Boolean) {
        val q = query.trim()
        if (!force && q.length < 2) return
        if (q.isEmpty()) {
            loadOnlinePopular()
            return
        }
        if (q == lastOnlineQuery && (onlineLoading || onlineMemes.isNotEmpty())) return
        onlineLoading = true
        onlineNotices = emptyList()
        updateStatus(adapter.count)
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { webSource.search(q, limit = 24) }.getOrNull()
            }
            onlineLoading = false
            if (outcome == null) {
                onlineNotices = listOf("인터넷 검색에 실패했어요")
            } else {
                lastOnlineQuery = q
                onlineMemes = outcome.memes
                onlineNotices = outcome.notices
                if (outcome.memes.isNotEmpty()) {
                    remoteStore.remember(outcome.memes)
                }
            }
            refresh()
        }
    }

    /** 검색어가 없을 때 🌐 탭: 인터넷 인기 템플릿을 보여 준다. */
    private fun loadOnlinePopular() {
        if (onlineLoading) return
        onlineLoading = true
        updateStatus(adapter.count)
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching { webSource.load() }.getOrElse { emptyList() }
            }
            onlineLoading = false
            if (list.isEmpty()) {
                onlineNotices = listOf("인터넷 목록을 받지 못했어요")
            } else {
                onlineMemes = list.take(40)
                onlineNotices = emptyList()
                remoteStore.remember(onlineMemes)
            }
            refresh()
        }
    }

    private fun randomMeme() {
        val pool = when (tab) {
            ImTab.ONLINE -> onlineMemes
            else -> adapter.items()
        }.ifEmpty { MemeCatalog.memes }
        val meme = MemeMatcher.randomMeme(
            query = query,
            recentIds = prefs.recents,
            favoriteIds = prefs.favorites,
            catalog = pool,
        ) ?: pool.randomOrNull() ?: return
        commitMeme(meme)
    }

    // ─────────────────────────────────────────────────────── 짤 넣기

    /**
     * 짤을 입력창에 넣는다.
     *
     * 1) `commitContent` 를 지원하는 앱이면 이미지를 바로 넣는다.
     * 2) 지원하지 않으면 클립보드에 복사하고 안내한다.
     */
    private fun commitMeme(meme: Meme) {
        if (meme.isOnline && RemoteMemeImageLoader.cached(this, meme) == null) {
            toast("인터넷에서 짤을 받는 중이에요…")
            scope.launch {
                val ok = RemoteMemeImageLoader.ensure(this@KMemeInputMethodService, meme)
                if (!ok) {
                    toast("인터넷에서 짤을 받지 못했어요")
                    return@launch
                }
                insertNow(meme)
            }
            return
        }
        insertNow(meme)
    }

    private fun insertNow(meme: Meme) {
        val connection = currentInputConnection
        val uri = runCatching { MemeShare.uriFor(this, meme) }.getOrNull()
        if (connection != null && uri != null) {
            val committed = runCatching {
                val description = ClipDescription("까비 밈짤 · ${meme.title}", arrayOf("image/png"))
                val contentInfo = android.view.inputmethod.InputContentInfo(uri, description, null)
                connection.commitContent(
                    contentInfo,
                    InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                    null,
                )
            }.getOrDefault(false)
            if (committed) {
                prefs.markUsed(meme.id)
                toast("짤을 넣었어요")
                return
            }
        }
        // 대체 경로: 클립보드 복사(이미지 붙여넣기를 지원하지 않는 앱)
        val copied = MemeShare.copyToClipboard(this, meme, showToast = false)
        if (copied) {
            toast("이 앱은 이미지 삽입을 지원하지 않아요. 입력창을 길게 눌러 붙여넣으세요")
        } else {
            toast("짤을 넣지 못했어요")
        }
    }

    /** 길게 눌렀을 때: 자동 입력 없이 클립보드에만 복사한다. */
    private fun copyOnly(meme: Meme) {
        if (meme.isOnline && RemoteMemeImageLoader.cached(this, meme) == null) {
            toast("인터넷에서 짤을 받는 중이에요…")
            scope.launch {
                val ok = RemoteMemeImageLoader.ensure(this@KMemeInputMethodService, meme)
                if (ok) {
                    MemeShare.copyToClipboard(this@KMemeInputMethodService, meme)
                } else {
                    toast("인터넷에서 짤을 받지 못했어요")
                }
            }
            return
        }
        MemeShare.copyToClipboard(this, meme)
    }

    private fun commitText(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun sendKey(code: Int) {
        val connection = currentInputConnection ?: return
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    // ─────────────────────────────────────────────────────── 바깥으로

    /** 키보드 고르기 창(다른 앱에서 키보드를 바꿀 수 있다). */
    private fun switchKeyboard() {
        // 한 번에 다음 키보드로 넘기는 길을 먼저 시도하고, 안 되면 고르기 창을 편다.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val switched = runCatching {
                (shouldOfferSwitchingToNextInputMethod() && switchToNextInputMethod(false))
            }.getOrDefault(false)
            if (switched) return
        }
        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        runCatching { manager.showInputMethodPicker() }
    }

    private fun openApp() {
        runCatching {
            startActivity(
                android.content.Intent(this, com.kkabi.kmeme.MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** 앱의 검색 화면을 연다(지금 고른 검색어를 넘겨 바로 결과를 보여 준다). */
    private fun openAppSearch() {
        runCatching {
            startActivity(
                android.content.Intent(this, com.kkabi.kmeme.MainActivity::class.java)
                    .putExtra(com.kkabi.kmeme.MainActivity.EXTRA_SEARCH, query)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // ─────────────────────────────────────────────────────── 작은 부품

    private fun pill(
        label: String,
        active: Boolean = false,
        marginEnd: Int = 0,
        onClick: () -> Unit,
    ): TextView = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
        setTextColor(if (active) 0xFF3B2A00.toInt() else PANEL_TEXT)
        setPadding(dp(9), dp(5), dp(9), dp(5))
        isClickable = true
        background = roundedBackground(
            if (active) 0xFFFFD166.toInt() else PANEL_CHIP,
            dp(11),
            0x11000000,
        )
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { this.marginEnd = dp(marginEnd) }
        setOnClickListener { onClick() }
    }

    private fun key(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(PANEL_TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        isClickable = true
        background = roundedBackground(PANEL_CHIP, dp(9), 0x11000000)
        layoutParams = LinearLayout.LayoutParams(dp(46), dp(34)).apply { marginEnd = dp(4) }
        setOnClickListener { onClick() }
    }

    private fun roundedBackground(fill: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius.toFloat()
            setColor(fill)
            setStroke(1, stroke)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ─────────────────────────────────────────────────────── 그리드 어댑터

    /** 밈 그리드. 그림은 화면 밖 스레드에서 준비해 넣는다. */
    private inner class MemeAdapter : BaseAdapter() {

        private var memes: List<Meme> = emptyList()

        fun submit(items: List<Meme>) {
            memes = items
            notifyDataSetChanged()
        }

        fun items(): List<Meme> = memes

        fun itemAt(position: Int): Meme? = memes.getOrNull(position)

        override fun getCount(): Int = memes.size

        override fun getItem(position: Int): Any? = memes.getOrNull(position)

        override fun getItemId(position: Int): Long = memes.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val cell = convertView as? LinearLayout ?: LinearLayout(this@KMemeInputMethodService).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(2), dp(2), dp(2), dp(2))
                addView(
                    ImageView(this@KMemeInputMethodService).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(GRID_HEIGHT_DP / 3),
                        )
                    },
                )
                addView(
                    TextView(this@KMemeInputMethodService).apply {
                        setTextColor(PANEL_TEXT)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER
                    },
                )
            }
            val meme = memes.getOrNull(position) ?: return cell
            val image = cell.getChildAt(0) as ImageView
            val label = cell.getChildAt(1) as TextView
            label.text = meme.title
            image.tag = meme.id
            image.setImageDrawable(null)
            image.setBackgroundColor(meme.palette.bottom)

            if (meme.isOnline) {
                val cached = RemoteMemeImageLoader.cached(this@KMemeInputMethodService, meme, 160)
                if (cached != null) {
                    image.setImageBitmap(cached)
                } else {
                    scope.launch {
                        val bitmap = RemoteMemeImageLoader.load(
                            this@KMemeInputMethodService,
                            meme,
                            160,
                            allowNetwork = !prefs.dataSaver || NetStatus.isOnWifi(this@KMemeInputMethodService),
                        )
                        if (image.tag == meme.id && bitmap != null) image.setImageBitmap(bitmap)
                    }
                }
            } else {
                scope.launch {
                    val bitmap = withContext(Dispatchers.Default) { MemeImageRenderer.bitmap(meme, 160) }
                    if (image.tag == meme.id) image.setImageBitmap(bitmap)
                }
            }
            return cell
        }
    }
}

private const val PANEL_BG = 0xFF2B2933.toInt()
private const val PANEL_CHIP = 0xFF3A3844.toInt()
private const val PANEL_TEXT = 0xFFEDEAF5.toInt()
private const val PANEL_DIM = 0xFFC9C5D4.toInt()
