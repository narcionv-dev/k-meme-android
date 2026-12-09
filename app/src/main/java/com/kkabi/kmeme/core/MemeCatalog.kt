package com.kkabi.kmeme.core

/**
 * 밈짤 카탈로그.
 *
 * 지금은 앱에 들어 있는 고정 목록이고, 나중에 원격 목록(까바 파트)을 붙여도
 * 화면은 이 인터페이스만 보면 되도록 순수 함수로 둔다.
 */
object MemeCatalog {

    val memes: List<Meme> = listOf(
        Meme(
            id = "mon-commute",
            title = "월요일 아침",
            situation = "월요일 출근",
            tags = listOf("월요일", "출근", "아침"),
            caption = "이불이 나를 붙잡았다",
        ),
        Meme(
            id = "mon-lunch",
            title = "점심 뭐 먹지",
            situation = "점심 메뉴",
            tags = listOf("점심", "메뉴", "회사"),
            caption = "오늘도 메뉴 정하다 점심 끝",
        ),
        Meme(
            id = "overtime",
            title = "야근 시작",
            situation = "야근",
            tags = listOf("야근", "회사", "퇴근"),
            caption = "퇴근은 다음 생에",
        ),
        Meme(
            id = "payday",
            title = "월급날",
            situation = "월급날",
            tags = listOf("월급", "돈", "카드값"),
            caption = "3일이면 사라진다",
        ),
        Meme(
            id = "card-bill",
            title = "카드값 문자",
            situation = "카드값",
            tags = listOf("카드값", "돈", "문자"),
            caption = "안 본 걸로 하자",
        ),
        Meme(
            id = "delivery",
            title = "택배 기다리는 중",
            situation = "택배",
            tags = listOf("택배", "배송", "문 앞"),
            caption = "문 앞에 두고 가셨어요",
        ),
        Meme(
            id = "diet-start",
            title = "다이어트 결심",
            situation = "다이어트",
            tags = listOf("다이어트", "운동", "식단"),
            caption = "내일부터 진짜로",
        ),
        Meme(
            id = "diet-fail",
            title = "치킨 앞에서",
            situation = "다이어트",
            tags = listOf("다이어트", "치킨", "야식"),
            caption = "닭은 단백질이다",
        ),
        Meme(
            id = "meeting-long",
            title = "회의가 길어질 때",
            situation = "회의",
            tags = listOf("회의", "회사", "시간"),
            caption = "결론은 다음 회의에서",
        ),
        Meme(
            id = "weekend-over",
            title = "일요일 밤",
            situation = "주말 끝",
            tags = listOf("주말", "일요일", "밤"),
            caption = "두 시간 남았다",
        ),
        Meme(
            id = "rain-no-umbrella",
            title = "비 오는 날 우산 없음",
            situation = "비",
            tags = listOf("비", "우산", "날씨"),
            caption = "그냥 젖어서 가죠",
        ),
        Meme(
            id = "sleep-late",
            title = "늦잠",
            situation = "늦잠",
            tags = listOf("늦잠", "알람", "아침"),
            caption = "알람은 왜 안 울렸지",
        ),
    )

    /** 카탈로그에 있는 상황 목록(중복 없이, 처음 나온 순서 그대로). */
    val situations: List<String> = memes.map { it.situation }.distinct()

    /** 상황에 맞는 짤만 골라 준다. [situation]이 null이거나 빈 값이면 전체를 준다. */
    fun bySituation(situation: String?): List<Meme> {
        val wanted = situation?.trim().orEmpty()
        if (wanted.isEmpty()) return memes
        return memes.filter { it.situation == wanted }
    }

    /** 제목·상황·태그에서 [keyword]를 찾는다. 대소문자와 앞뒤 공백은 무시한다. */
    fun search(keyword: String): List<Meme> {
        val wanted = keyword.trim().lowercase()
        if (wanted.isEmpty()) return memes
        return memes.filter { meme ->
            meme.title.lowercase().contains(wanted) ||
                meme.situation.lowercase().contains(wanted) ||
                meme.tags.any { it.lowercase().contains(wanted) }
        }
    }

    /** 같은 [seed]면 늘 같은 짤을 준다(매일 바뀌는 '오늘의 짤'에 날짜를 seed로 넘긴다). */
    fun pickOfTheDay(seed: Int): Meme {
        if (memes.isEmpty()) error("카탈로그가 비어 있다")
        val index = ((seed % memes.size) + memes.size) % memes.size
        return memes[index]
    }
}
