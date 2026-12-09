package com.kkabi.kmeme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kkabi.kmeme.core.Meme
import com.kkabi.kmeme.core.MemeCatalog

/** 보관함 안의 세 화면. */
enum class LibraryTab(val label: String) {
    POPULAR("🔥 인기"),
    RECENT("🕘 최근"),
    FAVORITES("❤️ 즐겨찾기"),
}

/**
 * 인기 밈 · 최근 사용 · 즐겨찾기 화면.
 *
 * 셋을 한 화면 안 탭으로 묶고, 하단 내비게이션에서는 "보관함" 하나로 들어온다.
 */
@Composable
fun LibraryScreen(
    state: MemeAppState,
    tab: LibraryTab,
    onTabChange: (LibraryTab) -> Unit,
    onOpenMeme: (Meme) -> Unit,
    onCopy: (Meme) -> Unit,
) {
    val memes = remember(tab, state.favorites, state.recents) {
        when (tab) {
            LibraryTab.POPULAR -> MemeCatalog.popular(120)
            LibraryTab.RECENT -> MemeCatalog.byIds(state.recents)
            LibraryTab.FAVORITES -> MemeCatalog.memes.filter { it.id in state.favorites }
        }
    }

    MemeGrid(
        memes = memes,
        state = state,
        onCopy = onCopy,
        onOpen = onOpenMeme,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
        emptyMessage = when (tab) {
            LibraryTab.RECENT -> "아직 복사·공유한 짤이 없어요.\n카드를 누르면 여기에 쌓입니다."
            LibraryTab.FAVORITES -> "아직 즐겨찾기한 짤이 없어요.\n카드의 하트를 눌러 담아 두세요."
            LibraryTab.POPULAR -> "인기 목록을 불러오지 못했어요."
        },
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = when (tab) {
                        LibraryTab.POPULAR -> "🔥 인기 밈"
                        LibraryTab.RECENT -> "🕘 최근 사용"
                        LibraryTab.FAVORITES -> "❤️ 즐겨찾기"
                    },
                    subtitle = when (tab) {
                        LibraryTab.POPULAR -> "지금 많이 쓰는 순서"
                        LibraryTab.RECENT -> "복사·공유한 짤을 최대 100개까지 모아 둡니다"
                        LibraryTab.FAVORITES -> "하트를 누른 짤만 모았습니다"
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryTab.entries.forEach { item ->
                        FilterChip(
                            selected = tab == item,
                            onClick = { onTabChange(item) },
                            label = { Text(item.label) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${memes.size}개",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    when (tab) {
                        LibraryTab.RECENT -> if (memes.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { state.clearRecents() },
                                shape = RoundedCornerShape(50),
                            ) { Text("기록 삭제") }
                        }

                        LibraryTab.FAVORITES -> if (memes.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { state.clearFavorites() },
                                shape = RoundedCornerShape(50),
                            ) { Text("전체 비우기") }
                        }

                        LibraryTab.POPULAR -> Button(
                            onClick = { onTabChange(LibraryTab.RECENT) },
                            shape = RoundedCornerShape(50),
                        ) { Text("최근 사용 보기") }
                    }
                }
            }
        },
    )
}
