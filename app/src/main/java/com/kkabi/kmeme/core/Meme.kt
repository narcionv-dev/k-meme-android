package com.kkabi.kmeme.core

/**
 * 짤 얼굴 표정.
 *
 * 이미지는 [com.kkabi.kmeme.image.MemeImageRenderer]가 이 값으로 직접 그린다(인터넷·이미지 파일 없이).
 * 표정을 늘리려면 여기에 값을 추가하고 렌더러의 얼굴 그리기에 가지를 하나 더 달면 된다.
 */
enum class MemeFace {
    SMILE,
    LAUGH,
    SAD,
    CRY,
    ANGRY,
    SHOCK,
    TIRED,
    SLEEPY,
    SMUG,
    LOVE,
    THUMBS,
    OK,
    DIZZY,
    COOL,
    WORRY,
    CHEER,
}

/**
 * 짤 배경 팔레트. 위·아래 두 색의 그라데이션과 잉크색(윤곽·자막 띠)으로 쓴다.
 * 안드로이드에 기대지 않는 순수 Kotlin이라 단위 테스트에서도 그대로 쓸 수 있게 ARGB Int 로 둔다.
 */
enum class MemePalette(val top: Int, val bottom: Int, val ink: Int) {
    YELLOW(0xFFFFE58A.toInt(), 0xFFFFB531.toInt(), 0xFF3B2A00.toInt()),
    ORANGE(0xFFFFC46B.toInt(), 0xFFFF7A45.toInt(), 0xFF3A1600.toInt()),
    PINK(0xFFFFC2D9.toInt(), 0xFFFF6FA5.toInt(), 0xFF4A0F2A.toInt()),
    RED(0xFFFF9A8B.toInt(), 0xFFE23E3E.toInt(), 0xFF3A0505.toInt()),
    PURPLE(0xFFCBB2FF.toInt(), 0xFF7A5AF8.toInt(), 0xFF1E0B4A.toInt()),
    BLUE(0xFFA9D6FF.toInt(), 0xFF3D7DFF.toInt(), 0xFF07234F.toInt()),
    MINT(0xFFA8F0D6.toInt(), 0xFF22B884.toInt(), 0xFF04382A.toInt()),
    GREEN(0xFFC6F08A.toInt(), 0xFF5FAE27.toInt(), 0xFF16330A.toInt()),
    GRAY(0xFFDCDCDC.toInt(), 0xFF8A8A8A.toInt(), 0xFF202020.toInt()),
    CYAN(0xFF9AE6FF.toInt(), 0xFF2B8FD9.toInt(), 0xFF05233B.toInt()),
    SUNSET(0xFFFFB38A.toInt(), 0xFFE0526B.toInt(), 0xFF3A0A18.toInt()),
}

/**
 * 짤이 어느 쪽 밈인지. 카테고리 목록도 이 값으로 나뉜다([MemeCategories]).
 *
 * @param code  모델·저장·서버에서 쓰는 값("Korea" / "Global").
 * @param label 화면에 보여 주는 짧은 이름.
 */
enum class MemeCountry(val code: String, val label: String, val flag: String) {
    KOREA("Korea", "한국", "🇰🇷"),
    GLOBAL("Global", "해외", "🌎"),
    ;

    companion object {
        /** 저장값·서버값([code])이나 표시 이름으로 찾는다. 모르는 값은 한국으로 본다. */
        fun of(value: String?): MemeCountry {
            val wanted = value?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.code.lowercase() == wanted || it.label == value?.trim() || it.name.lowercase() == wanted
            } ?: KOREA
        }
    }
}

/**
 * 짤 한 장.
 *
 * 샘플 데이터는 이미지 파일 대신 [com.kkabi.kmeme.image.MemeImageRenderer]가 그린 PNG 를 쓰지만,
 * 모델은 처음부터 온라인 이미지를 받는 경우([imageUrl])까지 담아 둔다. 나중에 실제 이미지 API 나
 * 서버를 붙일 때 [MemeSource] 구현만 바꾸면 화면 코드는 그대로 쓴다.
 *
 * @param id          카탈로그 안에서 고유한 값. 즐겨찾기·최근 사용·이미지 캐시가 이 값을 키로 쓴다.
 * @param title       짤 아래에 붙는 한 줄 제목.
 * @param situation   이 짤을 보내기 좋은 상황(예: "월요일 출근", "야근").
 * @param tags        검색과 매칭에 쓰는 말. 상황보다 잘게 나눈 키워드.
 * @param caption     짤 이미지에 굵게 박히는 임팩트 자막.
 * @param keywords    동의어·영어 표기·초성처럼 태그에 다 넣기엔 잡다한 매칭용 표기(예: "ㅌㄱ", "funny").
 * @param face        짤에 그릴 표정.
 * @param palette     짤 배경 팔레트.
 * @param category    분류 이름. [MemeCategories] 의 한국 13종 / 해외 12종 중 하나.
 * @param country     한국 밈인지 해외 밈인지.
 * @param imageUrl    온라인 이미지 주소. null 이면 렌더러가 직접 그린다(지금 샘플 전부).
 * @param emoji       짤에 함께 그릴 이모지(예: "😂"). 비면 그리지 않는다.
 * @param popularity  인기 점수(0~100). 인기 탭 정렬에 쓴다.
 * @param createdAt   만든 시각(에포크 초).
 * @param favorites   샘플 기준 즐겨찾기 수. 내 즐겨찾기는 기기에 따로 저장한다([MemePrefs]).
 * @param usageCount  샘플 기준 사용 횟수.
 * @param source      인터넷에서 찾은 짤이면 출처 이름(예: "Imgflip", "Openverse", "Wikimedia Commons").
 *                    앱 안에서 그린 짤은 빈 값이다.
 * @param sourceUrl   출처 페이지 주소(라이선스·작가를 확인하는 곳). 앱 안에서 그린 짤은 빈 값.
 * @param license     출처의 라이선스 표기(예: "CC BY-SA 2.0", "Public domain"). 모르면 빈 값.
 * @param credit      작가·제공자 표기. 모르면 빈 값.
 */
data class Meme(
    val id: String,
    val title: String,
    val situation: String,
    val tags: List<String>,
    val caption: String,
    val keywords: List<String> = emptyList(),
    val face: MemeFace = MemeFace.SMILE,
    val palette: MemePalette = MemePalette.YELLOW,
    val category: String = "",
    val country: MemeCountry = MemeCountry.KOREA,
    val imageUrl: String? = null,
    val emoji: String = "",
    val popularity: Int = 50,
    val createdAt: Long = 0L,
    val favorites: Int = 0,
    val usageCount: Int = 0,
    val source: String = "",
    val sourceUrl: String = "",
    val license: String = "",
    val credit: String = "",
) {

    /** 인터넷에서 받아 오는 짤인지(이미지 주소가 있는지). */
    val isOnline: Boolean
        get() = !imageUrl.isNullOrBlank()

    /** 카드에 붙는 출처 표시. 앱 안에서 그린 짤은 빈 값이다. */
    val sourceLabel: String
        get() = source.ifBlank { if (isOnline) "인터넷" else "" }

    /** 매칭에 쓰는 모든 표기(제목·상황·분류·태그·동의어). 중복은 한 번만. */
    val matchTerms: List<String>
        get() = (listOf(title, situation, category) + tags + keywords)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /** 화면에 보여 주는 한국/해외 태그. */
    val countryLabel: String
        get() = "${country.flag} ${country.label}"

    /** 카드에 함께 보여 주는 분류 태그(분류가 비어 있으면 상황). */
    val categoryLabel: String
        get() = category.ifBlank { situation }

    fun isFrom(country: MemeCountry): Boolean = this.country == country
}
