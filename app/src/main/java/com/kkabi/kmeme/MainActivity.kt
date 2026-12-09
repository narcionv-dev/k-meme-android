package com.kkabi.kmeme

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kkabi.kmeme.ui.KMemeApp

/** 앱 진입점. 실제 화면은 [KMemeApp] 이 그린다. */
class MainActivity : ComponentActivity() {

    companion object {
        /** 오버레이에서 "길게 눌러 상세 보기"로 넘어올 때의 짤 id. */
        const val EXTRA_MEME_ID = "extra_meme_id"

        /** 오버레이의 🔍 로 검색 화면을 열 때 넘기는 검색어. */
        const val EXTRA_SEARCH = "extra_search"
    }

    private var pendingMemeId by mutableStateOf<String?>(null)
    private var pendingSearch by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingMemeId = intent?.getStringExtra(EXTRA_MEME_ID)
        pendingSearch = intent?.getStringExtra(EXTRA_SEARCH)
        setContent {
            KMemeApp(
                initialMemeId = pendingMemeId,
                initialSearch = pendingSearch,
                onConsumed = {
                    pendingMemeId = null
                    pendingSearch = null
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingMemeId = intent.getStringExtra(EXTRA_MEME_ID)
        pendingSearch = intent.getStringExtra(EXTRA_SEARCH)
    }
}
