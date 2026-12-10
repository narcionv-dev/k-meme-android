package com.kkabi.kmeme.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeFace
import java.io.File
import java.io.FileOutputStream
import java.util.Random

private const val FONT_FAMILY = "sans-serif-black"
private const val FACE_COLOR = 0xFFFFF6E0.toInt()

/**
 * 밈짤 이미지를 앱 안에서 직접 그린다.
 *
 * 인터넷이나 미리 넣은 그림 파일 없이, 짤마다 정해 둔 표정([MemeFace])·배경 팔레트·자막([Meme.caption])으로
 * 고해상도 PNG(기본 512×512)를 만든다. 만든 이미지는 메모리와 `cacheDir/memes` 에 캐시해서
 * 클립보드 복사·공유·갤러리 저장에 바로 쓸 수 있다.
 *
 * 한국 밈과 해외 밈은 그림 결이 다르다(한눈에 구분되게).
 * - 한국: 부드러운 그라데이션 + 둥근 자막 띠 + 상황 칩
 * - 해외: 방사형 줄무늬 + 위·아래 검은 띠에 흰 글씨(클래식 밈 자막)
 */
object MemeImageRenderer {

    /** 클립보드·공유에 쓰는 기본 크기. */
    const val DEFAULT_SIZE = 512

    const val MIN_SIZE = 64
    const val MAX_SIZE = 1024

    /** 그림 규칙을 바꾸면 올린다. 캐시 파일 이름에 붙어 예전 그림을 다시 쓰지 않는다. */
    private const val ART_VERSION = 2

    private const val CACHE_DIR = "memes"

    /** 16MB 남짓(값 크기를 KB 로 센다). */
    private val memoryCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    @Synchronized
    fun bitmap(meme: Meme, size: Int = DEFAULT_SIZE): Bitmap {
        val px = size.coerceIn(MIN_SIZE, MAX_SIZE)
        // 인터넷 짤은 이미 받아 둔 그림이 있으면 그것을 쓴다(없으면 아래에서 그리는 대체 그림).
        if (meme.isOnline) {
            RemoteMemeImageLoader.peek(meme, px)?.let { return it }
        }
        val key = "${meme.id}@$px"
        memoryCache.get(key)?.let { return it }
        val drawn = draw(meme, px)
        memoryCache.put(key, drawn)
        return drawn
    }

    /** 이미 있는 그림([bitmap])을 PNG 파일로 만들어 준다. 인터넷 짤의 캐시 파일 이름이 섞이지 않게 따로 센다. */
    fun pngFileOf(context: Context, meme: Meme, bitmap: Bitmap, size: Int = DEFAULT_SIZE, remote: Boolean = false): File {
        val px = size.coerceIn(MIN_SIZE, MAX_SIZE)
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val tag = if (remote) "remote" else "art"
        val file = File(dir, "${meme.id}_${tag}_v${ART_VERSION}_$px.png")
        if (file.exists() && file.length() > 0L) return file
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return file
    }

    /** 캐시 폴더에 PNG 로 저장하고 그 파일을 준다(없으면 새로 그린다). */
    fun pngFile(context: Context, meme: Meme, size: Int = DEFAULT_SIZE): File {
        val px = size.coerceIn(MIN_SIZE, MAX_SIZE)
        if (meme.isOnline) {
            RemoteMemeImageLoader.peek(meme, px)?.let { return pngFileOf(context, meme, it, px, remote = true) }
        }
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val file = File(dir, "${meme.id}_v${ART_VERSION}_$px.png")
        if (file.exists() && file.length() > 0L) return file
        FileOutputStream(file).use { out ->
            bitmap(meme, px).compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun clear(context: Context) {
        memoryCache.evictAll()
        File(context.cacheDir, CACHE_DIR).listFiles()?.forEach { runCatching { it.delete() } }
    }

    /** 메모리만 비운다(파일 캐시는 그대로 둔다). 화면을 떠날 때 메모리를 돌려준다. */
    fun trimMemory() {
        memoryCache.evictAll()
    }

    // ──────────────────────────────────────────────────────────────── 그리기

    private fun draw(meme: Meme, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = size.toFloat()
        val ink = meme.palette.ink

        drawBackground(canvas, s, meme)
        drawFace(canvas, s, meme, ink)
        if (meme.country == MemeCountry.GLOBAL) {
            drawImpactBand(canvas, s, top = true, text = meme.title, ink = 0xFF101010.toInt())
            drawImpactBand(canvas, s, top = false, text = meme.caption, ink = 0xFF101010.toInt())
        } else {
            drawSituationBadge(canvas, s, meme.situation, ink)
            drawCaption(canvas, s, meme.caption, ink)
        }
        drawCountryBadge(canvas, s, meme.country)
        drawEmoji(canvas, s, meme)
        return bitmap
    }

    private fun drawBackground(canvas: Canvas, s: Float, meme: Meme) {
        val palette = meme.palette
        val ink = palette.ink
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, s * 0.45f, s, palette.top, palette.bottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, s, s, background)

        if (meme.country == MemeCountry.GLOBAL) {
            drawBurst(canvas, s, ink)
        } else {
            // 짤마다 다른 위치에 찍히는 옅은 점 무늬(같은 id 면 늘 같은 그림).
            val random = Random(meme.id.hashCode().toLong())
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(ink, 30)
                style = Paint.Style.FILL
            }
            repeat(16) {
                canvas.drawCircle(
                    random.nextFloat() * s,
                    random.nextFloat() * s,
                    s * (0.008f + random.nextFloat() * 0.022f),
                    dot,
                )
            }
        }
    }

    /** 해외 스타일: 가운데에서 퍼지는 방사형 줄무늬. */
    private fun drawBurst(canvas: Canvas, s: Float, ink: Int) {
        val centerX = s / 2f
        val centerY = s * 0.40f
        val radius = s * 1.15f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(ink, 26) }
        var angle = 0f
        while (angle < 360f) {
            val start = Math.toRadians(angle.toDouble()).toFloat()
            val end = Math.toRadians((angle + 14f).toDouble()).toFloat()
            val path = Path()
            path.moveTo(centerX, centerY)
            path.lineTo(centerX + radius * kotlin.math.cos(start), centerY + radius * kotlin.math.sin(start))
            path.lineTo(centerX + radius * kotlin.math.cos(end), centerY + radius * kotlin.math.sin(end))
            path.close()
            canvas.drawPath(path, paint)
            angle += 28f
        }
    }

    private fun drawFace(canvas: Canvas, s: Float, meme: Meme, ink: Int) {
        val painter = FacePainter(canvas, s, ink)
        val cx = s / 2f
        val cy = s * 0.40f
        val radius = s * 0.215f

        val faceFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = FACE_COLOR
        }
        canvas.drawCircle(cx, cy, radius, faceFill)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.016f
            color = ink
        }
        canvas.drawCircle(cx, cy, radius, outline)

        painter.paint(meme.face, cx, cy, radius)
    }

    private fun drawSituationBadge(canvas: Canvas, s: Float, situation: String, ink: Int) {
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 220)
            textSize = s * 0.045f
            typeface = Typeface.create(FONT_FAMILY, Typeface.BOLD)
        }
        val label = situation.take(10)
        val textWidth = text.measureText(label)
        val padH = s * 0.03f
        val padV = s * 0.016f
        val left = s * 0.05f
        val top = s * 0.05f
        val box = RectF(left, top, left + textWidth + padH * 2, top + text.textSize + padV * 2)
        canvas.drawRoundRect(
            box,
            box.height() / 2f,
            box.height() / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.WHITE, 190) },
        )
        canvas.drawText(label, box.left + padH, box.top + padV + text.textSize * 0.95f, text)
    }

    private fun drawCaption(canvas: Canvas, s: Float, caption: String, ink: Int) {
        val banner = RectF(s * 0.05f, s * 0.735f, s * 0.95f, s * 0.955f)
        canvas.drawRoundRect(
            banner,
            s * 0.035f,
            s * 0.035f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(ink, 235) },
        )

        val padding = s * 0.03f
        val area = RectF(
            banner.left + padding,
            banner.top + s * 0.012f,
            banner.right - padding,
            banner.bottom - s * 0.012f,
        )
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(FONT_FAMILY, Typeface.BOLD)
        }
        val lines = fitLines(caption.trim(), text, area.width(), maxLines = 2, maxTextSize = s * 0.115f)
        if (lines.isEmpty()) return
        val lineHeight = text.textSize * 1.12f
        val totalHeight = lineHeight * lines.size
        var baseline = area.centerY() - totalHeight / 2f + text.textSize * 0.86f
        for (line in lines) {
            canvas.drawText(line, area.centerX(), baseline, text)
            baseline += lineHeight
        }
    }

    /** 해외 스타일: 위·아래 검은 띠에 흰 글씨(테두리 있는 클래식 밈 자막). */
    private fun drawImpactBand(canvas: Canvas, s: Float, top: Boolean, text: String, ink: Int) {
        val bandHeight = s * 0.155f
        val bandTop = if (top) 0f else s - bandHeight
        canvas.drawRect(
            0f,
            bandTop,
            s,
            bandTop + bandHeight,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(ink, 205) },
        )

        val area = RectF(s * 0.05f, bandTop + s * 0.02f, s * 0.95f, bandTop + bandHeight - s * 0.02f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(FONT_FAMILY, Typeface.BOLD)
        }
        val stroke = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.011f
            color = Color.BLACK
        }
        val lines = fitLines(text.trim(), fill, area.width(), maxLines = 2, maxTextSize = s * 0.10f)
        if (lines.isEmpty()) return
        val lineHeight = fill.textSize * 1.08f
        var baseline = area.centerY() - (lineHeight * lines.size) / 2f + fill.textSize * 0.84f
        for (line in lines) {
            canvas.drawText(line, area.centerX(), baseline, stroke)
            canvas.drawText(line, area.centerX(), baseline, fill)
            baseline += lineHeight
        }
    }

    /** 오른쪽 위 한국/해외 표시(🇰🇷 / 🌎). */
    private fun drawCountryBadge(canvas: Canvas, s: Float, country: MemeCountry) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = s * 0.075f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(country.flag, s * 0.96f, s * 0.12f, paint)
    }

    /** 짤마다 정한 이모지를 얼굴 옆에 크게 그린다. */
    private fun drawEmoji(canvas: Canvas, s: Float, meme: Meme) {
        if (meme.emoji.isBlank()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = s * 0.19f
            textAlign = Paint.Align.CENTER
            alpha = 230
        }
        val x = s * 0.82f
        val y = s * 0.32f
        canvas.drawText(meme.emoji, x, y, paint)
    }

    /**
     * 자막을 띠 안에 맞춘다. 낱말 단위로 최대 [maxLines] 줄까지 나누고,
     * 그래도 넘치면 글자를 줄인다.
     */
    private fun fitLines(
        text: String,
        paint: Paint,
        maxWidth: Float,
        maxLines: Int,
        maxTextSize: Float,
    ): List<String> {
        if (text.isEmpty()) return emptyList()
        var textSize = maxTextSize
        while (true) {
            paint.textSize = textSize
            val lines = wrap(text, paint, maxWidth, maxLines)
            val widest = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
            if (widest <= maxWidth || textSize <= maxTextSize * 0.45f) return lines
            textSize -= maxTextSize * 0.04f
        }
    }

    private fun wrap(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val words = text.split(' ').filter { it.isNotEmpty() }
        if (words.size <= 1) return listOf(text)
        val lines = ArrayList<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (current.isEmpty() || paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        if (lines.size <= maxLines) return lines

        // 줄이 너무 많으면 앞의 (maxLines-1)줄 + 나머지를 마지막 줄에 합친다.
        val head = lines.take(maxLines - 1)
        val tail = lines.drop(maxLines - 1).joinToString(" ")
        return head + tail
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    // ──────────────────────────────────────────────────────────────── 얼굴

    /** 표정 하나를 얼굴 위에 그린다. 눈·입·장식만 바꾸면 표정이 달라진다. */
    private class FacePainter(private val canvas: Canvas, private val s: Float, private val ink: Int) {

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.016f
            strokeCap = Paint.Cap.ROUND
            color = ink
        }

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ink
        }

        fun paint(face: MemeFace, cx: Float, cy: Float, r: Float) {
            val eyeY = cy - r * 0.12f
            val eyeDx = r * 0.38f
            val eyeR = r * 0.115f

            when (face) {
                MemeFace.SMILE, MemeFace.OK -> {
                    roundEyes(cx - eyeDx, eyeY, eyeR)
                    roundEyes(cx + eyeDx, eyeY, eyeR)
                    smile(cx, cy, r)
                    if (face == MemeFace.OK) sparkles(cx, cy, r)
                }

                MemeFace.THUMBS -> {
                    roundEyes(cx - eyeDx, eyeY, eyeR)
                    roundEyes(cx + eyeDx, eyeY, eyeR)
                    smile(cx, cy, r)
                    sparkles(cx, cy, r)
                }

                MemeFace.LAUGH, MemeFace.CHEER -> {
                    closedHappyEyes(cx - eyeDx, eyeY, r)
                    closedHappyEyes(cx + eyeDx, eyeY, r)
                    laughMouth(cx, cy, r)
                    sparkles(cx, cy, r)
                }

                MemeFace.SAD, MemeFace.CRY -> {
                    roundEyes(cx - eyeDx, eyeY, eyeR)
                    roundEyes(cx + eyeDx, eyeY, eyeR)
                    frown(cx, cy, r)
                    if (face == MemeFace.CRY) {
                        tear(cx - eyeDx, eyeY + r * 0.2f, r * 0.1f)
                        tear(cx + eyeDx, eyeY + r * 0.2f, r * 0.1f)
                    } else {
                        sweat(cx + r * 0.78f, cy - r * 0.5f, r * 0.14f)
                    }
                }

                MemeFace.ANGRY -> {
                    brows(cx, eyeY, eyeDx, r)
                    roundEyes(cx - eyeDx, eyeY, eyeR * 0.9f)
                    roundEyes(cx + eyeDx, eyeY, eyeR * 0.9f)
                    frown(cx, cy, r)
                    angerMark(cx + r * 0.72f, cy - r * 0.66f, r * 0.16f)
                }

                MemeFace.SHOCK -> {
                    wideEyes(cx - eyeDx, eyeY, eyeR * 1.25f)
                    wideEyes(cx + eyeDx, eyeY, eyeR * 1.25f)
                    canvas.drawCircle(cx, cy + r * 0.34f, r * 0.14f, stroke)
                    sweat(cx + r * 0.82f, cy - r * 0.55f, r * 0.17f)
                }

                MemeFace.TIRED -> {
                    flatEyes(cx - eyeDx, eyeY, r)
                    flatEyes(cx + eyeDx, eyeY, r)
                    flatMouth(cx, cy, r)
                    sweat(cx + r * 0.8f, cy - r * 0.5f, r * 0.14f)
                }

                MemeFace.SLEEPY -> {
                    closedCalmEyes(cx - eyeDx, r, eyeY)
                    closedCalmEyes(cx + eyeDx, r, eyeY)
                    canvas.drawCircle(cx, cy + r * 0.36f, r * 0.07f, stroke)
                    zzz(cx + r * 0.7f, cy - r * 0.75f, r * 0.3f)
                }

                MemeFace.SMUG -> {
                    slantEyes(cx - eyeDx, eyeY, r)
                    slantEyes(cx + eyeDx, eyeY, r)
                    smirk(cx, cy, r, mirrored = false)
                    sparkle(cx + r * 0.82f, cy - r * 0.62f, r * 0.2f)
                }

                MemeFace.LOVE -> {
                    heart(cx - eyeDx, eyeY, r * 0.2f)
                    heart(cx + eyeDx, eyeY, r * 0.2f)
                    smile(cx, cy, r)
                    sparkles(cx, cy, r)
                }

                MemeFace.DIZZY -> {
                    crossEyes(cx - eyeDx, eyeY, r * 0.16f)
                    crossEyes(cx + eyeDx, eyeY, r * 0.16f)
                    wavyMouth(cx, cy + r * 0.34f, r * 0.34f)
                }

                MemeFace.COOL -> {
                    sunglasses(cx, eyeY, eyeDx * 1.5f, r * 0.2f)
                    smirk(cx, cy, r, mirrored = true)
                }

                MemeFace.WORRY -> {
                    roundEyes(cx - eyeDx, eyeY, eyeR * 0.85f)
                    roundEyes(cx + eyeDx, eyeY, eyeR * 0.85f)
                    wavyMouth(cx, cy + r * 0.34f, r * 0.3f)
                    sweat(cx + r * 0.82f, cy - r * 0.5f, r * 0.16f)
                }
            }
        }

        private fun roundEyes(x: Float, y: Float, r: Float) {
            canvas.drawCircle(x, y, r, fill)
        }

        private fun wideEyes(x: Float, y: Float, r: Float) {
            canvas.drawCircle(x, y, r, fill)
            canvas.drawCircle(
                x - r * 0.3f,
                y - r * 0.35f,
                r * 0.28f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
            )
        }

        private fun closedHappyEyes(x: Float, y: Float, r: Float) {
            val path = Path()
            path.moveTo(x - r * 0.22f, y + r * 0.05f)
            path.quadTo(x, y - r * 0.18f, x + r * 0.22f, y + r * 0.05f)
            canvas.drawPath(path, stroke)
        }

        private fun closedCalmEyes(x: Float, r: Float, y: Float) {
            canvas.drawLine(x - r * 0.2f, y, x + r * 0.2f, y, stroke)
        }

        private fun flatEyes(x: Float, y: Float, r: Float) {
            canvas.drawLine(x - r * 0.18f, y, x + r * 0.18f, y, stroke)
        }

        private fun slantEyes(x: Float, y: Float, r: Float) {
            canvas.drawLine(x - r * 0.18f, y - r * 0.04f, x + r * 0.18f, y + r * 0.04f, stroke)
        }

        private fun crossEyes(x: Float, y: Float, size: Float) {
            canvas.drawLine(x - size, y - size, x + size, y + size, stroke)
            canvas.drawLine(x + size, y - size, x - size, y + size, stroke)
        }

        private fun brows(cx: Float, eyeY: Float, eyeDx: Float, r: Float) {
            val browY = eyeY - r * 0.28f
            canvas.drawLine(cx - eyeDx - r * 0.2f, browY - r * 0.06f, cx - eyeDx + r * 0.2f, browY + r * 0.1f, stroke)
            canvas.drawLine(cx + eyeDx - r * 0.2f, browY + r * 0.1f, cx + eyeDx + r * 0.2f, browY - r * 0.06f, stroke)
        }

        private fun sunglasses(cx: Float, y: Float, halfWidth: Float, h: Float) {
            val lens = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
            val rect = RectF(cx - halfWidth, y - h, cx + halfWidth, y + h)
            canvas.drawRoundRect(rect, h * 0.55f, h * 0.55f, lens)
            canvas.drawRect(cx - h * 0.35f, y - h * 0.18f, cx + h * 0.35f, y + h * 0.18f, lens)
        }

        private fun smile(cx: Float, cy: Float, r: Float) {
            val rect = RectF(cx - r * 0.42f, cy + r * 0.02f, cx + r * 0.42f, cy + r * 0.48f)
            canvas.drawArc(rect, 15f, 150f, false, stroke)
        }

        private fun frown(cx: Float, cy: Float, r: Float) {
            val rect = RectF(cx - r * 0.42f, cy + r * 0.26f, cx + r * 0.42f, cy + r * 0.72f)
            canvas.drawArc(rect, 195f, 150f, false, stroke)
        }

        private fun flatMouth(cx: Float, cy: Float, r: Float) {
            canvas.drawLine(cx - r * 0.3f, cy + r * 0.42f, cx + r * 0.3f, cy + r * 0.42f, stroke)
        }

        private fun laughMouth(cx: Float, cy: Float, r: Float) {
            val rect = RectF(cx - r * 0.38f, cy + r * 0.02f, cx + r * 0.38f, cy + r * 0.62f)
            val mouth = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = ink
            }
            canvas.drawArc(rect, 10f, 160f, true, mouth)
            val tongue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor("#FF6B81")
            }
            canvas.drawOval(
                RectF(cx - r * 0.16f, cy + r * 0.34f, cx + r * 0.16f, cy + r * 0.56f),
                tongue,
            )
        }

        private fun smirk(cx: Float, cy: Float, r: Float, mirrored: Boolean) {
            val direction = if (mirrored) -1f else 1f
            val path = Path()
            path.moveTo(cx - r * 0.3f * direction, cy + r * 0.40f)
            path.quadTo(cx + r * 0.05f * direction, cy + r * 0.56f, cx + r * 0.34f * direction, cy + r * 0.32f)
            canvas.drawPath(path, stroke)
        }

        private fun wavyMouth(cx: Float, cy: Float, width: Float) {
            val path = Path()
            val step = width / 4f
            path.moveTo(cx - width / 2f, cy)
            path.quadTo(cx - step, cy - width * 0.28f, cx - width * 0.02f, cy)
            path.quadTo(cx + step, cy + width * 0.28f, cx + width / 2f, cy)
            canvas.drawPath(path, stroke)
        }

        private fun heart(cx: Float, cy: Float, size: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.parseColor("#FF4D6D")
            }
            val path = Path()
            path.moveTo(cx, cy + size * 0.95f)
            path.cubicTo(cx - size * 1.5f, cy - size * 0.1f, cx - size * 0.62f, cy - size * 1.15f, cx, cy - size * 0.35f)
            path.cubicTo(cx + size * 0.62f, cy - size * 1.15f, cx + size * 1.5f, cy - size * 0.1f, cx, cy + size * 0.95f)
            path.close()
            canvas.drawPath(path, paint)
        }

        private fun tear(x: Float, y: Float, size: Float) {
            drop(x, y, size, Color.parseColor("#4DABF7"))
        }

        private fun sweat(x: Float, y: Float, size: Float) {
            drop(x, y, size, Color.parseColor("#8FD3FF"))
        }

        private fun drop(x: Float, y: Float, size: Float, color: Int) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.color = color
            }
            val path = Path()
            path.moveTo(x, y - size)
            path.quadTo(x + size, y + size * 0.5f, x, y + size)
            path.quadTo(x - size, y + size * 0.5f, x, y - size)
            path.close()
            canvas.drawPath(path, paint)
        }

        private fun angerMark(x: Float, y: Float, size: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s * 0.012f
                strokeCap = Paint.Cap.ROUND
                color = Color.parseColor("#E03131")
            }
            canvas.drawLine(x - size, y - size * 0.5f, x - size, y + size * 0.5f, paint)
            canvas.drawLine(x + size, y - size * 0.5f, x + size, y + size * 0.5f, paint)
            canvas.drawLine(x - size * 0.5f, y - size, x + size * 0.5f, y - size, paint)
            canvas.drawLine(x - size * 0.5f, y + size, x + size * 0.5f, y + size, paint)
        }

        private fun sparkle(x: Float, y: Float, size: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            val inner = size * 0.28f
            val path = Path()
            path.moveTo(x, y - size)
            path.lineTo(x + inner, y - inner)
            path.lineTo(x + size, y)
            path.lineTo(x + inner, y + inner)
            path.lineTo(x, y + size)
            path.lineTo(x - inner, y + inner)
            path.lineTo(x - size, y)
            path.lineTo(x - inner, y - inner)
            path.close()
            canvas.drawPath(path, paint)
        }

        private fun sparkles(cx: Float, cy: Float, r: Float) {
            sparkle(cx - r * 0.92f, cy - r * 0.7f, r * 0.2f)
            sparkle(cx + r * 0.95f, cy - r * 0.55f, r * 0.16f)
            sparkle(cx + r * 0.8f, cy + r * 0.3f, r * 0.12f)
        }

        private fun zzz(x: Float, y: Float, size: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s * 0.012f
                strokeCap = Paint.Cap.ROUND
                color = ink
            }
            for (i in 0..2) {
                val offset = size * 0.5f * i
                val len = size * (0.9f - i * 0.18f)
                canvas.drawLine(x + offset, y - offset, x + offset + len, y - offset, paint)
                canvas.drawLine(x + offset + len, y - offset, x + offset, y - offset + len, paint)
                canvas.drawLine(x + offset, y - offset + len, x + offset + len, y - offset + len, paint)
            }
        }
    }
}
