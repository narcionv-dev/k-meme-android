package com.kkabi.kmeme

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kkabi.kmeme.ui.KMemeApp

/**
 * 앱 진입점. 실제 화면은 [KMemeApp]이 그린다.
 * UI는 까바 파트에서 계속 손보므로, 화면 구성은 ui 패키지 안에서만 바꾸면 된다.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KMemeApp()
        }
    }
}
