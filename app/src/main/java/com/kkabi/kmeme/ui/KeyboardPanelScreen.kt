@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kkabi.kmeme.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog
import com.kkabi.kmeme.core.MemeCountry
import com.kkabi.kmeme.core.MemeMatcher
import com.kkabi.kmeme.core.MemeSuggestion
import com.kkabi.kmeme.service.MemeOverlayService
import com.kkabi.kmeme.service.MemeSuggestionBus

/** 키보드 패널 안 탭. */
private enum class PanelTab(val label: String) {
    RECOMMEND("추천"),
    KOREA("한국🇰🇷"),
    GLOBAL("해외🌎"),
    POPULAR("인기🔥"),
    FAVORITES("❤️"),
}

private val PANEL_BG = Color(0xFF2B2933)
private val PANEL_CHIP = Color(0xFF3A3844)
private val PANEL_TEXT = Color(0xFFEDEAF5)
private val PANEL_DIM = Color(0xFFC9C5D4)

/**
 * 키보드 확장형 밈 패널(앱 안 미리보기).
 *
 * 키보드 위 `[😀] [GIF] [😂 밈] [📋] [🔍]` 띠에서 `😂 밈` 을 누르면 키보드 높이만큼 열리는 패널을
 * 앱 안에서 그대로 시험해 볼 수 있다. 위 입력 상자에 문장을 넣으면 추천 띠가 그 문장을 따라간다.
 */
@Composable
fun KeyboardPanelScreen(
    state: MemeAppState,
    onBack: () -> Unit,
    onOpenMeme: (Meme) -> Unit,
    onCopy: (Meme) -> Unit,
    onOpenSearch: (String) -> Unit,
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var panelOpen by remember { mutableStateOf(true) }
    var tab by remember { mutableStateOf(PanelTab.RECOMMEND) }
    var randomTick by remember { mutableIntStateOf(0) }
    var keyboardEnabled by remember { mutableStateOf(isMemeKeyboardEnabled(context)) }

    val analysis = remember(input, state.favorites, state.recents, state.preferredCountry) {
        MemeMatcher.analyze(
            input = input,
            recentIds = state.recents,
            favoriteIds = state.favorites,
            preferredCountry = state.preferredCountry,
        )
    }

    val randomMeme = remember(randomTick, input, tab) {
        if (randomTick == 0) {
            null
        } else {
            val country = when (tab) {
                PanelTab.KOREA -> MemeCountry.KOREA
                PanelTab.GLOBAL -> MemeCountry.GLOBAL
                else -> null
            }
            MemeMatcher.randomMeme(
                query = input,
                country = country,
                recentIds = state.recents,
                favoriteIds = state.favorites,
                preferredCountry = state.preferredCountry,
            )
        }
    }

    val panelMemes = remember(tab, input, state.favorites, state.recents, randomMeme) {
        val base = when (tab) {
            PanelTab.RECOMMEND -> if (analysis.suggestions.isNotEmpty()) {
                analysis.suggestions.map { it.meme }
            } else {
                MemeCatalog.popular(24)
            }

            PanelTab.KOREA -> MemeCatalog.koreanMemes
            PanelTab.GLOBAL -> MemeCatalog.globalMemes
            PanelTab.POPULAR -> MemeCatalog.popular(60)
            PanelTab.FAVORITES -> MemeCatalog.memes.filter { it.id in state.favorites }
        }
        if (randomMeme != null) listOf(randomMeme) + base.filter { it.id != randomMeme.id } else base
    }

    val strip: List<MemeSuggestion> = if (analysis.suggestions.isNotEmpty()) {
        analysis.suggestions
    } else {
        MemeCatalog.popular(6).map { MemeSuggestion(it, it.popularity) }
    }
    val panelAlpha by animateFloatAsState(if (panelOpen) 1f else 0f, label = "panel")

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            TextButton(onClick = onBack) { Text("← 뒤로", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.weight(1f))
            Text(
                text = "키보드 밈 패널",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("입력창에 쓸 문장을 여기서 시험해 보세요") },
            leadingIcon = { Text("⌨️", modifier = Modifier.padding(start = 10.dp)) },
        )
        if (analysis.suggestions.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${analysis.emoji} ${analysis.label} · ${analysis.suggestions.size}개 추천",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.height(8.dp))
        SectionLabel("패널 미리보기", "키보드 위에서 열리는 모습")
        Spacer(Modifier.height(6.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PANEL_BG,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(modifier = Modifier.padding(6.dp)) {
                // 키보드 위 작은 밈 버튼 띠
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KeyboardBarButton("😀") { state.toast("이모지 키는 다음 단계에서 붙일 수 있어요") }
                    KeyboardBarButton("GIF") { state.toast("GIF 탭은 다음 단계에서 붙일 수 있어요") }
                    KeyboardBarButton("😂 밈", active = panelOpen) { panelOpen = !panelOpen }
                    KeyboardBarButton("📋") {
                        val first = panelMemes.firstOrNull()
                        if (first != null && state.copy(first)) {
                            state.toast("첫 번째 짤을 복사했어요")
                        }
                    }
                    KeyboardBarButton("🔍") { onOpenSearch(input) }
                }

                if (panelOpen) {
                    Spacer(Modifier.height(6.dp))
                    // 검색 줄(오버레이에서는 키보드 포커스를 뺏지 않으려고 앱 검색으로 넘긴다)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PANEL_CHIP,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .combinedClickable(onClick = { onOpenSearch(input) }),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("🔍", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = input.ifBlank { "밈 검색..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = PANEL_DIM,
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    RecommendationStrip(
                        suggestions = strip,
                        state = state,
                        onCopy = onCopy,
                        onOpen = onOpenMeme,
                    )

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PanelTab.entries.forEach { item ->
                                FilterChip(
                                    selected = tab == item,
                                    onClick = {
                                        tab = item
                                        randomTick = 0
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                )
                            }
                        }
                        TextButton(onClick = { randomTick += 1 }) {
                            Text("🎲", style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    if (panelMemes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .alpha(panelAlpha),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (tab == PanelTab.FAVORITES) {
                                    "즐겨찾기한 짤이 없어요. 카드의 ❤️ 를 눌러 담아 두세요."
                                } else {
                                    "이 조건에 맞는 짤이 없어요."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = PANEL_DIM,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(panelMemes, key = { it.id }) { meme ->
                                PanelCell(
                                    meme = meme,
                                    state = state,
                                    onClick = { onCopy(meme) },
                                    onLongClick = { onOpenMeme(meme) },
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = "[😂 밈] 을 누르면 패널이 열립니다",
                            style = MaterialTheme.typography.bodySmall,
                            color = PANEL_DIM,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (!canDrawOverlays(context)) {
                        openOverlayPermissionSettings(context)
                        return@Button
                    }
                    state.prefs.overlaySuppressedUntil = 0L
                    MemeOverlayService.start(context, openBoard = true)
                    val first = panelMemes.take(6)
                    if (first.isNotEmpty()) {
                        MemeSuggestionBus.publish(
                            MemeSuggestionBus.Update(
                                first.mapIndexed { index, meme -> MemeSuggestion(meme, 100 - index) },
                            ),
                        )
                        state.toast("플로팅 패널을 띄웠어요. 다른 앱 위에서 밈을 고르세요")
                    } else {
                        state.toast("먼저 짤을 하나 골라 주세요")
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("플로팅 패널 띄우기") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    val first = panelMemes.firstOrNull()
                    if (first != null) onCopy(first)
                },
            ) { Text("첫 짤 복사") }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    if (keyboardEnabled) showKeyboardPicker(context) else openKeyboardSettings(context)
                    keyboardEnabled = isMemeKeyboardEnabled(context)
                },
                modifier = Modifier.weight(1f),
            ) { Text(if (keyboardEnabled) "밈 키보드로 전환" else "밈 키보드 켜기 (입력 방법 설정)") }
        }
        Text(
            text = "🔒 이 화면에서 입력한 문장은 저장하지 않습니다.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun KeyboardBarButton(label: String, active: Boolean = false, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) Color(0xFFFFD166) else PANEL_CHIP,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = onClick),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (active) Color(0xFF3B2A00) else PANEL_TEXT,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun PanelCell(
    meme: Meme,
    state: MemeAppState,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PANEL_CHIP),
    ) {
        MemeThumb(
            meme = meme,
            px = if (state.dataSaver) 96 else 160,
            autoLoad = state.shouldAutoLoadImage(meme),
            allowNetwork = state.shouldAutoLoadImage(meme),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            corner = 10.dp,
        )
        Text(
            text = meme.title,
            style = MaterialTheme.typography.labelSmall,
            color = PANEL_TEXT,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
        )
    }
}
