package com.kkabi.kmeme.core

/**
 * 밈 분류 하나.
 *
 * @param label   분류 이름. [Meme.category] 에 그대로 들어가는 값이다.
 * @param country 이 분류가 속한 쪽(한국/해외).
 * @param emoji   칩에 붙는 이모지.
 * @param hints   이 분류를 자연어로 찾을 때 함께 쓰는 말(예: "출근", "야근").
 */
data class MemeCategory(
    val label: String,
    val country: MemeCountry,
    val emoji: String,
    val hints: List<String> = emptyList(),
) {
    /** 칩에 보이는 문구. */
    val chipLabel: String
        get() = if (emoji.isBlank()) label else "$emoji $label"
}

/**
 * 한국 13종 · 해외 12종 밈 분류.
 *
 * [Meme.category] 는 여기 [label] 중 하나를 그대로 쓴다. 분류를 늘리면 이 목록과 카탈로그 짤만
 * 고치면 되고, 화면·검색은 [byCountry]·[find] 로 자동으로 따라온다.
 */
object MemeCategories {

    // 한국 13종
    const val K_INTERNET = "한국 인터넷 밈"
    const val K_TV = "예능 밈"
    const val K_DRAMA = "드라마 밈"
    const val K_YOUTUBE = "유튜브 밈"
    const val K_COMMUNITY = "커뮤니티 밈"
    const val K_WORK = "직장인 밈"
    const val K_STUDENT = "학생 밈"
    const val K_DAILY = "일상 밈"
    const val K_REACTION = "반응 밈"
    const val K_FUNNY_FACE = "웃긴 표정 밈"
    const val K_ABSURD = "황당 밈"
    const val K_ANGRY = "화남 밈"
    const val K_SPEECHLESS = "어이없음 밈"

    // 해외 12종
    const val G_REACTION = "Reaction meme"
    const val G_FUNNY = "Funny meme"
    const val G_WTF = "WTF meme"
    const val G_LAUGHING = "Laughing meme"
    const val G_SHOCKED = "Shocked meme"
    const val G_ANGRY = "Angry meme"
    const val G_SAD = "Sad meme"
    const val G_CONFUSED = "Confused meme"
    const val G_FACEPALM = "Facepalm meme"
    const val G_GAMING = "Gaming meme"
    const val G_MOVIE = "Movie meme"
    const val G_VIRAL = "Viral meme"

    /** 한국 밈 분류 13종(화면에 보이는 순서). */
    val korean: List<MemeCategory> = listOf(
        MemeCategory(K_INTERNET, MemeCountry.KOREA, "🌐", listOf("인터넷", "짤방", "유행어", "국룰", "커뮤니티")),
        MemeCategory(K_TV, MemeCountry.KOREA, "📺", listOf("예능", "방송", "자막", "먹방", "오디션")),
        MemeCategory(K_DRAMA, MemeCountry.KOREA, "🎬", listOf("드라마", "명대사", "막장", "로맨스", "눈물")),
        MemeCategory(K_YOUTUBE, MemeCountry.KOREA, "▶️", listOf("유튜브", "썸네일", "구독", "알고리즘", "광고")),
        MemeCategory(K_COMMUNITY, MemeCountry.KOREA, "💬", listOf("커뮤니티", "게시판", "댓글", "드립", "익명")),
        MemeCategory(K_WORK, MemeCountry.KOREA, "💼", listOf("회사", "직장", "출근", "야근", "퇴근", "회의", "월요일")),
        MemeCategory(K_STUDENT, MemeCountry.KOREA, "🎓", listOf("학교", "시험", "공부", "과제", "수업", "방학")),
        MemeCategory(K_DAILY, MemeCountry.KOREA, "☕", listOf("일상", "하루", "주말", "점심", "집", "날씨")),
        MemeCategory(K_REACTION, MemeCountry.KOREA, "👀", listOf("반응", "리액션", "대박", "축하", "응원")),
        MemeCategory(K_FUNNY_FACE, MemeCountry.KOREA, "😂", listOf("웃김", "폭소", "ㅋㅋ", "웃긴 표정")),
        MemeCategory(K_ABSURD, MemeCountry.KOREA, "😲", listOf("황당", "뭐라고", "말도 안", "당황")),
        MemeCategory(K_ANGRY, MemeCountry.KOREA, "😡", listOf("화남", "분노", "짜증", "빡침")),
        MemeCategory(K_SPEECHLESS, MemeCountry.KOREA, "😐", listOf("어이없음", "어이없", "허무", "할 말 없음")),
    )

    /** 해외 밈 분류 12종(화면에 보이는 순서). */
    val global: List<MemeCategory> = listOf(
        MemeCategory(G_REACTION, MemeCountry.GLOBAL, "🙀", listOf("반응", "리액션", "reaction")),
        MemeCategory(G_FUNNY, MemeCountry.GLOBAL, "🤣", listOf("웃김", "funny", "laugh")),
        MemeCategory(G_WTF, MemeCountry.GLOBAL, "😵", listOf("황당", "wtf", "what")),
        MemeCategory(G_LAUGHING, MemeCountry.GLOBAL, "😆", listOf("폭소", "laughing", "lol")),
        MemeCategory(G_SHOCKED, MemeCountry.GLOBAL, "😱", listOf("충격", "shocked", "놀람")),
        MemeCategory(G_ANGRY, MemeCountry.GLOBAL, "😤", listOf("화남", "angry", "mad")),
        MemeCategory(G_SAD, MemeCountry.GLOBAL, "😭", listOf("슬픔", "sad", "cry")),
        MemeCategory(G_CONFUSED, MemeCountry.GLOBAL, "🤔", listOf("당황", "confused", "혼란")),
        MemeCategory(G_FACEPALM, MemeCountry.GLOBAL, "🤦", listOf("답답", "facepalm", "한심")),
        MemeCategory(G_GAMING, MemeCountry.GLOBAL, "🎮", listOf("게임", "gaming", "졌을 때")),
        MemeCategory(G_MOVIE, MemeCountry.GLOBAL, "🍿", listOf("영화", "movie", "반전")),
        MemeCategory(G_VIRAL, MemeCountry.GLOBAL, "🌐", listOf("유행", "viral", "바이럴")),
    )

    val all: List<MemeCategory> = korean + global

    fun byCountry(country: MemeCountry): List<MemeCategory> = when (country) {
        MemeCountry.KOREA -> korean
        MemeCountry.GLOBAL -> global
    }

    /** 이름으로 분류를 찾는다(대소문자·앞뒤 공백 무시). 없으면 null. */
    fun find(label: String?): MemeCategory? {
        val wanted = label?.trim().orEmpty()
        if (wanted.isEmpty()) return null
        return all.firstOrNull { it.label.equals(wanted, ignoreCase = true) }
    }

    /** 이 이름이 실제 분류인지. */
    fun isCategory(label: String?): Boolean = find(label) != null

    /** 모든 분류 이름. */
    val labels: List<String> = all.map { it.label }
}
