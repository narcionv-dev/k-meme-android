package com.kkabi.kmeme.core

/**
 * 인터넷 검색을 언제 자동으로 할지 정하는 규칙(순수 Kotlin, 단위 테스트 대상).
 *
 * 설정의 `이미지 자동 로딩`·`데이터 절약 모드`가 실제 인터넷 검색·이미지 로딩에 반영되도록
 * 화면·이미지 로더가 같은 규칙을 본다.
 */
object OnlinePolicies {

    /** 자동 검색을 시작하기에 충분한 글자 수(한 글자로 매번 요청하지 않게). */
    const val MIN_AUTO_QUERY_LENGTH = 2

    /** 데이터 절약 모드에서 인터넷 이미지를 자동으로 받지 않고 눌러야 받게 한다. */
    fun autoSearchAllowed(dataSaver: Boolean, wifi: Boolean, query: String): Boolean {
        if (query.trim().length < MIN_AUTO_QUERY_LENGTH) return false
        // 데이터 절약 모드에서는 Wi-Fi 일 때만 자동으로 찾는다.
        if (dataSaver && !wifi) return false
        return true
    }

    /** 데이터 절약 모드·수동 로딩 설정을 반영해 인터넷 이미지를 바로 받을지 정한다. */
    fun autoLoadImageAllowed(autoLoadImages: Boolean, dataSaver: Boolean, wifi: Boolean): Boolean {
        if (!autoLoadImages) return false
        if (dataSaver && !wifi) return false
        return true
    }

    /** 데이터 절약 모드에서 인터넷 이미지에 쓰는 썸네일 크기(px). */
    fun onlineThumbPx(dataSaver: Boolean): Int = if (dataSaver) 128 else 256

    /** 상세 화면처럼 큰 그림을 쓸 때의 크기(px). 최대 512 까지만 받는다. */
    fun onlineDetailPx(dataSaver: Boolean): Int = if (dataSaver) 256 else 512

    /** 지금 상태를 사용자에게 한 줄로 알려 준다. */
    fun onlineHint(dataSaver: Boolean, wifi: Boolean): String = when {
        !dataSaver -> "입력하면 인터넷에서도 함께 찾습니다"
        wifi -> "데이터 절약 모드 · Wi-Fi라서 자동으로 찾습니다"
        else -> "데이터 절약 모드 · Wi-Fi가 아니면 [인터넷 검색]을 눌러 주세요"
    }
}
