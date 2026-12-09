package com.kkabi.kmeme.core

/**
 * 키워드 매칭 결과 한 건.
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
 * 입력 문장 → 밈짤 추천. 안드로이드에 기대지 않는 순수 Kotlin.
 *
 * 카카오톡 같은 다른 앱의 입력창에서 읽은 문장(2자 이상)을 그대로 넣으면, 문장의 낱말을
 * 카탈로그의 제목·상황·태그·동의어와 맞춰 점수순으로 돌려준다.
 *
 * 점수 규칙
 * - 낱말이 정확히 같으면 가장 높고, 앞부분만 같아도(조사가 붙은 "퇴근함" 같은 형태) 높게 준다.
 * - 문장 **끝 낱말**에서 걸린 짤에 보너스를 준다(사람은 방금 쓴 낱말에 대한 짤을 원한다).
 * - 즐겨찾기·최근 사용한 짤에 가산점.
 * - 초성("ㅌㄱ")으로도 찾는다.
 */
object MemeMatcher {

    /** 이보다 짧은 입력은 추천하지 않는다(한 글자로는 아무 짤이나 걸린다). */
    const val MIN_INPUT_LENGTH = 2

    const val DEFAULT_LIMIT = 6

    private const val SCORE_EXACT = 100
    private const val SCORE_PREFIX = 80
    private const val SCORE_CONTAINS = 60
    private const val SCORE_TERM_UNDER_TOKEN = 55
    private const val SCORE_CHOSEONG = 45

    private const val BONUS_LAST_WORD = 20
    private const val BONUS_FAVORITE = 15
    private const val BONUS_RECENT_MAX = 10

    private val CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ".toList()

    /** 추천에서 빼는 군더더기 낱말(핵심 키워드 추출에만 쓴다). */
    private val STOPWORDS = setOf(
        "오늘", "내일", "어제", "지금", "진짜", "너무", "완전", "그냥", "좀", "이거", "저거", "그거",
        "하는", "해서", "했어", "합니다", "입니다", "그리고", "근데", "제발", "혹시", "다시", "우리",
    )

    private val SPLIT_PATTERN = Regex("[^가-힣a-z0-9ㄱ-ㅎㅏ-ㅣ]+")

    /**
     * [input]에 어울리는 짤을 점수 높은 순으로 [limit]개 준다.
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

    private fun normalizeTerm(term: String): String =
        term.lowercase().split(SPLIT_PATTERN).joinToString("")

    /** 낱말 [token] 하나가 표기 [term]에 얼마나 맞는지. 0이면 안 맞는다. */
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
