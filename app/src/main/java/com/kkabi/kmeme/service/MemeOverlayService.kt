package com.kkabi.kmeme.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kkabi.kmeme.MainActivity
import com.kkabi.kmeme.R
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeSuggestion
import com.kkabi.kmeme.data.MemePrefs
import com.kkabi.kmeme.image.MemeGallery
import com.kkabi.kmeme.image.MemeImageRenderer
import com.kkabi.kmeme.image.MemeShare
import com.kkabi.kmeme.image.RemoteMemeImageLoader
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 화면 위에 뜨는 밈짤 띠 · 키보드 밈 패널.
 *
 * 밈 키보드·패널이 [MemeSuggestionBus] 로 보내 준 추천을 받아, 키보드 위/화면 상단에 콤팩트한
 * 가로 띠로 띄운다. 띠 위의 작은 버튼 줄 `[😀] [GIF] [😂 밈] [📋] [🔍]` 에서
 * `😂 밈` 을 누르면 키보드 높이만큼의 **밈 패널**(검색 줄·추천 띠·탭·3열 그리드)이 열린다.
 *
 * 짤을 한 번 탭하면 클립보드에 복사되고, 길게 누르면 앱의 상세 화면이 열린다.
 * 손잡이를 끌어 위치를 옮길 수 있고, 접기(작은 동그라미)와 닫기 버튼이 있다.
 */
class MemeOverlayService : Service(), MemeSuggestionBus.Listener {

    companion object {
        private const val CHANNEL_ID = "meme_overlay"
        private const val NOTIFICATION_ID = 4102
        private const val AUTO_HIDE_MILLIS = 20_000L
        private const val SUPPRESS_MILLIS = 2 * 60 * 1000L
        private const val GRID_COLUMNS = 3
        private const val BOARD_PAGE = 18

        /** [start] 로 띄울 때 밈 패널을 바로 펼칠지 알려 주는 값. */
        const val EXTRA_OPEN_BOARD = "extra_open_board"

        /** 띠가 떠 있는지(설정 화면 표시용). */
        @Volatile
        var isShowing: Boolean = false
            private set

        /**
         * 오버레이 권한이 있으면 플로팅 패널을 띄운다.
         *
         * @param openBoard true 면 띠를 넘어 밈 패널(검색·그리드)까지 바로 펌친다.
         *   접근성 없이도 언제든 밈을 찾아 복사·공유할 수 있게 하는 입구다.
         */
        fun start(context: Context, openBoard: Boolean = false): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, MemeOverlayService::class.java)
                .putExtra(EXTRA_OPEN_BOARD, openBoard)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (t: Throwable) {
                // 포그라운드 시작이 막힌 기기에서는 일반 서비스로 한 번 더 시도한다.
                runCatching { context.startService(intent) }.isSuccess
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, MemeOverlayService::class.java)) }
        }
    }

    /** 패널 안 탭. */
    private enum class BoardTab(val label: String) {
        RECOMMEND("추천"),
        KOREA("한국🇰🇷"),
        GLOBAL("해외🌎"),
        POPULAR("인기🔥"),
        FAVORITES("❤️"),
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: MemePrefs
    private val handler = Handler(Looper.getMainLooper())

    /** 썸네일 그리기·인터넷 그림 받기를 화면 스레드 밖에서 돌린다. */
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate,
    )

    private var root: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var panel: LinearLayout? = null
    private var bubble: View? = null
    private var cardsRow: LinearLayout? = null
    private var boardBox: LinearLayout? = null
    private var tabsRow: LinearLayout? = null
    private var boardGrid: LinearLayout? = null
    private var boardScroll: ScrollView? = null

    private var lastSuggestions: List<MemeSuggestion> = emptyList()
    private var expanded = false
    private var boardTab = BoardTab.RECOMMEND
    private var boardLimit = BOARD_PAGE

    /** "더 불러오기"를 처리하는 동안 스크롤 리스너가 다시 돌지 않게 한다. */
    private var loadingMore = false

    private val autoHide = Runnable { collapseToBubble() }

    // ─────────────────────────────────────────────────────── 서비스 생명주기

    override fun onCreate() {
        super.onCreate()
        prefs = MemePrefs.of(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startAsForeground()
        isShowing = true
        MemeSuggestionBus.register(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val openBoard = intent?.getBooleanExtra(EXTRA_OPEN_BOARD, false) == true
        val latest = MemeSuggestionBus.latest
        if (latest != null) {
            show(latest.suggestions)
        } else {
            // 추천이 없어도 사용자가 직접 띄운 패널이면 인기 짤로 채워 둔다(언제든 쓸 수 있게).
            show(MemeCatalog.popular(6).map { MemeSuggestion(it, it.popularity) })
        }
        if (openBoard && !expanded) toggleBoard()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        MemeSuggestionBus.unregister(this)
        removeRoot()
        isShowing = false
        super.onDestroy()
    }

    override fun onUpdate(update: MemeSuggestionBus.Update) {
        if (update.suggestions.isEmpty()) {
            if (!expanded) collapseToBubble() else renderCards(emptyList())
        } else {
            show(update.suggestions)
        }
    }

    // ─────────────────────────────────────────────────────────── 추천 띠

    private fun show(suggestions: List<MemeSuggestion>) {
        if (suggestions.isEmpty()) return
        lastSuggestions = suggestions
        val container = ensureRoot() ?: return
        buildPanel(container)
        renderCards(suggestions)
        if (boardTab == BoardTab.RECOMMEND) rebuildBoard()

        panel?.visibility = View.VISIBLE
        bubble?.visibility = View.GONE
        resize(width = panelWidth())
        scheduleAutoHide()
    }

    private fun collapseToBubble() {
        handler.removeCallbacks(autoHide)
        expanded = false
        boardBox?.visibility = View.GONE
        val container = root ?: return
        if (lastSuggestions.isEmpty()) {
            removeRoot()
            return
        }
        panel?.visibility = View.GONE
        bubble?.visibility = View.VISIBLE
        ensureBubble(container)
        resize(width = WindowManager.LayoutParams.WRAP_CONTENT)
    }

    private fun expand() {
        if (lastSuggestions.isEmpty() && boardPool().isEmpty()) return
        show(lastSuggestions.ifEmpty { MemeCatalog.popular(6).map { MemeSuggestion(it, it.popularity) } })
    }

    private fun scheduleAutoHide() {
        handler.removeCallbacks(autoHide)
        // 패널을 펼쳐 둔 동안에는 자동으로 접지 않는다.
        if (expanded) return
        handler.postDelayed(autoHide, AUTO_HIDE_MILLIS)
    }

    private fun resize(width: Int) {
        val container = root ?: return
        val lp = params ?: return
        if (lp.width == width) return
        lp.width = width
        runCatching { windowManager.updateViewLayout(container, lp) }
    }

    private fun panelWidth(): Int {
        val screen = resources.displayMetrics.widthPixels
        return (screen - dp(16)).coerceAtLeast(dp(200))
    }

    // ─────────────────────────────────────────────────────────── 화면 만들기

    private fun ensureRoot(): FrameLayout? {
        root?.let { return it }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return null
        }
        val container = FrameLayout(this)
        val lp = WindowManager.LayoutParams(
            panelWidth(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.overlayX.takeIf { it >= 0 } ?: dp(8)
            y = prefs.overlayY.takeIf { it >= 0 } ?: (resources.displayMetrics.heightPixels * 0.18f).toInt()
        }
        return try {
            windowManager.addView(container, lp)
            root = container
            params = lp
            container
        } catch (t: Throwable) {
            stopSelf()
            null
        }
    }

    private fun buildPanel(container: FrameLayout) {
        if (panel != null) return

        val panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(0xF7FFFFFF.toInt(), dp(18), 0x22000000)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        // 손잡이 줄: 여기를 끌어 위치를 옮긴다.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(4), dp(2))
        }
        val handle = TextView(this).apply {
            text = "⠿ 밈짤 추천"
            setTextColor(0xFF1B1B1B.toInt())
            setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
        val collapse = actionLabel("접기") { collapseToBubble() }
        val close = actionLabel("✕") { closeByUser() }
        header.addView(handle)
        header.addView(spacer)
        header.addView(collapse)
        header.addView(close)
        attachDrag(header)

        // 키보드 위 작은 밈 버튼 띠: [😀] [GIF] [😂 밈] [📋] [🔍]
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(2))
        }
        bar.addView(barButton("😀") { hint("이모지 키는 다음 단계에서 붙일 수 있어요") })
        bar.addView(barButton("GIF") { hint("GIF 탭은 다음 단계에서 붙일 수 있어요") })
        bar.addView(barButton("😂 밈", active = true) { toggleBoard() })
        bar.addView(barButton("📋") { copyFirst() })
        bar.addView(barButton("🔍") { openAppSearch() })
        val barFiller = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
        bar.addView(barFiller)
        bar.addView(barButton("🎲") { showRandom() })

        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        scroller.addView(row)

        val hint = TextView(this).apply {
            text = "탭 = 복사 · 길게 = 상세"
            setTextColor(0xFF7A7A7A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(dp(10), 0, dp(10), dp(2))
        }

        panelView.addView(header)
        panelView.addView(bar)
        panelView.addView(scroller)
        panelView.addView(hint)
        panelView.addView(buildBoard())

        container.addView(panelView)
        panel = panelView
        cardsRow = row
    }

    /** 키보드 높이만큼의 밈 패널(검색 줄 · 추천 띠 · 탭 · 3열 그리드). */
    private fun buildBoard(): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(4), dp(2), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        // 검색 줄: 오버레이는 키보드 포커스를 뺏지 않으려고 앱 검색 화면으로 넘긴다.
        val searchRow = TextView(this).apply {
            text = "🔍  밈 검색 (인터넷 포함)"
            setTextColor(0xFF6E6A7A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = roundedBackground(0xFFF0EDF5.toInt(), dp(20), 0x11000000)
            isClickable = true
            setOnClickListener { openAppSearch() }
        }

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(232),
            )
            isVerticalScrollBarEnabled = false
            setOnScrollChangeListener { view, _, scrollY, _, _ ->
                if (loadingMore) return@setOnScrollChangeListener
                val child = (view as? ScrollView)?.getChildAt(0) ?: return@setOnScrollChangeListener
                if (scrollY + view.height >= child.height - dp(40) && boardLimit < boardPool().size) {
                    loadingMore = true
                    boardLimit += BOARD_PAGE
                    // 이어서 그릴 때 보던 위치를 그대로 두어 화면이 튀지 않게 한다.
                    rebuildBoard(scrollY)
                    view.post { loadingMore = false }
                }
            }
        }
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }
        scroll.addView(grid)

        box.addView(searchRow)
        box.addView(tabs)
        box.addView(scroll)
        box.addView(
            TextView(this).apply {
                text = "탭 = 복사 · 길게 = 앱에서 상세 보기"
                setTextColor(0xFF8A8695.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setPadding(dp(6), dp(2), 0, 0)
            },
        )

        boardBox = box
        tabsRow = tabs
        boardGrid = grid
        boardScroll = scroll
        buildTabs()
        rebuildBoard()
        return box
    }

    private fun buildTabs() {
        val row = tabsRow ?: return
        row.removeAllViews()
        for (tab in BoardTab.entries) {
            val chip = TextView(this).apply {
                text = tab.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
                setPadding(dp(10), dp(5), dp(10), dp(5))
                isClickable = true
                val selected = tab == boardTab
                setTextColor(if (selected) 0xFF3B2A00.toInt() else 0xFF5C5C5C.toInt())
                background = roundedBackground(
                    if (selected) 0xFFFFD166.toInt() else 0xFFF0EDF5.toInt(),
                    dp(14),
                    0x11000000,
                )
                setOnClickListener {
                    boardTab = tab
                    boardLimit = BOARD_PAGE
                    buildTabs()
                    boardScroll?.scrollTo(0, 0)
                    rebuildBoard(keepScrollY = 0)
                    scheduleAutoHide()
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = dp(4) }
            row.addView(chip, lp)
        }
        val filler = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
        row.addView(filler)
        row.addView(
            actionLabel("🎲") {
                showRandom()
            },
        )
    }

    /** 지금 탭·문장에 맞는 짤 목록. */
    private fun boardPool(): List<Meme> = when (boardTab) {
        BoardTab.RECOMMEND -> if (lastSuggestions.isEmpty()) {
            MemeCatalog.popular(24)
        } else {
            lastSuggestions.map { it.meme }
        }

        BoardTab.KOREA -> MemeCatalog.koreanMemes
        BoardTab.GLOBAL -> MemeCatalog.globalMemes
        BoardTab.POPULAR -> MemeCatalog.popular(60)
        BoardTab.FAVORITES -> MemeCatalog.memes.filter { it.id in prefs.favorites }
    }

    private fun rebuildBoard(keepScrollY: Int = -1) {
        val grid = boardGrid ?: return
        val scroll = boardScroll
        val keepY = if (keepScrollY >= 0) keepScrollY else (scroll?.scrollY ?: 0)
        grid.removeAllViews()
        val pool = boardPool()
        val shown = pool.take(boardLimit)
        val cellWidth = ((panelWidth() - dp(6) * 2 - dp(4) * (GRID_COLUMNS + 1)) / GRID_COLUMNS)

        var row: LinearLayout? = null
        shown.forEachIndexed { index, meme ->
            if (index % GRID_COLUMNS == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(2), 0, dp(2))
                }
                grid.addView(row)
            }
            row?.addView(buildBoardCell(meme, cellWidth))
        }
        if (shown.isEmpty()) {
            grid.addView(
                TextView(this).apply {
                    text = if (boardTab == BoardTab.FAVORITES) {
                        "즐겨찾기한 짤이 없어요. 앱에서 ❤️ 를 눌러 담아 두세요."
                    } else {
                        "이 조건에 맞는 짤이 없어요."
                    }
                    setTextColor(0xFF7A7A7A.toInt())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setPadding(dp(6), dp(10), dp(6), dp(10))
                },
            )
        }
        // 다시 그린 뒤에도 보던 자리를 지킨다(맨 위로 튀지 않게).
        if (keepY > 0 && scroll != null) {
            scroll.post { scroll.scrollTo(0, keepY) }
        }
    }

    private fun buildBoardCell(meme: Meme, width: Int): View {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
            layoutParams = LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(width - dp(4), width - dp(4))
            tag = meme.id
        }
        loadThumbInto(image, meme, 216)
        val label = TextView(this).apply {
            text = meme.title
            setTextColor(0xFF2A2A2A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        }
        cell.addView(image)
        cell.addView(label)
        cell.setOnClickListener {
            handler.removeCallbacks(autoHide)
            MemeShare.copyToClipboard(this, meme, showToast = true)
            scheduleAutoHide()
        }
        cell.setOnLongClickListener {
            handler.removeCallbacks(autoHide)
            showCellActions(cell, meme)
            scheduleAutoHide()
            true
        }
        return cell
    }

    /**
     * 짤을 길게 눌렀을 때 뜨는 작은 메뉴(복사·공유·갤러리 저장·앱에서 보기).
     *
     * 접근성 없이도 밈을 바로 보낼 수 있게, 패널 안에서 복사·공유를 모두 할 수 있게 한다.
     */
    private fun showCellActions(anchor: View, meme: Meme) {
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(0xFFFFFFFF.toInt(), dp(14), 0x44000000)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val popup = PopupWindow(
            menu,
            dp(172),
            WindowManager.LayoutParams.WRAP_CONTENT,
            true,
        ).apply {
            isOutsideTouchable = true
            elevation = dp(8).toFloat()
        }

        fun add(label: String, action: () -> Unit) {
            menu.addView(actionLabel(label) { popup.dismiss(); action() })
        }

        add("📋 복사") { MemeShare.copyToClipboard(this, meme, showToast = true) }
        add("📤 공유") { MemeShare.share(this, meme) }
        add("🖼 갤러리 저장") {
            scope.launch {
                val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    MemeGallery.saveToGallery(this@MemeOverlayService, meme)
                }
                hint(if (uri != null) "갤러리에 저장했어요" else "저장하지 못했어요")
            }
        }
        add("🔎 앱에서 자세히") { openAppMeme(meme) }

        runCatching { popup.showAsDropDown(anchor, dp(4), -dp(8)) }
            .onFailure { hint("메뉴를 열지 못했어요") }
    }

    private fun toggleBoard() {
        expanded = !expanded
        boardBox?.visibility = if (expanded) View.VISIBLE else View.GONE
        if (expanded) {
            handler.removeCallbacks(autoHide)
            boardLimit = BOARD_PAGE
            rebuildBoard()
            keepOnScreen()
        } else {
            scheduleAutoHide()
        }
    }

    /** 패널을 펴면 화면 아래로 넘치지 않게 위치를 살짝 위로 올린다. */
    private fun keepOnScreen() {
        val container = root ?: return
        val lp = params ?: return
        val screenHeight = resources.displayMetrics.heightPixels
        val estimated = dp(430)
        val limit = (screenHeight - estimated).coerceAtLeast(0)
        if (lp.y > limit) {
            lp.y = limit
            runCatching { windowManager.updateViewLayout(container, lp) }
            prefs.overlayY = lp.y
        }
    }

    private fun copyFirst() {
        val first = boardPool().firstOrNull() ?: lastSuggestions.firstOrNull()?.meme
        if (first == null) {
            hint("먼저 짤을 골라 주세요")
            return
        }
        handler.removeCallbacks(autoHide)
        MemeShare.copyToClipboard(this, first, showToast = true)
        scheduleAutoHide()
    }

    private fun showRandom() {
        val pool = boardPool().ifEmpty { MemeCatalog.memes }
        if (pool.isEmpty()) return
        val country = when (boardTab) {
            BoardTab.KOREA -> MemeCountry.KOREA
            BoardTab.GLOBAL -> MemeCountry.GLOBAL
            else -> null
        }
        val meme = if (country == null) {
            pool.randomOrNull()
        } else {
            pool.filter { it.country == country }.ifEmpty { pool }.randomOrNull()
        } ?: return
        lastSuggestions = listOf(MemeSuggestion(meme, 100)) + lastSuggestions.filter { it.meme.id != meme.id }
        renderCards(lastSuggestions.take(6))
        handler.removeCallbacks(autoHide)
        MemeShare.copyToClipboard(this, meme, showToast = true)
        scheduleAutoHide()
    }

    private fun ensureBubble(container: FrameLayout) {
        if (bubble != null) return
        val view = TextView(this).apply {
            text = "짤"
            gravity = Gravity.CENTER
            setTextColor(0xFF3B2A00.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD))
            background = roundedBackground(0xFFFFD166.toInt(), dp(26), 0x33000000)
            layoutParams = FrameLayout.LayoutParams(dp(52), dp(52))
        }
        view.setOnClickListener { expand() }
        attachBubbleDrag(view)
        container.addView(view)
        bubble = view
    }

    private fun actionLabel(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            setTextColor(0xFF5C5C5C.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun barButton(label: String, active: Boolean = false, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
            setTextColor(if (active) 0xFF3B2A00.toInt() else 0xFF44404C.toInt())
            setPadding(dp(9), dp(5), dp(9), dp(5))
            isClickable = true
            background = roundedBackground(
                if (active) 0xFFFFE08A.toInt() else 0xFFF3F0F7.toInt(),
                dp(10),
                0x11000000,
            )
            setOnClickListener { onClick() }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = dp(4) }
            layoutParams = lp
        }

    /**
     * 썸네일 그림을 화면 스레드 밖에서 준비해 넣는다(목록을 열 때 버벅이지 않게).
     *
     * 앱이 그리는 짤은 [MemeImageRenderer] 가 그리지만, 그리는 일도 작은 PNG 인코딩이라
     * 메인 스레드에서 돌리면 펼칠 때 끊긴다. 그래서 배경 스레드에서 그린 뒤 뷰에 넣는다.
     * 인터넷 짤(즐겨찾기)은 [RemoteMemeImageLoader] 가 받아 둔 것을 쓴다.
     */
    private fun loadThumbInto(image: ImageView, meme: Meme, px: Int) {
        scope.launch {
            val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                if (meme.isOnline) {
                    RemoteMemeImageLoader.cached(applicationContext, meme, px)
                        ?: MemeImageRenderer.bitmap(meme, px)
                } else {
                    MemeImageRenderer.bitmap(meme, px)
                }
            }
            // 그사이 목록이 다시 그려져 다른 칸이 됐으면 넣지 않는다.
            if (image.tag == meme.id) image.setImageBitmap(bitmap)
        }
    }

    private fun renderCards(suggestions: List<MemeSuggestion>) {
        val row = cardsRow ?: return
        row.removeAllViews()
        for (suggestion in suggestions) {
            row.addView(buildCard(suggestion.meme))
        }
    }

    private fun buildCard(meme: Meme): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(76))
            tag = meme.id
        }
        loadThumbInto(image, meme, 216)
        val label = TextView(this).apply {
            text = meme.title
            setTextColor(0xFF2A2A2A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(76), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        card.addView(image)
        card.addView(label)

        card.setOnClickListener {
            handler.removeCallbacks(autoHide)
            MemeShare.copyToClipboard(this, meme, showToast = true)
            scheduleAutoHide()
        }
        card.setOnLongClickListener {
            handler.removeCallbacks(autoHide)
            openAppMeme(meme)
            scheduleAutoHide()
            true
        }
        return card
    }

    /** 앱 상세 화면으로 넘어간다(오버레이에서는 길게 누르면). */
    private fun openAppMeme(meme: Meme) {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_MEME_ID, meme.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }

    /** 앱의 밈 검색 화면을 연다(오버레이는 글자를 직접 받지 않는다). */
    private fun openAppSearch() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_SEARCH, "")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }

    private fun hint(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    /** 닫기: 띠를 없애고 잠깐 다시 뜨지 않게 한다(2분). */
    private fun closeByUser() {
        prefs.overlaySuppressedUntil = System.currentTimeMillis() + SUPPRESS_MILLIS
        handler.removeCallbacks(autoHide)
        stopSelf()
    }

    private fun removeRoot() {
        val container = root ?: return
        runCatching { windowManager.removeView(container) }
        root = null
        params = null
        panel = null
        bubble = null
        cardsRow = null
        boardBox = null
        boardGrid = null
        tabsRow = null
    }

    // ─────────────────────────────────────────────────────────── 끌어 옮기기

    private fun attachDrag(view: View) {
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        view.setOnTouchListener { _, event ->
            val lp = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (event.rawX - downRawX).toInt()
                    lp.y = startY + (event.rawY - downRawY).toInt()
                    root?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    prefs.overlayX = lp.x
                    prefs.overlayY = lp.y
                    true
                }

                else -> false
            }
        }
    }

    private fun attachBubbleDrag(view: View) {
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        var moved = false
        view.setOnTouchListener { _, event ->
            val lp = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (kotlin.math.abs(dx) > dp(4) || kotlin.math.abs(dy) > dp(4)) moved = true
                    lp.x = startX + dx.toInt()
                    lp.y = startY + dy.toInt()
                    root?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    prefs.overlayX = lp.x
                    prefs.overlayY = lp.y
                    if (!moved) view.performClick()
                    true
                }

                else -> false
            }
        }
    }

    // ─────────────────────────────────────────────────────────── 알림·모양

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "밈짤 추천 띠",
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = "다른 앱 입력창에서 밈짤을 추천할 때 뜨는 띠"
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            // 포그라운드로 못 띄우는 기기에서는 서비스를 바로 정리한다(유령 서비스 방지).
            // 알림·오버레이 없이 계속 도는 것보다 안전하고, 다음 시작 시도는 사용자가 다시 할 수 있다.
            runCatching { stopSelf() }
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_meme)
            .setContentTitle("까비 밈짤")
            .setContentText("입력창에서 밈짤을 추천하고 있어요")
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .build()
    }

    private fun roundedBackground(fill: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius.toFloat()
            setColor(fill)
            setStroke(1, stroke)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
