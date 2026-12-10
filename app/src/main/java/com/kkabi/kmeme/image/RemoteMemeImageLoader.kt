package com.kkabi.kmeme.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.kkabi.kmeme.core.Meme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * 인터넷 짤(`imageUrl` 이 있는 밈)의 그림을 받아 와 캐시한다.
 *
 * - 내려받기·디코딩은 모두 [Dispatchers.IO] 에서 한다(화면 스레드에서 네트워크를 타지 않는다).
 * - 너무 큰 원본은 [MAX_PX] 이하로 줄여서 디코딩한다(메모리·데이터 절약).
 * - 메모리 LRU(12MB 남짓) → `cacheDir/memes_remote` 디스크 캐시 순서로 찾는다.
 * - 실패하면 null 을 주고, 화면은 앱이 직접 그린 플레이스홀더를 보여 준다.
 *
 * 앱 안에서 그린 짤은 이 로더를 쓰지 않는다([MemeImageRenderer] 가 바로 그린다).
 */
object RemoteMemeImageLoader {

    /** 받아 둔 그림의 최대 변(px). 이보다 크면 줄여서 디코딩한다. */
    const val MAX_PX = 512

    /** 한 장에 이만큼(바이트) 넘게 오면 받지 않는다. */
    private const val MAX_BYTES = 6 * 1024 * 1024

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val CACHE_DIR = "memes_remote"
    private const val CACHE_VERSION = 1

    /** 값 크기를 KB 로 세어 12MB 까지 담는다. */
    private val memoryCache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** 같은 그림을 두 곳에서 동시에 받지 않게 하는 잠금(키별). */
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** 인터넷 짤의 그림을 메모리에서 바로 꺼낸다(없으면 null). */
    fun peek(meme: Meme, px: Int = MAX_PX): Bitmap? = memoryCache.get(keyOf(meme, normalize(px)))

    /** 메모리 → 디스크 순서로 찾는다. 네트워크는 타지 않는다. */
    fun cached(context: Context, meme: Meme, px: Int = MAX_PX): Bitmap? {
        val size = normalize(px)
        peek(meme, size)?.let { return it }
        val file = cacheFile(context, meme, size)
        if (!file.exists()) return null
        val bitmap = runCatching { decode(file.readBytes(), size) }.getOrNull() ?: return null
        memoryCache.put(keyOf(meme, size), bitmap)
        return bitmap
    }

    /**
     * 그림을 준비한다. 캐시에 있으면 그것을, 없으면 내려받아 준다.
     *
     * @param allowNetwork false 면 캐시만 본다(데이터 절약 모드에서 눌러야 받게 할 때).
     * @return 준비된 그림. 실패하면 null.
     */
    suspend fun load(context: Context, meme: Meme, px: Int = MAX_PX, allowNetwork: Boolean = true): Bitmap? {
        val size = normalize(px)
        cached(context, meme, size)?.let { return it }
        if (!allowNetwork) return null
        val url = meme.imageUrl?.takeIf { it.isNotBlank() } ?: return null
        val lock = locks.getOrPut(keyOf(meme, size)) { Mutex() }
        return lock.withLock {
            // 잠금을 기다리는 동안 다른 곳에서 이미 받아 뒀을 수 있다.
            cached(context, meme, size)?.let { return@withLock it }
            val bytes = withContext(Dispatchers.IO) { download(url) } ?: return@withLock null
            val bitmap = withContext(Dispatchers.Default) { decode(bytes, size) } ?: return@withLock null
            withContext(Dispatchers.IO) { writeCache(context, meme, size, bytes) }
            memoryCache.put(keyOf(meme, size), bitmap)
            bitmap
        }
    }

    /**
     * 클립보드 복사·공유·갤러리 저장 전에 그림을 준비한다.
     * @return 준비됐으면 true.
     */
    suspend fun ensure(context: Context, meme: Meme, px: Int = MAX_PX): Boolean =
        if (!meme.isOnline) true else load(context, meme, px) != null

    /** 목록을 화면 밖에서 미리 받아 둔다(네 장씩 나눠서, 실패는 무시). */
    fun prefetch(context: Context, memes: List<Meme>, px: Int = MAX_PX, allowNetwork: Boolean = true) {
        val targets = memes.filter { it.isOnline }.distinctBy { it.id }
        if (targets.isEmpty()) return
        val appContext = context.applicationContext
        val size = normalize(px)
        MEMORY_SCOPE.launch {
            targets.chunked(PREFETCH_PARALLEL).forEach { chunk ->
                coroutineScope {
                    chunk.map { meme ->
                        async { runCatching { load(appContext, meme, size, allowNetwork) } }
                    }.awaitAll()
                }
            }
        }
    }

    /** 메모리·디스크 캐시를 모두 비운다. */
    fun clear(context: Context) {
        memoryCache.evictAll()
        runCatching {
            File(context.cacheDir, CACHE_DIR).listFiles()?.forEach { it.delete() }
        }
    }

    /** 메모리만 비운다(디스크 캐시는 남긴다). */
    fun trimMemory() {
        memoryCache.evictAll()
    }

    /** 지금까지 받아 둔 그림 파일 수·용량(설정 화면 표시용). */
    fun cacheStats(context: Context): Pair<Int, Long> {
        val files = File(context.cacheDir, CACHE_DIR).listFiles() ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    // ─────────────────────────────────────────────────────── 내려받기·디코딩

    private fun download(url: String): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "KkabiMemeApp/1.0 (Android)")
                setRequestProperty("Accept", "image/*")
            }
            val status = connection.responseCode
            if (status !in 200..299) return null
            val declared = connection.contentLengthLong
            if (declared > MAX_BYTES) return null
            connection.inputStream.use { readLimited(it) }
        } catch (e: IOException) {
            null
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun readLimited(stream: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(64 * 1024)
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_BYTES) return null
            out.write(buffer, 0, read)
        }
        return if (out.size() == 0) null else out.toByteArray()
    }

    /** [MAX_PX] 이하로 줄여 디코딩한다. */
    private fun decode(bytes: ByteArray, px: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= px && sample * 2 <= 16) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return scaleDown(decoded, px)
    }

    /** 한 변이 [px] 를 넘으면 비율을 지켜 줄인다(원본이 작으면 그대로). */
    private fun scaleDown(bitmap: Bitmap, px: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= px) return bitmap
        val ratio = px.toFloat() / longest
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    // ─────────────────────────────────────────────────────── 디스크 캐시

    private fun keyOf(meme: Meme, px: Int): String = "${meme.id}@${normalize(px)}"

    private fun normalize(px: Int): Int = px.coerceIn(64, MAX_PX)

    private fun cacheFile(context: Context, meme: Meme, px: Int): File {
        val safe = meme.id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64)
        val suffix = Integer.toHexString(meme.id.hashCode())
        return File(File(context.cacheDir, CACHE_DIR), "v${CACHE_VERSION}_${safe}_${suffix}_$px.img")
    }

    private fun writeCache(context: Context, meme: Meme, px: Int, bytes: ByteArray) {
        runCatching {
            val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
            // 캐시가 너무 커지지 않게 200장을 넘으면 오래된 것부터 지운다.
            val files = dir.listFiles()
            if (files != null && files.size > MAX_FILES) {
                files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
            }
            val file = cacheFile(context, meme, px)
            FileOutputStream(file).use { out -> out.write(bytes) }
        }
    }

    private const val MAX_FILES = 200
    private const val PREFETCH_PARALLEL = 4

    private val MEMORY_SCOPE = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO,
    )
}
