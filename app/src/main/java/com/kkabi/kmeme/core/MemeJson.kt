package com.kkabi.kmeme.core

/**
 * [Meme] 을 JSON 으로 저장하고 다시 읽는다.
 *
 * 인터넷에서 찾은 짤은 앱 카탈로그에 없으므로, 즐겨찾기·최근 사용에 남은 id 를 다시 보여 주려면
 * 그 짤의 정보(제목·이미지 주소·출처)를 기기에 함께 저장해 두어야 한다. 저장은
 * [com.kkabi.kmeme.data.RemoteMemeStore] 가 맡고, 이 객체는 순수 Kotlin 변환만 한다(단위 테스트 가능).
 */
object MemeJson {

    fun encode(meme: Meme): Map<String, Any?> = linkedMapOf(
        "id" to meme.id,
        "title" to meme.title,
        "situation" to meme.situation,
        "caption" to meme.caption,
        "tags" to meme.tags,
        "keywords" to meme.keywords,
        "category" to meme.category,
        "country" to meme.country.code,
        "imageUrl" to meme.imageUrl,
        "emoji" to meme.emoji,
        "face" to meme.face.name,
        "palette" to meme.palette.name,
        "popularity" to meme.popularity,
        "createdAt" to meme.createdAt,
        "source" to meme.source,
        "sourceUrl" to meme.sourceUrl,
        "license" to meme.license,
        "credit" to meme.credit,
    )

    fun decode(value: Any?): Meme? {
        val map = value.asJsonObject()
        val id = map.jsonString("id") ?: return null
        val title = map.jsonString("title") ?: id
        return Meme(
            id = id,
            title = title,
            situation = map.jsonString("situation").orEmpty(),
            caption = map.jsonString("caption").orEmpty(),
            tags = map.jsonArray("tags").mapNotNull { it.asJsonString() },
            keywords = map.jsonArray("keywords").mapNotNull { it.asJsonString() },
            category = map.jsonString("category").orEmpty(),
            country = MemeCountry.of(map.jsonString("country")),
            imageUrl = map.jsonString("imageUrl"),
            emoji = map.jsonString("emoji").orEmpty(),
            face = map.jsonString("face")?.let { name -> MemeFace.entries.firstOrNull { it.name == name } } ?: MemeFace.SMILE,
            palette = map.jsonString("palette")?.let { name -> MemePalette.entries.firstOrNull { it.name == name } } ?: MemePalette.YELLOW,
            popularity = map.jsonInt("popularity") ?: 50,
            createdAt = map["createdAt"].asJsonLong() ?: 0L,
            source = map.jsonString("source").orEmpty(),
            sourceUrl = map.jsonString("sourceUrl").orEmpty(),
            license = map.jsonString("license").orEmpty(),
            credit = map.jsonString("credit").orEmpty(),
        )
    }

    /** 짤 목록을 한 줄 JSON 배열로 만든다. */
    fun encodeList(memes: List<Meme>): String = MiniJson.stringify(memes.map { encode(it) })

    /** [encodeList] 로 저장한 문자열을 다시 읽는다. 깨진 값은 건너뛴다. */
    fun decodeList(text: String?): List<Meme> =
        MiniJson.tryParse(text).asJsonArray().mapNotNull { decode(it) }
}
