package com.kkabi.kmeme.core

import kotlin.random.Random

/**
 * 매칭 결과 한 건.
 *
 * @param meme            추천된 짤.
 * @param score           점수(높을수록 위).
 * @param matchedKeywords 입력에서 실제로 걸린 표기들.
 */
data class MemeSuggestion(
    val meme: Meme,
    val score: Int,
    val matchedKeywords: List<String> = emptyList(),
)

/**
 * 문장에서 읽어 낸 의도 하나.
 *
 * @param id         의도 키("speechless", "laugh", ...). 테스트·로그에서 쓴다.
 * @param label      화면에 보여 줄 이름("어이없음", "폭소"...).
 * @param patterns   이 의도로 보는 표기. 공백·문장부호를 지운 문장에서 부분 문자열로 찾는다.
 * @param categories 먼저 보여 줄 [MemeCategories] 분류.
 * @param terms      태그·키워드에 있으면 가산하는 말.
 * @param emoji      칩에 붙는 이모지.
 */
data class MemeIntent(
    val id: String,
    val label: String,
    val patterns: List<String>,
    val categories: List<String>,
    val terms: List<String>,
    val emoji: String = "",
)

/**
 * 문장 분석 결과.
 *
 * @param input       분석한 문장(그대로 돌려준다).
 * @param intents     읽어 낸 의도(점수 높은 순).
 * @param keywords    핵심 낱말.
 * @param countryHint 문장이 가리키는 쪽("외국인"→해외, "국내"→한국). 없으면 null.
 * @param suggestions 어울리는 짤(점수 높은 순).
 */
data class SentenceAnalysis(
    val input: String,
    val intents: List<MemeIntent>,
    val keywords: List<String>,
    val countryHint: MemeCountry?,
    val suggestions: List<MemeSuggestion>,
) {
    val isEmpty: Boolean get() = suggestions.isEmpty()

    /** 화면 상단에 보여 줄 한 줄("어이없음 · 폭소"). */
    val label: String
        get() = intents.take(2).joinToString(" · ") { it.label }

    val emoji: String
        get() = intents.firstOrNull()?.emoji.orEmpty()
}

/**
 * 입력 문장 → 밈짤 추천. 안드로이드에 기대지 않는 순수 Kotlin.
 *
 * 두 층으로 나뉜다.
 * 1. [suggest] — 예전부터 있던 단순 낱말 매칭(정확 일치 > 앞부분 > 포함 > 초성, 끝 낱말·즐겨찾기·최근 가산).
 *    오버레이 띠처럼 가볍게 한 번에 6개만 고를 때 쓴다.
 * 2. [analyze] — 문장의 **의도**(어이없음·폭소·사과·황당·퇴근·놀람·믿기 힘듦 등)를 읽어 그 분류를 먼저 보여 준다.
 *    [search] 는 같은 엔진으로 자연어 검색(유사어·분류·국가 포함)을 하고, [randomMeme] 은 그 결과 안에서 하나를 고른다.
 */
object MemeMatcher {

    /** 이보다 짧은 입력은 추천하지 않는다(한 글자로는 아무 짤이나 걸린다). */
    const val MIN_INPUT_LENGTH = 2

    const val DEFAULT_LIMIT = 6

    /** 문장 분석 추천은 3~6개를 보여 준다. */
    const val ANALYSIS_MIN_SUGGESTIONS = 3
    const val ANALYSIS_MAX_SUGGESTIONS = 6

    private const val SCORE_EXACT = 100
    private const val SCORE_PREFIX = 80
    private const val SCORE_CONTAINS = 60
    private const val SCORE_TERM_UNDER_TOKEN = 55
    private const val SCORE_CHOSEONG = 45

    private const val BONUS_LAST_WORD = 20
    private const val BONUS_FAVORITE = 15
    private const val BONUS_RECENT_MAX = 10

    // 문장 분석·자연어 검색에서만 쓰는 가산점
    private const val BONUS_INTENT_CATEGORY = 70
    private const val BONUS_INTENT_TERM = 40
    private const val BONUS_COUNTRY_HINT = 90
    private const val BONUS_PREFERRED_COUNTRY = 20
    private const val PENALTY_OTHER_COUNTRY = 40

    private val CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ".toList()

    /** 추천에서 빼는 군더더기 낱말(핵심 키워드 추출에만 쓴다). */
    private val STOPWORDS = setOf(
        "오늘", "내일", "어제", "지금", "진짜", "너무", "완전", "그냥", "좀", "이거", "저거", "그거",
        "하는", "해서", "했어", "합니다", "입니다", "그리고", "근데", "제발", "혹시", "다시", "우리",
    )

    private val SPLIT_PATTERN = Regex("[^가-힣a-z0-9ㄱ-ㅎㅏ-ㅣ]+")

    /** 낱말에서 떼어 내는 꼬리(조사·어미). 긴 것부터 떼야 "에서"가 "서"로 남지 않는다. */
    private val TAILS = listOf(
        "했습니다", "합니다", "했더니", "했을", "해서", "하면", "하고", "했다", "했음", "하는",
        "에서", "부터", "까지", "이랑", "보다", "처럼", "라고", "이라는", "라는", "으로",
        "할", "한", "함", "해", "을", "를", "이", "가", "은", "는", "도", "에", "서", "의",
        "와", "과", "로", "만", "랑", "때",
    ).sortedByDescending { it.length }

    /** 낱말 → 함께 찾을 말(동의어·영어·분류 힌트). */
    private val SYNONYMS: Map<String, List<String>> = mapOf(
        "웃긴" to listOf("웃김", "폭소", "funny", "laugh"),
        "웃기" to listOf("웃김", "폭소", "funny", "laugh"),
        "웃김" to listOf("폭소", "funny", "laugh"),
        "외국인" to listOf("해외", "외국", "global", "영어"),
        "해외" to listOf("foreign", "global", "영어"),
        "충격" to listOf("놀람", "shocked", "헐", "대박"),
        "놀람" to listOf("충격", "shocked", "대박"),
        "화남" to listOf("화난", "분노", "짜증", "angry"),
        "화난" to listOf("화남", "분노", "짜증", "angry"),
        "슬픔" to listOf("슬픈", "울음", "sad", "cry"),
        "당황" to listOf("혼란", "confused", "황당"),
        "황당" to listOf("어이없", "wtf", "당황"),
        "어이없" to listOf("황당", "어이없음", "wtf"),
        "게임" to listOf("gaming", "game", "졌을 때"),
        "표정" to listOf("얼굴", "face", "reaction"),
        "거짓말" to listOf("의심", "믿기", "doubt"),
        "실수" to listOf("facepalm", "한심", "답답"),
        "퇴근" to listOf("칼퇴", "집에", "offwork"),
        "미안" to listOf("사과", "죄송", "sorry"),
        "반응" to listOf("리액션", "reaction"),
        "인기" to listOf("유행", "viral", "hot"),
        "영화" to listOf("movie", "cinema"),
        "회사" to listOf("work", "office", "직장", "출근"),
        "직장" to listOf("work", "office", "회사"),
        "학교" to listOf("student", "시험", "공부"),
        "사과" to listOf("미안", "sorry"),
        "대박" to listOf("놀람", "충격", "wow"),
        "진짜" to listOf("정말", "실화", "의심"),
    )

    /**
     * 문장이 가리키는 의도 목록. 위에 있을수록 먼저 확인하지만, 실제 선택은 패턴 길이 점수로 한다
     * ("진짜 어이없네"는 짧은 "진짜"보다 긴 "어이없"이 이긴다).
     */
    val intents: List<MemeIntent> = listOf(
        MemeIntent(
            id = "speechless", label = "어이없음", emoji = "😐",
            patterns = listOf("어이없", "기가차", "기가 차", "허무", "말이안", "말이 안", "황당하다"),
            categories = listOf(MemeCategories.K_SPEECHLESS, MemeCategories.K_ABSURD),
            terms = listOf("어이없", "황당", "허무", "기가차"),
        ),
        MemeIntent(
            id = "laugh", label = "폭소", emoji = "😂",
            patterns = listOf("ㅋㅋ", "ㅎㅎ", "웃겨", "웃기", "폭소", "빵터", "개웃", "웃음"),
            categories = listOf(
                MemeCategories.K_FUNNY_FACE, MemeCategories.K_REACTION,
                MemeCategories.G_FUNNY, MemeCategories.G_LAUGHING,
            ),
            terms = listOf("웃김", "폭소", "ㅋㅋ", "funny", "laugh"),
        ),
        MemeIntent(
            id = "sorry", label = "사과", emoji = "🙏",
            patterns = listOf("미안", "죄송", "사과", "잘못했"),
            categories = listOf(MemeCategories.K_REACTION),
            terms = listOf("미안", "사과", "죄송"),
        ),
        MemeIntent(
            id = "what", label = "황당", emoji = "😲",
            patterns = listOf("뭐라고", "뭔소리", "뭐라는", "이해가안", "이해안", "못알아"),
            categories = listOf(MemeCategories.K_ABSURD, MemeCategories.K_SPEECHLESS),
            terms = listOf("황당", "뭐라고", "당황"),
        ),
        MemeIntent(
            id = "offwork", label = "퇴근", emoji = "🏃",
            patterns = listOf("퇴근", "칼퇴", "집에가고", "집에 가고", "일끝", "일 끝"),
            categories = listOf(MemeCategories.K_WORK),
            terms = listOf("퇴근", "칼퇴"),
        ),
        MemeIntent(
            id = "wow", label = "놀람", emoji = "🤩",
            patterns = listOf("대박", "헐", "놀라", "충격", "미쳤"),
            categories = listOf(MemeCategories.K_REACTION, MemeCategories.K_ABSURD),
            terms = listOf("대박", "놀람", "충격"),
        ),
        MemeIntent(
            id = "doubt", label = "믿기 힘듦", emoji = "🤨",
            patterns = listOf("진짜", "정말", "실화", "말도안", "말도 안", "거짓말"),
            categories = listOf(MemeCategories.K_REACTION, MemeCategories.K_COMMUNITY),
            terms = listOf("진짜", "의심", "믿기", "거짓말"),
        ),
        MemeIntent(
            id = "angry", label = "화남", emoji = "😡",
            patterns = listOf("화나", "화났", "짜증", "빡치", "열받", "분노", "빡침"),
            categories = listOf(MemeCategories.K_ANGRY, MemeCategories.G_ANGRY),
            terms = listOf("화남", "짜증", "분노", "angry"),
        ),
        MemeIntent(
            id = "tired", label = "피곤", emoji = "🥱",
            patterns = listOf("피곤", "졸려", "지쳐", "힘들", "녹초"),
            categories = listOf(MemeCategories.K_DAILY),
            terms = listOf("피곤", "졸림", "지침"),
        ),
        MemeIntent(
            id = "sad", label = "슬픔", emoji = "😢",
            patterns = listOf("슬퍼", "울고", "속상", "우울", "눈물"),
            categories = listOf(MemeCategories.G_SAD, MemeCategories.K_REACTION),
            terms = listOf("슬픔", "울음", "위로", "sad"),
        ),
        MemeIntent(
            id = "hungry", label = "배고픔", emoji = "🍚",
            patterns = listOf("배고", "밥먹", "점심", "저녁", "야식", "배달"),
            categories = listOf(MemeCategories.K_DAILY),
            terms = listOf("배고픔", "점심", "야식", "배달"),
        ),
        MemeIntent(
            id = "work", label = "직장인", emoji = "💼",
            patterns = listOf("회사", "출근", "야근", "회의", "상사", "팀장", "사장", "월요일", "업무", "재택"),
            categories = listOf(MemeCategories.K_WORK),
            terms = listOf("회사", "출근", "야근", "업무", "월요일"),
        ),
        MemeIntent(
            id = "school", label = "학생", emoji = "🎓",
            patterns = listOf("학교", "시험", "공부", "과제", "수업", "방학", "급식"),
            categories = listOf(MemeCategories.K_STUDENT),
            terms = listOf("학교", "시험", "공부", "과제"),
        ),
        MemeIntent(
            id = "game", label = "게임", emoji = "🎮",
            patterns = listOf("게임", "이겼", "졌다", "롤", "배그", "렉"),
            categories = listOf(MemeCategories.G_GAMING),
            terms = listOf("게임", "gaming", "졌을 때"),
        ),
        MemeIntent(
            id = "confused", label = "당황", emoji = "😵",
            patterns = listOf("당황", "헷갈", "모르겠", "뭐지", "혼란"),
            categories = listOf(MemeCategories.K_ABSURD, MemeCategories.G_CONFUSED),
            terms = listOf("당황", "혼란", "confused"),
        ),
        MemeIntent(
            id = "facepalm", label = "답답", emoji = "🤦",
            patterns = listOf("실수", "한심", "답답", "자책", "민망"),
            categories = listOf(MemeCategories.G_FACEPALM, MemeCategories.K_ABSURD),
            terms = listOf("실수", "답답", "한심", "facepalm"),
        ),
        MemeIntent(
            id = "love", label = "사랑", emoji = "❤️",
            patterns = listOf("사랑", "좋아해", "설렘", "썸", "연애", "고백"),
            categories = listOf(MemeCategories.K_REACTION, MemeCategories.K_DAILY),
            terms = listOf("사랑", "설렘", "썸"),
        ),
        MemeIntent(
            id = "thanks", label = "감사", emoji = "🙏",
            patterns = listOf("고마", "감사", "땡큐", "thanks"),
            categories = listOf(MemeCategories.K_REACTION),
            terms = listOf("감사", "고마움"),
        ),
        MemeIntent(
            id = "cheer", label = "응원", emoji = "💪",
            patterns = listOf("화이팅", "힘내", "응원", "할수있", "파이팅", "잘될"),
            categories = listOf(MemeCategories.K_REACTION),
            terms = listOf("응원", "화이팅", "힘"),
        ),
        MemeIntent(
            id = "daily", label = "일상", emoji = "🛋️",
            patterns = listOf("뭐하지", "심심", "오늘뭐", "주말", "쉬고", "집콕"),
            categories = listOf(MemeCategories.K_DAILY),
            terms = listOf("일상", "심심", "주말"),
        ),
        MemeIntent(
            id = "internet", label = "인터넷", emoji = "🌐",
            patterns = listOf("짤방", "국룰", "무야호", "정배", "반박", "읽씹"),
            categories = listOf(MemeCategories.K_INTERNET),
            terms = listOf("인터넷", "유행어", "짤방"),
        ),
        MemeIntent(
            id = "tv", label = "예능", emoji = "📺",
            patterns = listOf("예능", "방송", "자막", "먹방", "오디션"),
            categories = listOf(MemeCategories.K_TV),
            terms = listOf("예능", "방송", "자막"),
        ),
        MemeIntent(
            id = "drama", label = "드라마", emoji = "🎬",
            patterns = listOf("드라마", "명대사", "막장", "로맨스"),
            categories = listOf(MemeCategories.K_DRAMA),
            terms = listOf("드라마", "명대사", "막장"),
        ),
        MemeIntent(
            id = "youtube", label = "유튜브", emoji = "▶️",
            patterns = listOf("유튜브", "썸네일", "구독", "알고리즘", "광고"),
            categories = listOf(MemeCategories.K_YOUTUBE),
            terms = listOf("유튜브", "썸네일", "구독"),
        ),
        MemeIntent(
            id = "community", label = "커뮤니티", emoji = "💬",
            patterns = listOf("커뮤니티", "게시판", "댓글", "익명", "드립"),
            categories = listOf(MemeCategories.K_COMMUNITY),
            terms = listOf("커뮤니티", "게시판", "댓글"),
        ),
        MemeIntent(
            id = "movie", label = "영화", emoji = "🍿",
            patterns = listOf("영화", "반전", "엔딩", "액션"),
            categories = listOf(MemeCategories.G_MOVIE, MemeCategories.K_DRAMA),
            terms = listOf("영화", "movie", "반전"),
        ),
        MemeIntent(
            id = "viral", label = "유행", emoji = "🌐",
            patterns = listOf("유행", "바이럴", "챌린지"),
            categories = listOf(MemeCategories.G_VIRAL, MemeCategories.K_INTERNET),
            terms = listOf("유행", "viral", "챌린지"),
        ),
    )

    // ─────────────────────────────────────────────────────── 1) 단순 낱말 매칭

    /**
     * [input] 에 어울리는 짤을 점수 높은 순으로 [limit] 개 준다.
     *
     * @param recentIds   최근 사용한 짤 id(앞에 있을수록 최근).
     * @param favoriteIds 즐겨찾기한 짤 id.
     * @param catalog     검색 대상(테스트에서 갈아 끼울 수 있게 열어 둔다).
     */
    fun suggest(
        input: String,
        recentIds: List<String> = emptyList(),
        favoriteIds: Set<String> = emptySet(),
        limit: Int = DEFAULT_LIMIT,
        catalog: List<Meme> = MemeCatalog.memes,
    ): List<MemeSuggestion> {
        if (limit <= 0) return emptyList()
        val tokens = tokensOf(input)
        if (tokens.isEmpty()) return emptyList()
        if (tokens.sumOf { it.length } < MIN_INPUT_LENGTH) return emptyList()
        val lastToken = tokens.last()

        val scored = ArrayList<MemeSuggestion>()
        for (meme in catalog) {
            val terms = meme.matchTerms.map { normalizeTerm(it) }.filter { it.isNotEmpty() }
            if (terms.isEmpty()) continue

            var best = 0
            val matched = LinkedHashSet<String>()
            for (term in terms) {
                var termScore = 0
                for (token in tokens) {
                    val s = scoreToken(token, term)
                    if (s > termScore) termScore = s
                }
                if (termScore > 0) {
                    matched += term
                    if (termScore > best) best = termScore
                }
            }
            if (best == 0) continue

            var score = best + (matched.size - 1).coerceAtMost(3) * 5
            if (matched.any { scoreToken(lastToken, it) > 0 }) score += BONUS_LAST_WORD
            if (meme.id in favoriteIds) score += BONUS_FAVORITE
            val recentIndex = recentIds.indexOf(meme.id)
            if (recentIndex >= 0) score += (BONUS_RECENT_MAX - recentIndex).coerceAtLeast(0)

            scored += MemeSuggestion(meme = meme, score = score, matchedKeywords = matched.toList())
        }

        return scored
            .sortedWith(
                compareByDescending<MemeSuggestion> { it.score }
                    .thenBy { catalog.indexOf(it.meme) },
            )
            .take(limit)
    }

    // ─────────────────────────────────────────────────────── 2) 문장 분석 추천

    /**
     * 문장의 의도를 읽어 그 분류의 짤을 먼저 보여 준다(3~6개).
     *
     * `"아 진짜 어이없네"` → 어이없음 밈, `"ㅋㅋㅋㅋ"` → 웃긴 표정/해외 Laughing 밈,
     * `"퇴근하고 싶다"` → 직장인 밈, `"대박"` → 놀람·충격 밈처럼 문장의 뜻을 따라간다.
     *
     * @param preferredCountry 설정에서 고른 우선 추천(한국/해외). 그쪽 짤에 가산점을 준다.
     */
    fun analyze(
        input: String,
        recentIds: List<String> = emptyList(),
        favoriteIds: Set<String> = emptySet(),
        preferredCountry: MemeCountry? = null,
        limit: Int = ANALYSIS_MAX_SUGGESTIONS,
        catalog: List<Meme> = MemeCatalog.memes,
    ): SentenceAnalysis {
        val trimmed = input.trim()
        val normalized = normalizeText(trimmed)
        val words = tokensOf(trimmed)
        val tokens = expandTokens(words)
        val countryHint = countryHintOf(trimmed)

        val matchedIntents = intents.mapNotNull { intent ->
            val score = intentScore(intent, normalized)
            if (score > 0) intent to score else null
        }.sortedByDescending { it.second }.map { it.first }

        if (tokens.isEmpty() && matchedIntents.isEmpty()) {
            return SentenceAnalysis(trimmed, emptyList(), emptyList(), countryHint, emptyList())
        }

        val ranked = rank(
            tokens = tokens,
            lastToken = words.lastOrNull().orEmpty(),
            intents = matchedIntents,
            countryHint = countryHint,
            countryFilter = countryHint,
            categoryFilter = null,
            recentIds = recentIds,
            favoriteIds = favoriteIds,
            preferredCountry = preferredCountry,
            catalog = catalog,
        )

        return SentenceAnalysis(
            input = trimmed,
            intents = matchedIntents,
            keywords = extractKeywords(trimmed),
            countryHint = countryHint,
            suggestions = ranked.take(limit.coerceAtLeast(0)),
        )
    }

    // ─────────────────────────────────────────────────────── 3) 자연어 검색

    /**
     * 자연어 검색. 낱말·초성·동의어·분류·국가를 함께 보고 관련도 순으로 준다.
     *
     * `"실수했을 때"` → Facepalm/WTF, `"웃긴 외국인 반응"` → 해외 Reaction/Funny,
     * `"게임에서 졌을 때"` → Gaming meme 처럼 띄어쓰기·조사·유사어가 달라도 찾는다.
     *
     * @param country  이 쪽 짤만(한국/해외 탭에서 넘긴다). null 이면 문장이 가리키는 쪽을 따른다.
     * @param category 이 분류만.
     */
    fun search(
        query: String,
        country: MemeCountry? = null,
        category: String? = null,
        recentIds: List<String> = emptyList(),
        favoriteIds: Set<String> = emptySet(),
        preferredCountry: MemeCountry? = null,
        limit: Int = 200,
        catalog: List<Meme> = MemeCatalog.memes,
    ): List<MemeSuggestion> {
        if (limit <= 0) return emptyList()
        val trimmed = query.trim()
        val words = tokensOf(trimmed)
        val tokens = expandTokens(words)
        val normalized = normalizeText(trimmed)
        val matchedIntents = intents.filter { intentScore(it, normalized) > 0 }
        val countryHint = countryHintOf(trimmed)

        if (tokens.isEmpty() && matchedIntents.isEmpty()) {
            // 검색어가 없거나 기호뿐이면 그 분류/국가의 인기 순.
            val pool = filterPool(catalog, country ?: countryHint, category)
            return pool.sortedByDescending { it.popularity }
                .take(limit)
                .map { MemeSuggestion(meme = it, score = it.popularity) }
        }

        return rank(
            tokens = tokens,
            lastToken = words.lastOrNull().orEmpty(),
            intents = matchedIntents,
            countryHint = countryHint,
            countryFilter = country ?: countryHint,
            categoryFilter = category,
            recentIds = recentIds,
            favoriteIds = favoriteIds,
            preferredCountry = preferredCountry,
            catalog = catalog,
        ).take(limit)
    }

    // ─────────────────────────────────────────────────────── 4) 🎲 랜덤 밈

    /**
     * 지금 검색어·상황에 맞는 짤 하나를 무작위로 고른다.
     *
     * - `"오늘 뭐하지?"` → 일상 밈, `"회사"` → 직장인 밈처럼 문장의 의도 분류 안에서 고른다.
     * - 검색어가 없으면 [country]·[category] 안의 인기 밈 중에서 고른다.
     * - [random] 을 고정하면 같은 결과가 나온다(테스트용).
     */
    fun randomMeme(
        query: String = "",
        country: MemeCountry? = null,
        category: String? = null,
        recentIds: List<String> = emptyList(),
        favoriteIds: Set<String> = emptySet(),
        preferredCountry: MemeCountry? = null,
        catalog: List<Meme> = MemeCatalog.memes,
        random: Random = Random.Default,
    ): Meme? {
        if (catalog.isEmpty()) return null
        val trimmed = query.trim()

        if (trimmed.isNotEmpty()) {
            val analysis = analyze(
                input = trimmed,
                recentIds = recentIds,
                favoriteIds = favoriteIds,
                preferredCountry = preferredCountry,
                limit = 40,
                catalog = catalog,
            )
            val intentCategories = analysis.intents.take(3).flatMap { it.categories }.toSet()
            var pool = filterPool(catalog, country ?: analysis.countryHint, category)
            if (intentCategories.isNotEmpty()) {
                val inCategory = pool.filter { it.category in intentCategories }
                if (inCategory.isNotEmpty()) pool = inCategory
            }
            val suggestedIds = analysis.suggestions.map { it.meme.id }.toSet()
            val fromSearch = pool.filter { it.id in suggestedIds }
            val finalPool = fromSearch.ifEmpty { pool.ifEmpty { analysis.suggestions.map { it.meme } } }
            if (finalPool.isNotEmpty()) return finalPool[random.nextInt(finalPool.size)]
        }

        val pool = filterPool(catalog, country, category).ifEmpty { catalog }
        val popular = pool.sortedByDescending { it.popularity }.take(40)
        return popular[random.nextInt(popular.size)]
    }

    // ─────────────────────────────────────────────────────── 점수 엔진

    /** 문장 분석·검색이 함께 쓰는 점수 계산. 점수 높은 순으로 전부 돌려준다. */
    private fun rank(
        tokens: List<String>,
        lastToken: String,
        intents: List<MemeIntent>,
        countryHint: MemeCountry?,
        countryFilter: MemeCountry?,
        categoryFilter: String?,
        recentIds: List<String>,
        favoriteIds: Set<String>,
        preferredCountry: MemeCountry?,
        catalog: List<Meme>,
    ): List<MemeSuggestion> {
        // 첫 의도를 가장 세게, 두·세 번째 의도는 절반만 반영한다(문장의 중심 뜻이 이기게).
        val primary = intents.firstOrNull()
        val secondary = intents.drop(1).take(2)
        val primaryCategories = primary?.categories?.toSet().orEmpty()
        val secondaryCategories = secondary.flatMap { it.categories }.toSet() - primaryCategories
        val primaryTerms = primary?.terms.orEmpty().map { normalizeTerm(it) }.filter { it.length >= 2 }.toSet()
        val secondaryTerms = secondary.flatMap { it.terms }.map { normalizeTerm(it) }
            .filter { it.length >= 2 }.toSet() - primaryTerms

        val scored = ArrayList<MemeSuggestion>()
        catalog.forEachIndexed { index, meme ->
            if (countryFilter != null && meme.country != countryFilter) return@forEachIndexed
            if (!categoryFilter.isNullOrBlank() && meme.category != categoryFilter) return@forEachIndexed

            val terms = meme.matchTerms.map { normalizeTerm(it) }.filter { it.isNotEmpty() }
            var best = 0
            val matched = LinkedHashSet<String>()
            for (term in terms) {
                var termScore = 0
                for (token in tokens) {
                    val s = scoreToken(token, term)
                    if (s > termScore) termScore = s
                }
                if (termScore > 0) {
                    matched += term
                    if (termScore > best) best = termScore
                }
            }

            val categoryHit = meme.category in primaryCategories || meme.category in secondaryCategories
            // 의도 낱말이 태그·키워드·매칭 표기에 들어 있으면 가산("어이없" 명시와 "어이없음" 태그를 같은 것으로 본다).
            val primaryHit = primaryTerms.any { wanted -> terms.any { it.contains(wanted) } }
            val secondaryHit = secondaryTerms.any { wanted -> terms.any { it.contains(wanted) } }

            if (best == 0 && !categoryHit && !primaryHit && !secondaryHit) return@forEachIndexed

            var score = best
            when {
                meme.category in primaryCategories -> score += BONUS_INTENT_CATEGORY
                meme.category in secondaryCategories -> score += BONUS_INTENT_CATEGORY / 2
            }
            when {
                primaryHit -> score += BONUS_INTENT_TERM
                secondaryHit -> score += BONUS_INTENT_TERM / 2
            }
            if (best > 0) score += (matched.size - 1).coerceAtMost(3) * 5
            if (lastToken.isNotEmpty() && matched.any { scoreToken(lastToken, it) > 0 }) {
                score += BONUS_LAST_WORD
            }
            if (meme.id in favoriteIds) score += BONUS_FAVORITE
            val recentIndex = recentIds.indexOf(meme.id)
            if (recentIndex >= 0) score += (BONUS_RECENT_MAX - recentIndex).coerceAtLeast(0)
            if (countryHint != null && meme.country == countryHint) score += BONUS_COUNTRY_HINT
            if (preferredCountry != null) {
                score += if (meme.country == preferredCountry) BONUS_PREFERRED_COUNTRY else -PENALTY_OTHER_COUNTRY
            }
            score += meme.popularity / 15

            scored += MemeSuggestion(meme = meme, score = score, matchedKeywords = matched.toList())
        }

        return scored.sortedWith(
            compareByDescending<MemeSuggestion> { it.score }
                .thenByDescending { it.meme.popularity }
                .thenBy { catalog.indexOf(it.meme) },
        )
    }

    private fun filterPool(catalog: List<Meme>, country: MemeCountry?, category: String?): List<Meme> =
        catalog.filter { meme ->
            (country == null || meme.country == country) &&
                (category.isNullOrBlank() || meme.category == category)
        }

    /** 의도 하나가 문장에 얼마나 맞는지. 패턴 길이를 더해 구체적인 의도가 이기게 한다. */
    private fun intentScore(intent: MemeIntent, normalizedInput: String): Int {
        if (normalizedInput.isEmpty()) return 0
        var score = 0
        for (pattern in intent.patterns) {
            val p = normalizeText(pattern)
            if (p.isEmpty()) continue
            if (normalizedInput.contains(p)) {
                score += p.length.coerceAtMost(6)
                if (normalizedInput == p) score += 2
            }
        }
        return score
    }

    /** 문장이 가리키는 쪽. "외국인·해외·영어"면 해외, "한국·국내·한글"이면 한국. */
    fun countryHintOf(input: String): MemeCountry? {
        val normalized = normalizeText(input)
        if (normalized.isEmpty()) return null
        val globalWords = listOf("외국인", "외국", "해외", "영어", "global", "foreign", "america", "미국", "영국")
        val koreanWords = listOf("한국", "국내", "한글", "korean", "우리나라")
        return when {
            globalWords.any { normalized.contains(it) } -> MemeCountry.GLOBAL
            koreanWords.any { normalized.contains(it) } -> MemeCountry.KOREA
            else -> null
        }
    }

    /** 입력 문장에서 찾을 만한 낱말만 남긴다(군더더기·한 글자 제거, 순서 유지). */
    fun extractKeywords(input: String): List<String> =
        tokensOf(input)
            .filter { it.length >= MIN_INPUT_LENGTH && it !in STOPWORDS }
            .distinct()

    /** 한글 음절을 초성 문자열로 바꾼다. 한글이 아닌 글자·숫자는 그대로 둔다("퇴근" → "ㅌㄱ"). */
    fun choseongOf(text: String): String {
        val out = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            when {
                ch in '가'..'힣' -> {
                    val index = (ch.code - 0xAC00) / 588
                    out.append(CHOSEONG[index.coerceIn(0, CHOSEONG.lastIndex)])
                }
                ch.isLetterOrDigit() -> out.append(ch)
            }
        }
        return out.toString()
    }

    /** 입력을 낱말 단위로 쪼갠다(공백·문장부호·이모지 제거, 소문자). */
    fun tokensOf(input: String): List<String> =
        input.lowercase()
            .split(SPLIT_PATTERN)
            .filter { it.isNotBlank() }
            // "ㅋㅋㅋ", "ㅎㅎ" 같은 같은 글자 반복은 낱말로 보지 않는다.
            .filter { token -> token.length == 1 || !token.all { it == token[0] } }

    /** 낱말과 그 꼬리를 뗀 형태·동의어를 함께 모은다(검색이 "실수했을"·"외국인"도 잡게). */
    private fun expandTokens(tokens: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (token in tokens) {
            if (token.length < MIN_INPUT_LENGTH) continue
            out += token
            val stem = stemOf(token)
            if (stem.length >= MIN_INPUT_LENGTH) out += stem
            for (key in listOf(token, stem)) {
                SYNONYMS[key]?.forEach { synonym ->
                    if (synonym.length >= MIN_INPUT_LENGTH) out += synonym
                }
            }
        }
        return out.toList()
    }

    /** 조사·어미를 뗀 낱말("실수했을" → "실수", "게임에서" → "게임"). 떼고 나서 한 글자면 원래 낱말. */
    fun stemOf(token: String): String {
        for (tail in TAILS) {
            if (token.length > tail.length && token.endsWith(tail)) {
                val stem = token.dropLast(tail.length)
                if (stem.length >= MIN_INPUT_LENGTH) return stem
            }
        }
        return token
    }

    /** 공백·문장부호를 지운 소문자 문장(의도 패턴 비교용). */
    private fun normalizeText(text: String): String =
        text.lowercase().split(SPLIT_PATTERN).joinToString("")

    private fun normalizeTerm(term: String): String =
        term.lowercase().split(SPLIT_PATTERN).joinToString("")

    /** 낱말 [token] 하나가 표기 [term] 에 얼마나 맞는지. 0이면 안 맞는다. */
    private fun scoreToken(token: String, term: String): Int {
        if (token.isEmpty() || term.isEmpty()) return 0

        if (token == term) return SCORE_EXACT + term.length.coerceAtMost(6)
        if (term.length >= MIN_INPUT_LENGTH && token.startsWith(term)) {
            return SCORE_PREFIX + term.length.coerceAtMost(6)
        }
        if (term.length >= MIN_INPUT_LENGTH && token.contains(term)) {
            return SCORE_CONTAINS + term.length.coerceAtMost(6)
        }
        if (token.length >= MIN_INPUT_LENGTH && term.startsWith(token)) {
            return SCORE_TERM_UNDER_TOKEN + token.length.coerceAtMost(6)
        }

        val tokenChoseong = choseongOf(token)
        val termChoseong = choseongOf(term)
        // 초성으로 찾기: 사용자가 초성만 친 경우("ㅌㄱ")이거나, 세 글자 이상 낱말의 초성이 같을 때.
        // 두 글자 낱말끼리 초성이 같아 우연히 걸리는 것("해줘"→"해장")은 제외한다.
        val tokenIsChoseong = token.length >= MIN_INPUT_LENGTH && token.all { it in CHOSEONG }
        val termIsChoseong = term.length >= MIN_INPUT_LENGTH && term.all { it in CHOSEONG }
        val choseongMatches = tokenChoseong == termChoseong &&
            (tokenIsChoseong || termIsChoseong || term.length >= 3)
        if (choseongMatches) return SCORE_CHOSEONG
        return 0
    }
}
