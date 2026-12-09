package com.kkabi.kmeme.core

/**
 * 짤 한 장.
 *
 * @param id       카탈로그 안에서 고유한 값. 즐겨찾기·이어보기 같은 기능이 이 값을 키로 쓴다.
 * @param title    짤 아래에 붙는 한 줄 제목.
 * @param situation 이 짤을 보내기 좋은 상황(예: "월요일 출근", "야근").
 * @param tags     검색에 쓰는 말. 상황보다 잘게 나눈 키워드.
 * @param caption  화면에 함께 보여 줄 짧은 문구.
 */
data class Meme(
    val id: String,
    val title: String,
    val situation: String,
    val tags: List<String>,
    val caption: String,
)
