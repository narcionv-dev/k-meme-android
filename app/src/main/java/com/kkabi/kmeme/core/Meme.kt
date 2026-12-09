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
}

/**
 * 짤 한 장.
 *
 * @param id       카탈로그 안에서 고유한 값. 즐겨찾기·최근 사용·이미지 캐시가 이 값을 키로 쓴다.
 * @param title    짤 아래에 붙는 한 줄 제목.
 * @param situation 이 짤을 보내기 좋은 상황(예: "월요일 출근", "야근").
 * @param tags     검색과 매칭에 쓰는 말. 상황보다 잘게 나눈 키워드.
 * @param caption  짤 이미지 아래 띠에 굵게 박히는 임팩트 자막.
 * @param keywords 동의어·유사어·초성처럼 태그에 다 넣기엔 잡다한 매칭용 표기(예: "ㅌㄱ", "점메추").
 * @param face     짤에 그릴 표정.
 * @param palette  짤 배경 팔레트.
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
) {
    /** 매칭에 쓰는 모든 표기(제목·상황·태그·동의어). 중복은 한 번만. */
    val matchTerms: List<String>
        get() = (listOf(title, situation) + tags + keywords)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}
