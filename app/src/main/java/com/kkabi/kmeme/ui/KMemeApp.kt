package com.kkabi.kmeme.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.data.MemePrefs

/** 하단 내비게이션 탭(홈·검색·한국·해외·보관함). */
private enum class AppTab { HOME, SEARCH, KOREA, GLOBAL, LIBRARY }

/**
 * 앱 화면 전체.
 *
 * 10개 화면을 하나의 하단 내비게이션과 전체 화면(상세·설정·키보드 패널)으로 잇는다.
 * 1) 키보드 밈 패널  2) 홈/추천  3) 밈 검색  4) 한국 밈  5) 해외 밈
 * 6) 인기 밈  7) 최근 사용  8) 즐겨찾기  9) 밈 상세  10) 설정
 */
@Composable
fun KMemeApp(
    initialMemeId: String? = null,
    initialSearch: String? = null,
    onConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val state = remember { MemeAppState(context, MemePrefs.of(context)) }

    var tab by remember { mutableStateOf(AppTab.HOME) }
    var libraryTab by remember { mutableStateOf(LibraryTab.POPULAR) }
    var countryCategory by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var detailMeme by remember { mutableStateOf<Meme?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }

    val openMeme: (Meme) -> Unit = { detailMeme = it }
    val copyMeme: (Meme) -> Unit = { state.copy(it) }

    // 오버레이에서 "길게 눌러 상세"·🔍 로 들어온 요청을 한 번만 처리한다.
    LaunchedEffect(initialMemeId, initialSearch) {
        if (initialMemeId != null) {
            MemeCatalog.find(initialMemeId)?.let { detailMeme = it }
            onConsumed()
        } else if (initialSearch != null) {
            searchQuery = initialSearch
            tab = AppTab.SEARCH
            onConsumed()
        }
    }

    val goCountry: (MemeCountry, String?) -> Unit = { country, category ->
        countryCategory = category
        tab = if (country == MemeCountry.KOREA) AppTab.KOREA else AppTab.GLOBAL
    }

    val goSearch: (String) -> Unit = { query ->
        searchQuery = query
        tab = AppTab.SEARCH
    }

    /** 지금 화면의 목록을 실제 오버레이 띠로 띄운다(권한이 없으면 설정으로 안내). */

    KMemeTheme {
        val fullScreen = detailMeme != null || showSettings || showKeyboard
        BackHandler(enabled = fullScreen) {
            when {
                detailMeme != null -> detailMeme = null
                showKeyboard -> showKeyboard = false
                showSettings -> showSettings = false
            }
        }

        val current = detailMeme
        when {
            current != null -> DetailScreen(
                meme = current,
                state = state,
                onBack = { detailMeme = null },
                onOpenMeme = { detailMeme = it },
                onCopy = copyMeme,
            )

            showSettings -> SettingsScreen(state = state, onBack = { showSettings = false })

            showKeyboard -> KeyboardPanelScreen(
                state = state,
                onBack = { showKeyboard = false },
                onOpenMeme = openMeme,
                onCopy = copyMeme,
                onOpenSearch = { query ->
                    showKeyboard = false
                    goSearch(query)
                },
            )

            else -> Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopBar(
                        onKeyboard = { showKeyboard = true },
                        onSettings = { showSettings = true },
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationBarItem(
                            selected = tab == AppTab.HOME,
                            onClick = { tab = AppTab.HOME },
                            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                            label = { Text("홈") },
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.SEARCH,
                            onClick = { tab = AppTab.SEARCH },
                            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            label = { Text("검색") },
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.KOREA,
                            onClick = { tab = AppTab.KOREA },
                            icon = { Text("🇰🇷") },
                            label = { Text("한국") },
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.GLOBAL,
                            onClick = { tab = AppTab.GLOBAL },
                            icon = { Text("🌎") },
                            label = { Text("해외") },
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.LIBRARY,
                            onClick = { tab = AppTab.LIBRARY },
                            icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                            label = { Text("보관함") },
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (tab) {
                        AppTab.HOME -> HomeScreen(
                            state = state,
                            onOpenSearch = goSearch,
                            onOpenMeme = openMeme,
                            onCopy = copyMeme,
                            onOpenCountry = goCountry,
                            onOpenKeyboard = { showKeyboard = true },
                        )

                        AppTab.SEARCH -> SearchScreen(
                            state = state,
                            initialQuery = searchQuery,
                            onOpenMeme = openMeme,
                            onCopy = copyMeme,
                        )

                        AppTab.KOREA -> CountryScreen(
                            country = MemeCountry.KOREA,
                            state = state,
                            initialCategory = countryCategory,
                            onOpenMeme = openMeme,
                            onCopy = copyMeme,
                        )

                        AppTab.GLOBAL -> CountryScreen(
                            country = MemeCountry.GLOBAL,
                            state = state,
                            initialCategory = countryCategory,
                            onOpenMeme = openMeme,
                            onCopy = copyMeme,
                        )

                        AppTab.LIBRARY -> LibraryScreen(
                            state = state,
                            tab = libraryTab,
                            onTabChange = { libraryTab = it },
                            onOpenMeme = openMeme,
                            onCopy = copyMeme,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(onKeyboard: () -> Unit, onSettings: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "까비 밈짤",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "한국 13 · 해외 12 분류",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "😂 밈",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    androidx.compose.material3.TextButton(onClick = onKeyboard) { Text("패널") }
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "설정")
            }
        }
    }
}
