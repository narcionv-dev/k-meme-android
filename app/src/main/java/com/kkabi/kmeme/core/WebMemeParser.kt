package com.kkabi.kmeme.core

/**
 * 인터넷 밈 검색 응답(JSON)을 앱의 [Meme] 으로 바꾸고, 위험한 결과를 걸러 내고, 중복을 정리한다.
 *
 * 네트워크를 타지 않는 순수 변환만 모아 두어 단위 테스트에서 실제 응답 모양으로 그대로 확인한다.
 * 실제 요청은 [com.kkabi.kmeme.data.WebMemeSource] 가 한다.
 *
 * 쓰는 공개 소스(모두 API 키 없이 동작한다):
 * - **Imgflip** (`api.imgflip.com/get_memes`) : 밈 템플릿 100종. 이름·이미지 주소·사용 횟수.
 * - **memegen.link** (`api.memegen.link/templates`) : 밈 템플릿 200여 종. 이름·키워드·빈 이미지.
 * - **Openverse** (`api.openverse.org`) : CC 라이선스 이미지 검색. 작가·라이선스·성인물 표시가 함께 온다.
 */
object WebMemeParser {

    const val SOURCE_IMGFLIP = "Imgflip"
    const val SOURCE_MEMEGEN = "memegen.link"
    const val SOURCE_OPENVERSE = "Openverse"

    /** 인터넷 검색 결과가 붙는 분류 이름(앱 카탈로그의 13·12 분류와 섞이지 않게 따로 둔다). */
    const val ONLINE_CATEGORY = "🌐 인터넷"
    const val ONLINE_SITUATION = "인터넷 검색"

    private val HTML_TAG = Regex("<[^>]*>")
    private val URL_QUERY = Regex("[?#].*$")

    // ─────────────────────────────────────────────────────── Imgflip 템플릿

    /**
     * Imgflip `get_memes` 응답을 짤 목록으로 바꾼다.
     *
     * @param now 만든 시각으로 적을 값(에포크 밀리초).
     */
    fun imgflipTemplates(json: String?, now: Long = 0L): List<Meme> {
        val root = MiniJson.tryParse(json).asJsonObject()
        val list = root.jsonObject("data").jsonArray("memes")
        if (list.isEmpty()) return emptyList()
        val parsed = ArrayList<Meme>(list.size)
        for (item in list) {
            val map = item.asJsonObject()
            val remoteId = map.jsonString("id") ?: continue
            val name = map.jsonString("name")?.trim().orEmpty().ifBlank { "밈 템플릿" }
            val url = map.jsonString("url") ?: continue
            if (!url.startsWith("https://") && !url.startsWith("http://")) continue
            val captionCount = map.jsonInt("captions") ?: 0
            val meme = Meme(
                id = "web-imgflip-$remoteId",
                title = name,
                situation = "밈 템플릿",
                caption = name,
                category = "🌐 인터넷 템플릿",
                country = if (hasHangul(name)) MemeCountry.KOREA else MemeCountry.GLOBAL,
                imageUrl = url,
                emoji = "🌐",
                tags = templateTags(name),
                keywords = templateTags(name),
                popularity = (35 + (captionCount / 25_000).coerceIn(0, 65)),
                createdAt = now / 1000L,
                source = SOURCE_IMGFLIP,
                sourceUrl = "https://imgflip.com/meme/$remoteId",
                license = "Imgflip template",
                credit = "imgflip.com",
                palette = paletteFor("web-imgflip-$remoteId"),
            )
            if (MemeSafety.isSafe(meme)) parsed += meme
        }
        return parsed
    }

    /** 템플릿 이름에서 검색용 낱말을 뽑는다("Drake Hotline Bling" → drake, hotline, bling). */
    fun templateTags(name: String): List<String> {
        val words = name.lowercase()
            .split(Regex("[^0-9a-z가-힣]+"))
            .filter { it.length >= 2 }
        return (words + listOf("meme", "template", "밈", "짤")).distinct()
    }

    // ─────────────────────────────────────────────────────── Openverse 이미지

    /** Openverse 이미지 검색 응답을 짤 목록으로 바꾼다(성인물 표시된 결과는 버린다). */
    fun openverseImages(json: String?, now: Long = 0L): List<Meme> {
        val root = MiniJson.tryParse(json).asJsonObject()
        val results = root.jsonArray("results")
        if (results.isEmpty()) return emptyList()
        val parsed = ArrayList<Meme>(results.size)
        for (item in results) {
            val map = item.asJsonObject()
            if (map["mature"].asJsonBool() == true) continue
            val remoteId = map.jsonString("id") ?: continue
            val title = map.jsonString("title")?.let { cleanText(it) }?.ifBlank { null } ?: "인터넷 짤"
            val imageUrl = map.jsonString("thumbnail") ?: map.jsonString("url") ?: continue
            val landing = map.jsonString("foreign_landing_url") ?: map.jsonString("detail_url").orEmpty()
            val license = listOfNotNull(map.jsonString("license"), map.jsonString("license_version")).joinToString(" ")
            val creator = map.jsonString("creator").orEmpty()
            val provider = map.jsonString("source") ?: map.jsonString("provider").orEmpty()
            val meme = Meme(
                id = "web-ov-" + remoteId.replace("-", ""),
                title = title,
                situation = ONLINE_SITUATION,
                caption = title,
                category = ONLINE_CATEGORY,
                country = if (hasHangul(title)) MemeCountry.KOREA else MemeCountry.GLOBAL,
                imageUrl = imageUrl,
                emoji = "🌐",
                tags = listOfNotNull(provider.ifBlank { null }, license.ifBlank { null }) + templateTags(title).take(6),
                keywords = templateTags(title),
                popularity = 55,
                createdAt = now / 1000L,
                source = SOURCE_OPENVERSE,
                sourceUrl = landing,
                license = license,
                credit = creator,
                palette = paletteFor("web-ov-$remoteId"),
            )
            if (MemeSafety.isSafe(meme)) parsed += meme
        }
        return parsed
    }

    // ─────────────────────────────────────────────────────── memegen.link 템플릿

    /**
     * memegen.link `templates` 응답(배열)을 짤 목록으로 바꾼다.
     *
     * 응답은 `[{id, name, lines, blank, source, keywords}, …]` 모양이고, `blank` 가 글자 없는
     * 템플릿 이미지 주소다.
     */
    fun memegenTemplates(json: String?, now: Long = 0L): List<Meme> {
        val list = MiniJson.tryParse(json).asJsonArray()
        if (list.isEmpty()) return emptyList()
        val parsed = ArrayList<Meme>(list.size)
        for (item in list) {
            val map = item.asJsonObject()
            val remoteId = map.jsonString("id") ?: continue
            val name = map.jsonString("name")?.trim().orEmpty().ifBlank { "밈 템플릿" }
            val imageUrl = map.jsonString("blank") ?: continue
            if (!imageUrl.startsWith("https://") && !imageUrl.startsWith("http://")) continue
            val keywords = map.jsonArray("keywords").mapNotNull { it.asJsonString() }
            val sourceUrl = map.jsonString("source") ?: "https://memegen.link/"
            val meme = Meme(
                id = "web-memegen-$remoteId",
                title = name,
                situation = "밈 템플릿",
                caption = name,
                category = "🌐 인터넷 템플릿",
                country = if (hasHangul(name)) MemeCountry.KOREA else MemeCountry.GLOBAL,
                imageUrl = imageUrl,
                emoji = "🌐",
                tags = (keywords + templateTags(name)).distinct(),
                keywords = (keywords + templateTags(name)).distinct(),
                popularity = 60,
                createdAt = now / 1000L,
                source = SOURCE_MEMEGEN,
                sourceUrl = sourceUrl,
                license = "memegen.link template",
                credit = "memegen.link",
                palette = paletteFor("web-memegen-$remoteId"),
            )
            if (MemeSafety.isSafe(meme)) parsed += meme
        }
        return parsed
    }

    // ─────────────────────────────────────────────────────── 템플릿 검색

    /**
     * Imgflip 템플릿 100종 안에서 검색어에 맞는 것을 고른다.
     *
     * 템플릿 이름은 영어라서, 한국어 검색어는 [englishHints] 로 영어 낱말을 함께 찾는다
     * (예: "퇴근" → work, monday). 맞는 게 없으면 인기 템플릿을 준다.
     */
    fun searchTemplates(templates: List<Meme>, query: String, limit: Int = 12): List<Meme> {
        if (limit <= 0) return emptyList()
        if (templates.isEmpty()) return emptyList()
        val hints = englishHints(query)
        if (hints.isEmpty()) {
            return templates.sortedByDescending { it.popularity }.take(limit)
        }
        val scored = templates.mapNotNull { meme ->
            val name = meme.title.lowercase()
            val score = hints.count { hint -> name.contains(hint) }
            if (score > 0) meme to score else null
        }.sortedWith(
            compareByDescending<Pair<Meme, Int>> { it.second }
                .thenByDescending { it.first.popularity },
        )
        if (scored.isEmpty()) return templates.sortedByDescending { it.popularity }.take(limit)
        return scored.map { it.first }.take(limit)
    }

    /**
     * 검색어에서 영어 밈 낱말을 뽑는다. 한국어 낱말은 뜻이 가까운 영어 낱말로 바꿔 준다.
     * (Openverse·Wikimedia 는 한국어로도 찾아지지만, Imgflip 템플릿 이름은 영어라서 필요하다.)
     */
    fun englishHints(query: String): List<String> {
        val tokens = query.lowercase().split(Regex("[^0-9a-z가-힣]+")).filter { it.isNotBlank() }
        val hints = LinkedHashSet<String>()
        for (token in tokens) {
            if (token.all { it in 'a'..'z' || it in '0'..'9' }) {
                if (token.length >= 2) hints += token
                continue
            }
            for ((key, english) in HINT_TABLE) {
                if (token.contains(key)) hints += english
            }
        }
        return hints.toList()
    }

    /** 한국어 검색어 → 영어 밈 낱말. 너무 흔한 말은 넣지 않는다. */
    private val HINT_TABLE: List<Pair<String, List<String>>> = listOf(
        "웃" to listOf("funny", "laugh", "lol"),
        "ㅋㅋ" to listOf("funny", "laugh"),
        "재밌" to listOf("funny", "laugh"),
        "놀" to listOf("surprised", "shock", "wow"),
        "충격" to listOf("shock", "surprised"),
        "대박" to listOf("wow", "surprised"),
        "화" to listOf("angry", "rage"),
        "빡" to listOf("angry", "rage"),
        "열받" to listOf("angry", "rage"),
        "짜증" to listOf("annoyed", "angry"),
        "울" to listOf("cry", "sad"),
        "슬" to listOf("sad", "cry"),
        "눈물" to listOf("cry", "tears"),
        "퇴근" to listOf("work", "office", "monday"),
        "출근" to listOf("work", "office", "monday"),
        "회사" to listOf("work", "office"),
        "야근" to listOf("work", "overtime"),
        "직장" to listOf("work", "office"),
        "월요" to listOf("monday", "work"),
        "고양이" to listOf("cat", "kitten"),
        "냥" to listOf("cat"),
        "강아지" to listOf("dog", "puppy"),
        "멍멍" to listOf("dog"),
        "사랑" to listOf("love", "heart"),
        "하트" to listOf("love", "heart"),
        "축하" to listOf("congrats", "celebration"),
        "생일" to listOf("birthday"),
        "성공" to listOf("success", "win", "victory"),
        "승리" to listOf("win", "victory"),
        "실패" to listOf("fail", "mistake"),
        "실수" to listOf("fail", "mistake", "facepalm"),
        "돈" to listOf("money", "rich"),
        "월급" to listOf("money", "salary"),
        "공부" to listOf("study", "exam"),
        "시험" to listOf("exam", "study"),
        "게임" to listOf("game", "gaming"),
        "안녕" to listOf("hello", "hi"),
        "인사" to listOf("hello", "hi", "wave"),
        "응원" to listOf("cheer", "fight"),
        "화이팅" to listOf("cheer", "fight"),
        "거짓말" to listOf("liar", "lie"),
        "고민" to listOf("choose", "decision", "buttons"),
        "선택" to listOf("choose", "decision", "buttons"),
        "어이없" to listOf("wtf", "confused", "what"),
        "황당" to listOf("wtf", "confused"),
        "뭐라고" to listOf("what", "confused"),
        "최고" to listOf("best", "great", "thumbs"),
        "칭찬" to listOf("best", "great"),
        "배고" to listOf("hungry", "food"),
        "밥" to listOf("food", "hungry"),
        "피곤" to listOf("tired", "sleepy"),
        "졸" to listOf("sleepy", "tired"),
        "잠" to listOf("sleep", "sleepy"),
        "부끄" to listOf("shy", "awkward"),
        "민망" to listOf("awkward", "shy"),
        "무표정" to listOf("blank", "unamused"),
        "냉소" to listOf("side eye", "unamused"),
        "감사" to listOf("thanks", "thank"),
        "미안" to listOf("sorry"),
        "응" to listOf("yes"),
        "싫" to listOf("no", "dislike"),
        "당황" to listOf("confused", "panic"),
    )

    // ─────────────────────────────────────────────────────── 중복 정리

    /**
     * 여러 소스의 결과를 겹치지 않게 합친다. 같은 이미지 주소나 같은 제목이 이미 있으면 뒤엣것을 버린다.
     * 앞에 온 목록이 우선이다(템플릿 → Openverse → Wikimedia 순서로 합친다).
     */
    fun merge(vararg groups: List<Meme>): List<Meme> {
        val seenIds = HashSet<String>()
        val seenUrls = HashSet<String>()
        val seenTitles = HashSet<String>()
        val merged = ArrayList<Meme>()
        for (group in groups) {
            for (meme in group) {
                val url = meme.imageUrl?.let { stripQuery(it).lowercase() }.orEmpty()
                val titleKey = meme.title.trim().lowercase()
                if (!seenIds.add(meme.id)) continue
                if (url.isNotEmpty() && !seenUrls.add(url)) continue
                if (titleKey.isNotEmpty() && !seenTitles.add(titleKey)) continue
                merged += meme
            }
        }
        return merged
    }

    // ─────────────────────────────────────────────────────── 작은 도우미

    /** HTML 태그·엔티티를 걷어 낸 한 줄 글자. */
    fun cleanText(raw: String): String = raw
        .replace(HTML_TAG, " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun hasHangul(text: String): Boolean = text.any { it in '\uAC00'..'\uD7A3' }

    private fun stripQuery(url: String): String = url.replace(URL_QUERY, "")

    /** id 로 색을 고르게 고른다(인터넷 짤도 플레이스홀더 그라데이션이 제각각이 되게). */
    fun paletteFor(id: String): MemePalette {
        val palettes = MemePalette.entries
        return palettes[Math.floorMod(id.hashCode(), palettes.size)]
    }
}

/**
 * 성인물·부적절한 결과를 걸러 낸다.
 *
 * 공개 검색 API 는 안전 검색을 켜도 성인물이 섞일 수 있어, 제목·주소에 위험한 낱말이 있으면
 * 아예 목록에서 뺀다. 앱은 19금 표시가 없고 누구나 쓰는 도구라 보수적으로 막는다.
 */
object MemeSafety {

    /** 제목·태그에 있으면 버리는 낱말. */
    private val BLOCKED_TERMS = listOf(
        "nsfw", "porn", "porno", "xxx", "hentai", "nude", "naked", "topless", "erotic",
        "sexual", "sex tape", "onlyfans", "escort", "rule34", "rule 34", "r34", "milf",
        "bdsm", "fetish", "camgirl", "nsfl", "gore", "beheading",
        "야한", "야설", "야동", "섹스", "성인물", "성인영상", "노출", "음란", "포르노",
        "자위", "19금", "성인용", "가슴노출",
    )

    /** 이미지 주소에 있으면 버리는 호스트 조각. */
    private val BLOCKED_HOSTS = listOf(
        "pornhub", "xvideos", "xnxx", "redtube", "youporn", "onlyfans", "fapello",
        "thothub", "rule34", "e621", "nhentai", "spankbang",
    )

    fun isSafeText(text: String): Boolean {
        if (text.isBlank()) return true
        val lower = text.lowercase()
        return BLOCKED_TERMS.none { lower.contains(it) }
    }

    fun isSafeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return BLOCKED_HOSTS.none { lower.contains(it) }
    }

    /** 짤 하나가 보여 줘도 되는지. */
    fun isSafe(meme: Meme): Boolean {
        val text = listOf(meme.title, meme.caption, meme.situation, meme.tags.joinToString(" ")).joinToString(" ")
        if (!isSafeText(text)) return false
        val url = meme.imageUrl ?: return true
        return isSafeUrl(url)
    }
}
