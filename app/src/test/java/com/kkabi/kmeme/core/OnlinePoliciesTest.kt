package com.kkabi.kmeme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 데이터 절약 모드·Wi-Fi·검색어 길이에 따라 자동 검색·이미지 로딩을 제한하는 규칙. */
class OnlinePoliciesTest {

    @Test
    fun `보통 때는 두 글자부터 자동 검색`() {
        assertTrue(OnlinePolicies.autoSearchAllowed(dataSaver = false, wifi = false, query = "퇴근"))
        assertFalse(OnlinePolicies.autoSearchAllowed(dataSaver = false, wifi = true, query = "퇴"))
        assertFalse(OnlinePolicies.autoSearchAllowed(dataSaver = false, wifi = true, query = "   "))
    }

    @Test
    fun `데이터 절약 모드에서는 Wi-Fi 일 때만 자동 검색`() {
        assertTrue(OnlinePolicies.autoSearchAllowed(dataSaver = true, wifi = true, query = "고양이"))
        assertFalse(OnlinePolicies.autoSearchAllowed(dataSaver = true, wifi = false, query = "고양이"))
    }

    @Test
    fun `이미지 자동 로딩 설정이 꺼지면 바로 받지 않는다`() {
        assertFalse(OnlinePolicies.autoLoadImageAllowed(autoLoadImages = false, dataSaver = false, wifi = true))
        assertTrue(OnlinePolicies.autoLoadImageAllowed(autoLoadImages = true, dataSaver = false, wifi = false))
        assertFalse(OnlinePolicies.autoLoadImageAllowed(autoLoadImages = true, dataSaver = true, wifi = false))
        assertTrue(OnlinePolicies.autoLoadImageAllowed(autoLoadImages = true, dataSaver = true, wifi = true))
    }

    @Test
    fun `데이터 절약 모드에서는 썸네일을 작게 쓴다`() {
        assertEquals(256, OnlinePolicies.onlineThumbPx(dataSaver = false))
        assertEquals(128, OnlinePolicies.onlineThumbPx(dataSaver = true))
        assertEquals(512, OnlinePolicies.onlineDetailPx(dataSaver = false))
        assertEquals(256, OnlinePolicies.onlineDetailPx(dataSaver = true))
    }

    @Test
    fun `상태 안내 문구`() {
        assertTrue(OnlinePolicies.onlineHint(dataSaver = false, wifi = false).contains("함께"))
        assertTrue(OnlinePolicies.onlineHint(dataSaver = true, wifi = true).contains("Wi-Fi"))
        assertTrue(OnlinePolicies.onlineHint(dataSaver = true, wifi = false).contains("눌러"))
    }
}
