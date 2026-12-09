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
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kkabi.kmeme.MainActivity
import com.kkabi.kmeme.R
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeSuggestion
import com.kkabi.kmeme.data.MemePrefs
import com.kkabi.kmeme.image.MemeImageRenderer
import com.kkabi.kmeme.image.MemeShare

/**
 * 화면 위에 뜨는 밈짤 추천 띠.
 *
 * 접근성 서비스가 [MemeSuggestionBus]로 보내 준 추천을 받아, 키보드 위/화면 상단에 콤팩트한
 * 가로 띠로 띄운다. 짤을 한 번 탭하면 클립보드에 복사되고, 길게 누르면 공유 시트가 열린다.
 * 손잡이를 끌어 위치를 옮길 수 있고, 접기(작은 동그라미)와 닫기 버튼이 있다.
 */
class MemeOverlayService : Service(), MemeSuggestionBus.Listener {

    companion object {
        private const val CHANNEL_ID = "meme_overlay"
        private const val NOTIFICATION_ID = 4102
        private const val AUTO_HIDE_MILLIS = 15_000L
        private const val SUPPRESS_MILLIS = 2 * 60 * 1000L

        /** 띠가 떠 있는지(설정 화면 표시용). */
        @Volatile
        var isShowing: Boolean = false
            private set

        /** 오버레이 권한이 있으면 띠 서비스를 띄운다. */
        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, MemeOverlayService::class.java)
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

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: MemePrefs
    private val handler = Handler(Looper.getMainLooper())

    private var root: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var panel: LinearLayout? = null
    private var bubble: View? = null
    private var cardsRow: LinearLayout? = null

    private var lastSuggestions: List<MemeSuggestion> = emptyList()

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
        MemeSuggestionBus.latest?.let { show(it.suggestions) }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        MemeSuggestionBus.unregister(this)
        removeRoot()
        isShowing = false
        super.onDestroy()
    }

    override fun onUpdate(update: MemeSuggestionBus.Update) {
        if (update.suggestions.isEmpty()) {
            collapseToBubble()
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

        panel?.visibility = View.VISIBLE
        bubble?.visibility = View.GONE
        resize(width = panelWidth())
        prefs.overlayCollapsed = false
        scheduleAutoHide()
    }

    private fun collapseToBubble() {
        handler.removeCallbacks(autoHide)
        val container = root ?: return
        if (lastSuggestions.isEmpty()) {
            removeRoot()
            return
        }
        panel?.visibility = View.GONE
        bubble?.visibility = View.VISIBLE
        ensureBubble(container)
        resize(width = WindowManager.LayoutParams.WRAP_CONTENT)
        prefs.overlayCollapsed = true
    }

    private fun expand() {
        if (lastSuggestions.isEmpty()) return
        show(lastSuggestions)
    }

    private fun scheduleAutoHide() {
        handler.removeCallbacks(autoHide)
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
            text = "탭 = 복사 · 길게 = 공유"
            setTextColor(0xFF7A7A7A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(dp(10), 0, dp(10), dp(2))
        }

        panelView.addView(header)
        panelView.addView(scroller)
        panelView.addView(hint)

        container.addView(panelView)
        panel = panelView
        cardsRow = row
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
            setImageBitmap(MemeImageRenderer.bitmap(meme, 216))
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(76))
        }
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
            MemeShare.share(this, meme)
            scheduleAutoHide()
            true
        }
        return card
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
            // 알림을 못 띄워도 띠 자체는 계속 동작하게 둔다.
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
