package com.kkabi.kmeme.data

import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeSource
import com.kkabi.kmeme.core.WebMemeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/** 요청 결과. 실패는 이유를 담아 화면에 그대로 안내한다. */
sealed interface FetchResult {
    data class Ok(val body: String) : FetchResult

    data class Failed(val reason: String) : FetchResult
}

/** 주소 하나를 읽어 오는 일. 테스트에서는 가짜 구현으로 바꿔 끼운다. */
fun interface WebFetcher {
    suspend fun fetch(url: String): FetchResult
}

/**
 * `HttpURLConnection` 으로 글(JSON)을 받는다. 앱에 이미 들어 있는 안드로이드 기본 클래스만 쓴다.
 *
 * - 8초 안에 응답이 없으면 포기한다(화면이 멈춘 것처럼 보이지 않게).
 * - 1MB 가 넘는 응답은 읽지 않는다.
 * - 실패는 [FetchResult.Failed] 로 돌려주고, 예외를 화면까지 던지지 않는다.
 */
class UrlFetcher(
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MS,
    private val maxBytes: Int = DEFAULT_MAX_BYTES,
) : WebFetcher {

    override suspend fun fetch(url: String): FetchResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMillis
                readTimeout = timeoutMillis
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json,image/*;q=0.8,*/*;q=0.5")
                setRequestProperty("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.8")
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                return@withContext FetchResult.Failed("HTTP $status")
            }
            val body = connection.inputStream.use { readLimited(it, maxBytes) }
            if (body.isBlank()) FetchResult.Failed("빈 응답") else FetchResult.Ok(body)
        } catch (e: UnknownHostException) {
            FetchResult.Failed("인터넷에 연결되어 있지 않아요")
        } catch (e: IOException) {
            FetchResult.Failed("연결이 끊겼어요")
        } catch (t: Throwable) {
            FetchResult.Failed("요청을 마치지 못했어요")
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun readLimited(stream: InputStream, limit: Int): String {
        val buffer = ByteArray(8 * 1024)
        val out = ByteArrayOutputStream(minOf(limit, 64 * 1024))
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) break
            out.write(buffer, 0, read)
        }
        return out.toString("UTF-8")
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 8_000
        const val DEFAULT_MAX_BYTES = 1_000_000
        const val USER_AGENT = "KkabiMemeApp/1.0 (Android)"
    }
}

/** 인터넷 검색 한 번의 결과. [notices] 는 화면에 그대로 보여 주는 안내 문구다. */
data class OnlineSearchOutcome(
    val memes: List<Meme> = emptyList(),
    val notices: List<String> = emptyList(),
    val query: String = "",
    /** 템플릿을 미리 받아 둔 캐시에서 썼는지(오프라인일 때 true). */
    val fromCache: Boolean = false,
) {
    val isEmpty: Boolean get() = memes.isEmpty()
}

/**
 * 인터넷 밈 검색 소스.
 *
 * API 키 없이 쓸 수 있는 공개 소스 세 곳을 함께 쓴다.
 * 1. **Imgflip** — 밈 템플릿 100종(이름·사용 횟수).
 * 2. **memegen.link** — 밈 템플릿 200여 종(이름·키워드).
 * 3. **Openverse** — CC 라이선스 이미지 검색(한국어 검색어도 동작, 작가·라이선스 포함).
 *
 * 한 소스가 실패해도 나머지 결과는 그대로 보여 주고(graceful fallback), 실패한 소스는
 * [OnlineSearchOutcome.notices] 로 알린다. 이미 받아 둔 템플릿이 있으면 오프라인에서도 그것만 보여 준다.
 * 성인물로 표시된 결과와 위험한 낱말이 든 결과는 [WebMemeParser] 단계에서 걸러진다.
 *
 * @param fetcher 테스트에서 가짜 응답을 넣기 위해 열어 둔다.
 * @param clock 캐시 만료·만든 시각 계산용(테스트에서 고정).
 */
class WebMemeSource(
    private val fetcher: WebFetcher = UrlFetcher(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) : MemeSource {

    @Volatile
    private var imgflipCache: List<Meme> = emptyList()

    @Volatile
    private var imgflipCachedAt: Long = 0L

    @Volatile
    private var memegenCache: List<Meme> = emptyList()

    @Volatile
    private var memegenCachedAt: Long = 0L

    /** 앱 안 카탈로그 대신 인터넷 인기 템플릿을 준다([MemeSource] 구현). */
    override suspend fun load(): List<Meme> = templates().sortedByDescending { it.popularity }

    /** 받아 둔 템플릿(없으면 빈 목록). 네트워크 없이 쓸 수 있다. */
    fun cachedTemplates(): List<Meme> = WebMemeParser.merge(imgflipCache, memegenCache)

    /**
     * 검색어로 인터넷 밈을 찾는다.
     *
     * @param limit 전체 결과 상한.
     * @param includeTemplates 템플릿(Imgflip·memegen) 검색을 포함할지.
     * @param includeImages Openverse 이미지 검색을 포함할지.
     */
    suspend fun search(
        query: String,
        limit: Int = DEFAULT_LIMIT,
        includeTemplates: Boolean = true,
        includeImages: Boolean = true,
    ): OnlineSearchOutcome {
        if (limit <= 0) return OnlineSearchOutcome(query = query)
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return OnlineSearchOutcome(query = query)

        val startedWithCache = imgflipCache.isNotEmpty() || memegenCache.isNotEmpty()
        val encoded = encode(trimmed)

        return coroutineScope {
            val imgflipTask = if (includeTemplates) async { imgflipWithStatus() } else null
            val memegenTask = if (includeTemplates) async { memegenWithStatus() } else null
            val openverseTask = if (includeImages) {
                async {
                    requestImages(
                        url = OPENVERSE_URL.format(encoded, IMAGE_PER_SOURCE),
                        parse = { body -> WebMemeParser.openverseImages(body, clock()) },
                        label = WebMemeParser.SOURCE_OPENVERSE,
                    )
                }
            } else {
                null
            }

            val imgflip = imgflipTask?.await()
            val memegen = memegenTask?.await()
            val openverse = openverseTask?.await()

            val notices = ArrayList<String>(3)
            imgflip?.second?.let { notices += it }
            memegen?.second?.let { notices += it }
            openverse?.second?.let { notices += it }

            val templateMatches = if (includeTemplates) {
                WebMemeParser.merge(
                    WebMemeParser.searchTemplates(imgflip?.first.orEmpty(), trimmed, limit = TEMPLATE_RESULTS),
                    WebMemeParser.searchTemplates(memegen?.first.orEmpty(), trimmed, limit = TEMPLATE_RESULTS),
                )
            } else {
                emptyList()
            }
            val images = openverse?.first.orEmpty()

            val merged = WebMemeParser.merge(templateMatches, images).take(limit)
            // 템플릿을 새로 받지 못해 받아 둔 목록으로 보여 준 경우(오프라인 등).
            val fromCache = startedWithCache && notices.any {
                it.startsWith("${WebMemeParser.SOURCE_IMGFLIP}: ") || it.startsWith("${WebMemeParser.SOURCE_MEMEGEN}: ")
            }
            if (merged.isEmpty() && notices.isEmpty()) {
                notices += "\"$trimmed\" 로 찾은 인터넷 짤이 없어요"
            }
            OnlineSearchOutcome(
                memes = merged,
                notices = notices,
                query = trimmed,
                fromCache = fromCache,
            )
        }
    }

    /**
     * 사진 소스 하나에 요청한다. 실패해도 예외를 던지지 않고 (빈 목록, 안내)를 준다.
     */
    private suspend fun requestImages(
        url: String,
        parse: (String) -> List<Meme>,
        label: String,
    ): Pair<List<Meme>, String?> = when (val result = fetcher.fetch(url)) {
        is FetchResult.Ok -> {
            val parsed = runCatching { parse(result.body) }.getOrNull()
            if (parsed == null) emptyList<Meme>() to "$label 응답을 읽지 못했어요" else parsed to null
        }

        is FetchResult.Failed -> emptyList<Meme>() to "$label: ${result.reason}"
    }

    /** 받아 둔 템플릿 두 목록을 합친 것. */
    private suspend fun templates(): List<Meme> = coroutineScope {
        val imgflip = async { imgflipWithStatus().first }
        val memegen = async { memegenWithStatus().first }
        WebMemeParser.merge(imgflip.await(), memegen.await())
    }

    /** Imgflip 템플릿. [TEMPLATE_TTL_MS] 동안은 다시 받지 않는다. 실패하면 받아 둔 것을 쓴다. */
    private suspend fun imgflipWithStatus(): Pair<List<Meme>, String?> {
        val now = clock()
        val cached = imgflipCache
        if (cached.isNotEmpty() && now - imgflipCachedAt in 0 until TEMPLATE_TTL_MS) return cached to null
        return when (val result = fetcher.fetch(IMGFLIP_URL)) {
            is FetchResult.Ok -> {
                val parsed = runCatching { WebMemeParser.imgflipTemplates(result.body, now) }.getOrElse { emptyList() }
                if (parsed.isNotEmpty()) {
                    imgflipCache = parsed
                    imgflipCachedAt = now
                    parsed to null
                } else {
                    cached to "Imgflip: 템플릿 목록을 읽지 못했어요"
                }
            }

            is FetchResult.Failed -> cached to "Imgflip: ${result.reason}"
        }
    }

    /** memegen.link 템플릿. 실패하면 받아 둔 것을 쓴다. */
    private suspend fun memegenWithStatus(): Pair<List<Meme>, String?> {
        val now = clock()
        val cached = memegenCache
        if (cached.isNotEmpty() && now - memegenCachedAt in 0 until TEMPLATE_TTL_MS) return cached to null
        return when (val result = fetcher.fetch(MEMEGEN_URL)) {
            is FetchResult.Ok -> {
                val parsed = runCatching { WebMemeParser.memegenTemplates(result.body, now) }.getOrElse { emptyList() }
                if (parsed.isNotEmpty()) {
                    memegenCache = parsed
                    memegenCachedAt = now
                    parsed to null
                } else {
                    cached to "memegen.link: 템플릿 목록을 읽지 못했어요"
                }
            }

            is FetchResult.Failed -> cached to "memegen.link: ${result.reason}"
        }
    }

    companion object {
        const val IMGFLIP_URL = "https://api.imgflip.com/get_memes"
        const val MEMEGEN_URL = "https://api.memegen.link/templates"

        /** `%1$s` 검색어, `%2$d` 개수. 성인물 제외(mature=false)와 CC 라이선스만 요청한다. */
        const val OPENVERSE_URL =
            "https://api.openverse.org/v1/images/?q=%1\$s&page_size=%2\$d&mature=false&license_type=all-cc"

        const val DEFAULT_LIMIT = 30
        const val IMAGE_PER_SOURCE = 12
        const val TEMPLATE_RESULTS = 12

        /** 템플릿 목록은 거의 바뀌지 않으니 6시간 동안 기억한다. */
        const val TEMPLATE_TTL_MS = 6 * 60 * 60 * 1000L

        /** 검색어를 주소에 넣을 수 있게 바꾼다(공백은 +, 한글은 UTF-8 퍼센트 인코딩). */
        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
